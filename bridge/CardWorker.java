import com.oracle.javacard.ams.*;
import com.oracle.javacard.ams.config.CAPFile;
import com.oracle.smartcardio.socket.SocketCardTerminalProvider;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import javax.smartcardio.*;

/**
 * Local process boundary between Spring Boot backend and Oracle Java Card Simulator.
 *
 * <p>Sensitive arguments (PINs, payloads, enrolled public keys) are passed via stdin only, never
 * through command-line arguments or logs.
 */
public class CardWorker {

  static final HexFormat H = HexFormat.of();
  static final String PKG = "aid:F04147524903";
  static final String CLASS = "aid:F0414752490301";
  private static final String ISD_AID = "aid:A000000151000000";

  // APDU instruction bytes matching EmployeeApplet
  private static final int CLA_PROPRIETARY = 0x80;
  private static final int INS_SET_PIN = 0x10;
  private static final int INS_VERIFY_PIN = 0x20;
  private static final int INS_CHANGE_PIN = 0x21;
  private static final int INS_WRITE_PROFILE = 0x30;
  private static final int INS_WRITE_IMAGE = 0x31;
  private static final int INS_ALLOCATE_IMAGE = 0x32;
  private static final int INS_READ_PROFILE = 0x40;
  private static final int INS_READ_IMAGE = 0x41;
  private static final int INS_READ_RAW_PROFILE = 0x42;
  private static final int INS_READ_RAW_IMAGE = 0x43;
  private static final int INS_GET_STATUS = 0x50;
  private static final int INS_GET_RSA_MODULUS = 0x60;
  private static final int INS_GET_RSA_EXPONENT = 0x61;
  private static final int INS_SIGN_CHALLENGE = 0x62;

  // Protocol & crypto constants
  private static final int CHUNK_SIZE = 200;
  private static final int MAX_IMAGE_BYTES = 12288;
  private static final int RSA_MODULUS_SPLIT = 220;
  private static final int CHALLENGE_BYTES = 32;
  private static final int EXPECTED_CRYPTO_VERSION = 2;
  private static final int MAX_PIN_TRIES = 3;

  // ---------------------------------------------------------------------------
  // APDU transport & RSA helpers (package-private for CardCryptoProbe reuse)
  // ---------------------------------------------------------------------------

  static class SW extends Exception {
    final int value;

    SW(int statusWord) {
      this.value = statusWord;
    }
  }

  static byte[] send(Card card, int ins, int offset, byte[] data, boolean expectResponse)
      throws Exception {
    int p1 = offset >> 8;
    int p2 = offset & 0xFF;
    CommandAPDU cmd;
    if (expectResponse && (data == null || data.length == 0)) {
      cmd = new CommandAPDU(CLA_PROPRIETARY, ins, p1, p2, 256);
    } else if (expectResponse) {
      cmd = new CommandAPDU(CLA_PROPRIETARY, ins, p1, p2, data, 256);
    } else {
      cmd = new CommandAPDU(CLA_PROPRIETARY, ins, p1, p2, data);
    }
    ResponseAPDU resp = card.getBasicChannel().transmit(cmd);
    if (resp.getSW() != 0x9000) {
      throw new SW(resp.getSW());
    }
    return resp.getData();
  }

  static void select(Card card, String aid) throws Exception {
    ResponseAPDU resp =
        card.getBasicChannel().transmit(new CommandAPDU(0x00, 0xA4, 0x04, 0x00, H.parseHex(aid), 256));
    if (resp.getSW() != 0x9000) {
      throw new SW(resp.getSW());
    }
  }

  static byte[] read(Card card, int ins, int length) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (int offset = 0; offset < length; offset += CHUNK_SIZE) {
      out.write(send(card, ins, offset, null, true));
    }
    return out.toByteArray();
  }

  static void write(Card card, int ins, byte[] data) throws Exception {
    if (ins == INS_WRITE_IMAGE) {
      if (data.length < 1 || data.length > MAX_IMAGE_BYTES) {
        throw new IllegalArgumentException("JPEG length");
      }
      byte[] sizeBytes = {(byte) (data.length >> 8), (byte) data.length};
      send(card, INS_ALLOCATE_IMAGE, 0, sizeBytes, false);
    }
    for (int offset = 0; offset < data.length; offset += CHUNK_SIZE) {
      byte[] chunk = Arrays.copyOfRange(data, offset, Math.min(offset + CHUNK_SIZE, data.length));
      send(card, ins, offset, chunk, false);
    }
  }

  static PublicKey publicKey(Card card) throws Exception {
    ByteArrayOutputStream modulus = new ByteArrayOutputStream();
    modulus.write(send(card, INS_GET_RSA_MODULUS, 0, null, true));
    modulus.write(send(card, INS_GET_RSA_MODULUS, RSA_MODULUS_SPLIT, null, true));
    byte[] exponent = send(card, INS_GET_RSA_EXPONENT, 0, null, true);
    return KeyFactory.getInstance("RSA")
        .generatePublic(
            new RSAPublicKeySpec(
                new BigInteger(1, modulus.toByteArray()), new BigInteger(1, exponent)));
  }

  static void authenticate(Card card, String trustedPublicKeyBase64) throws Exception {
    // Never replace the enrolled key with a key read from an untrusted card.
    PublicKey enrolledKey =
        KeyFactory.getInstance("RSA")
            .generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(trustedPublicKeyBase64)));
    byte[] challenge = new byte[CHALLENGE_BYTES];
    new SecureRandom().nextBytes(challenge);
    byte[] signature = send(card, INS_SIGN_CHALLENGE, 0, challenge, true);

    Signature verifier = Signature.getInstance("SHA256withRSA");
    verifier.initVerify(enrolledKey);
    verifier.update(challenge);
    if (!verifier.verify(signature)) {
      throw new GeneralSecurityException("Card authentication failed");
    }
  }

  // ---------------------------------------------------------------------------
  // Entry point
  // ---------------------------------------------------------------------------

  public static void main(String[] args) {
    Card card = null;
    try {
      String[] fields = readCommandFields();
      card = connectSimulator();

      String operation = fields[0];
      if ("PROVISION".equals(operation)) {
        handleProvision(card, args[0], args[1], fields);
      } else {
        handleExistingCardOperation(card, fields);
      }
    } catch (SW e) {
      System.out.println("SW|" + Integer.toHexString(e.value));
    } catch (Exception e) {
      System.err.println(e.getClass().getSimpleName());
      for (StackTraceElement frame : e.getStackTrace()) {
        System.err.println("  at " + frame);
      }
      System.out.println("ERROR|" + e.getClass().getSimpleName());
      System.exit(2);
    } finally {
      disconnectQuietly(card);
    }
  }

  private static String[] readCommandFields() throws IOException {
    BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
    String line = reader.readLine();
    if (line == null) {
      throw new IllegalArgumentException("Empty stdin command");
    }
    return line.split(";", -1);
  }

  private static Card connectSimulator() throws Exception {
    Security.addProvider(new SocketCardTerminalProvider());
    String host = System.getenv().getOrDefault("AGRI_SIMULATOR_HOST", "127.0.0.1");
    int port = Integer.parseInt(System.getenv().getOrDefault("AGRI_SIMULATOR_PORT", "9085"));
    TerminalFactory factory =
        TerminalFactory.getInstance(
            "SocketCardTerminalFactoryType",
            List.of(new InetSocketAddress(host, port)),
            "SocketCardTerminalProvider");
    return factory.terminals().list().get(0).connect("*");
  }

  private static void disconnectQuietly(Card card) {
    if (card != null) {
      try {
        card.disconnect(true);
      } catch (Exception ignored) {
      }
    }
  }

  // ---------------------------------------------------------------------------
  // Feature 1: Provision new employee card instance
  // ---------------------------------------------------------------------------

  private static void handleProvision(
      Card card, String toolsDir, String appRoot, String[] fields) throws Exception {
    String aid = fields[1];
    byte[] pinBytes = H.parseHex(fields[2]);
    byte[] expectedProfile = H.parseHex(fields[3]);
    byte[] expectedImage = H.parseHex(fields[4]);

    installAppletInstance(card, toolsDir, appRoot, aid);

    select(card, aid);
    send(card, INS_SET_PIN, 0, pinBytes, false);
    send(card, INS_VERIFY_PIN, 0, pinBytes, false);
    write(card, INS_WRITE_PROFILE, expectedProfile);
    write(card, INS_WRITE_IMAGE, expectedImage);

    byte[] status = send(card, INS_GET_STATUS, 0, null, true);
    byte[] actualProfile = read(card, INS_READ_PROFILE, readLength(status, 3));
    byte[] actualImage = read(card, INS_READ_IMAGE, readLength(status, 5));
    verifyProvisionReadback(expectedProfile, actualProfile, expectedImage, actualImage);

    String enrolledPublicKey = Base64.getEncoder().encodeToString(publicKey(card).getEncoded());
    authenticate(card, enrolledPublicKey);
    System.out.println(
        "OK|" + H.formatHex(actualProfile) + "|" + H.formatHex(actualImage) + "|" + enrolledPublicKey);
  }

  private static void installAppletInstance(
      Card card, String toolsDir, String appRoot, String instanceAid) throws Exception {
    Properties scpKeys = new Properties();
    try (BufferedReader in =
        Files.newBufferedReader(Path.of(toolsDir, "config/oracle-client.properties"))) {
      scpKeys.load(in);
    }

    AMService service = AMServiceFactory.getInstance("GP2.2");
    service.setProperties(scpKeys);
    CAPFile cap =
        CAPFile.from(
            Path.of(appRoot, "card/build/cap/vn/agricard/card/javacard/card.cap").toFile());

    try {
      service
          .openSession(ISD_AID)
          .load(PKG, cap.getBytes())
          .close()
          .run(card.getBasicChannel());
    } catch (Exception alreadyLoaded) {
      // Package may already exist in EEPROM; install below validates usability.
    }

    service
        .openSession(ISD_AID)
        .install(PKG, CLASS, "aid:" + instanceAid)
        .close()
        .run(card.getBasicChannel());
  }

  private static void verifyProvisionReadback(
      byte[] expectedProfile, byte[] actualProfile, byte[] expectedImage, byte[] actualImage)
      throws Exception {
    if (!Arrays.equals(actualProfile, expectedProfile)
        || !Arrays.equals(actualImage, expectedImage)) {
      System.err.println(
          "Readback lengths "
              + actualProfile.length
              + "/"
              + actualImage.length
              + "; mismatch positions "
              + Arrays.mismatch(actualProfile, expectedProfile)
              + "/"
              + Arrays.mismatch(actualImage, expectedImage));
      throw new Exception("Readback mismatch");
    }
  }

  // ---------------------------------------------------------------------------
  // Feature 2: Operations on existing provisioned cards
  // ---------------------------------------------------------------------------

  private static void handleExistingCardOperation(Card card, String[] fields) throws Exception {
    String operation = fields[0];
    String aid = fields[1];

    select(card, aid);
    byte[] status = send(card, INS_GET_STATUS, 0, null, true);
    if (status.length != 8 || status[7] != EXPECTED_CRYPTO_VERSION) {
      throw new GeneralSecurityException("Legacy card");
    }

    if ("PROVE".equals(operation)) {
      handleProveChallenge(card, fields[3]);
      return;
    }

    if (fields.length < 6 || fields[5].isBlank()) {
      throw new GeneralSecurityException("Missing enrolled key");
    }
    // RSA challenge-response must succeed before any PIN or data APDU.
    authenticate(card, fields[5]);

    if ("READ_PENDING".equals(operation) || "INSPECT_PENDING".equals(operation)) {
      // An interrupted CHANGE may never have reached the card. Reserve remaining
      // attempts for the cardholder once any PIN attempt has already failed.
      if (status[1] != MAX_PIN_TRIES) {
        System.out.println("ERROR|PinConfirmationRequired");
        return;
      }
      operation = "READ_PENDING".equals(operation) ? "READ" : "INSPECT";
    }

    switch (operation) {
      case "INSPECT" -> handleInspect(card, fields[2]);
      case "PHOTO" -> handleUpdatePhoto(card, fields[2], fields[4]);
      case "CHANGE" -> handleChangePin(card, fields[2], fields[3]);
      default -> handleVerifyOrRead(card, operation, fields[2]);
    }
  }

  private static void handleProveChallenge(Card card, String challengeHex) throws Exception {
    byte[] challenge = H.parseHex(challengeHex);
    if (challenge.length != CHALLENGE_BYTES) {
      throw new IllegalArgumentException("Challenge length");
    }
    byte[] signature = send(card, INS_SIGN_CHALLENGE, 0, challenge, true);
    System.out.println("OK|" + H.formatHex(signature));
  }

  private static void handleInspect(Card card, String pinHex) throws Exception {
    send(card, INS_VERIFY_PIN, 0, H.parseHex(pinHex), false);
    byte[] st = send(card, INS_GET_STATUS, 0, null, true);
    byte[] profile = read(card, INS_READ_PROFILE, readLength(st, 3));
    byte[] image = read(card, INS_READ_IMAGE, readLength(st, 5));
    byte[] rawProfileRecord = send(card, INS_READ_RAW_PROFILE, 0, null, true);
    byte[] rawImageRecord = send(card, INS_READ_RAW_IMAGE, 0, null, true);
    System.out.println(
        "OK|"
            + H.formatHex(profile)
            + "|"
            + H.formatHex(image)
            + "|"
            + H.formatHex(rawProfileRecord)
            + "|"
            + H.formatHex(rawImageRecord));
  }

  private static void handleUpdatePhoto(Card card, String pinHex, String photoHex) throws Exception {
    send(card, INS_VERIFY_PIN, 0, H.parseHex(pinHex), false);
    byte[] expected = H.parseHex(photoHex);
    write(card, INS_WRITE_IMAGE, expected);
    byte[] st = send(card, INS_GET_STATUS, 0, null, true);
    byte[] actual = read(card, INS_READ_IMAGE, readLength(st, 5));
    if (!Arrays.equals(expected, actual)) {
      throw new Exception("Photo readback mismatch");
    }
    System.out.println("OK|" + H.formatHex(actual));
  }

  private static void handleChangePin(Card card, String oldPinHex, String newPinHex)
      throws Exception {
    byte[] oldPin = H.parseHex(oldPinHex);
    byte[] newPin = H.parseHex(newPinHex);
    byte[] payload = new byte[1 + oldPin.length + newPin.length];
    payload[0] = (byte) oldPin.length;
    System.arraycopy(oldPin, 0, payload, 1, oldPin.length);
    System.arraycopy(newPin, 0, payload, 1 + oldPin.length, newPin.length);
    send(card, INS_CHANGE_PIN, 0, payload, false);
    System.out.println("OK");
  }

  private static void handleVerifyOrRead(Card card, String operation, String pinHex)
      throws Exception {
    send(card, INS_VERIFY_PIN, 0, H.parseHex(pinHex), false);
    byte[] st = send(card, INS_GET_STATUS, 0, null, true);
    byte[] profile = read(card, INS_READ_PROFILE, readLength(st, 3));
    byte[] image = "READ".equals(operation) ? read(card, INS_READ_IMAGE, readLength(st, 5)) : new byte[0];
    System.out.println("OK|" + H.formatHex(profile) + "|" + H.formatHex(image));
  }

  private static int readLength(byte[] status, int offset) {
    return ((status[offset] & 0xFF) << 8) | (status[offset + 1] & 0xFF);
  }
}
