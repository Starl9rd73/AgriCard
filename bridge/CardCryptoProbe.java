import com.oracle.smartcardio.socket.SocketCardTerminalProvider;
import java.net.*;
import java.security.*;
import java.util.*;
import javax.smartcardio.*;

/**
 * Direct APDU crypto regression probe against a disposable simulator (never
 * employee cards).
 */
public final class CardCryptoProbe {

  private static final int INS_VERIFY_PIN = 0x20;
  private static final int INS_WRITE_PROFILE = 0x30;
  private static final int INS_WRITE_IMAGE = 0x31;
  private static final int INS_READ_PROFILE = 0x40;
  private static final int INS_READ_IMAGE = 0x41;
  private static final int INS_READ_RAW_PROFILE = 0x42;
  private static final int INS_SIGN_CHALLENGE = 0x62;

  private static final int SW_WRONG_LENGTH = 0x6700;
  private static final int SW_SECURITY_NOT_SATISFIED = 0x6982;
  private static final int SW_PIN_BLOCKED = 0x6983;
  private static final int SW_INCORRECT_P1P2 = 0x6A86;
  private static final int SW_INS_NOT_SUPPORTED = 0x6D00;

  private CardCryptoProbe() {
  }

  public static void main(String[] args) throws Exception {
    int port = Integer.parseInt(args[0]);
    String aid = args[1];
    boolean tamperFixture = args.length > 2 && "tamper-fixture".equals(args[2]);

    Card card = connect(port);
    try {
      CardWorker.select(card, aid);
      verifyUnauthenticatedGuards(card);
      verifyRsaChallengeResponse(card);

      CardWorker.send(card, INS_VERIFY_PIN, 0, "123456".getBytes(), false);
      byte[] profile = randomBytes(512);
      byte[] image = randomBytes(12288);

      verifyEncryptedRoundtripAndNonceFreshness(card, profile, image);
      verifyOffsetAndLengthBoundaries(card);
      verifyDeselectResetsPinAndPreservesData(card, aid, profile);

      if (tamperFixture) {
        verifyGcmTamperDetection(card, profile);
      } else {
        expectSw(card, 0x7F, 0, new byte[] { 12 }, false, SW_INS_NOT_SUPPORTED);
      }

      verifyPinLockout(card, aid);
    } finally {
      card.disconnect(true);
    }
  }

  private static Card connect(int port) throws Exception {
    Security.addProvider(new SocketCardTerminalProvider());
    TerminalFactory tf = TerminalFactory.getInstance(
        "SocketCardTerminalFactoryType",
        List.of(new InetSocketAddress("127.0.0.1", port)),
        "SocketCardTerminalProvider");
    return tf.terminals().list().get(0).connect("*");
  }

  private static byte[] randomBytes(int length) {
    byte[] bytes = new byte[length];
    new SecureRandom().nextBytes(bytes);
    return bytes;
  }

  private static void verifyUnauthenticatedGuards(Card card) throws Exception {
    expectSw(card, INS_READ_PROFILE, 0, null, true, SW_SECURITY_NOT_SATISFIED);
    expectSw(card, INS_READ_RAW_PROFILE, 0, null, true, SW_SECURITY_NOT_SATISFIED);
    expectSw(card, INS_SIGN_CHALLENGE, 0, new byte[31], true, SW_WRONG_LENGTH);
  }

  private static void verifyRsaChallengeResponse(Card card) throws Exception {
    PublicKey enrolledKey = CardWorker.publicKey(card);
    byte[] challenge = randomBytes(32);
    byte[] proof = CardWorker.send(card, INS_SIGN_CHALLENGE, 0, challenge, true);

    Signature verifier = Signature.getInstance("SHA256withRSA");
    verifier.initVerify(enrolledKey);
    verifier.update(challenge);
    check(verifier.verify(proof), "actual applet RSA proof before PIN");

    challenge[0] ^= 1;
    verifier.initVerify(enrolledKey);
    verifier.update(challenge);
    check(!verifier.verify(proof), "old proof rejects new challenge");

    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    verifier.initVerify(generator.generateKeyPair().getPublic());
    challenge[0] ^= 1;
    verifier.update(challenge);
    check(!verifier.verify(proof), "another card public key rejected");
  }

  private static void verifyEncryptedRoundtripAndNonceFreshness(
      Card card, byte[] profile, byte[] image) throws Exception {
    CardWorker.write(card, INS_WRITE_PROFILE, profile);
    CardWorker.write(card, INS_WRITE_IMAGE, image);
    check(Arrays.equals(profile, CardWorker.read(card, INS_READ_PROFILE, 512)), "512-byte profile roundtrip");
    check(Arrays.equals(image, CardWorker.read(card, INS_READ_IMAGE, 12288)), "12288-byte image roundtrip");

    byte[] firstRecord = CardWorker.send(card, INS_READ_RAW_PROFILE, 0, null, true);
    check(
        firstRecord.length == 228
            && !Arrays.equals(Arrays.copyOfRange(firstRecord, 12, 212), Arrays.copyOf(profile, 200)),
        "persistent record contains ciphertext");

    CardWorker.write(card, INS_WRITE_PROFILE, profile);
    check(
        !Arrays.equals(firstRecord, CardWorker.send(card, INS_READ_RAW_PROFILE, 0, null, true)),
        "same data rewritten with fresh nonce");
  }

  private static void verifyOffsetAndLengthBoundaries(Card card) throws Exception {
    expectSw(card, INS_WRITE_PROFILE, 1, new byte[1], false, SW_INCORRECT_P1P2);
    expectSw(card, INS_WRITE_PROFILE, 400, new byte[113], false, SW_INCORRECT_P1P2);
    expectSw(card, INS_READ_PROFILE, 600, null, true, SW_INCORRECT_P1P2);
  }

  private static void verifyDeselectResetsPinAndPreservesData(
      Card card, String aid, byte[] expectedProfile) throws Exception {
    CardWorker.select(card, aid);
    expectSw(card, INS_READ_PROFILE, 0, null, true, SW_SECURITY_NOT_SATISFIED);
    CardWorker.send(card, INS_VERIFY_PIN, 0, "123456".getBytes(), false);
    check(
        Arrays.equals(expectedProfile, CardWorker.read(card, INS_READ_PROFILE, 512)),
        "data persists after deselect/reselect");
  }

  private static void verifyGcmTamperDetection(Card card, byte[] profile) throws Exception {
    verifySingleGcmFault(card, profile, 1, "GCM rejects modified ciphertext");
    verifySingleGcmFault(card, profile, 2, "GCM rejects modified tag");
    verifySingleGcmFault(card, profile, 3, "GCM rejects swapped profile records");
  }

  private static void verifySingleGcmFault(
      Card card, byte[] profile, int tailLength, String name) throws Exception {
    byte[] prefix = Arrays.copyOf(profile, 400);
    CardWorker.write(card, INS_WRITE_PROFILE, prefix);
    if (!Arrays.equals(prefix, CardWorker.read(card, INS_READ_PROFILE, 400))) {
      throw new AssertionError(name + ": original profile did not roundtrip");
    }
    byte[] first = CardWorker.send(card, INS_READ_RAW_PROFILE, 0, null, true);
    byte[] second = CardWorker.send(card, INS_READ_RAW_PROFILE, 200, null, true);

    // In the fixture CAP the length of this final write selects a single storage
    // fault.
    CardWorker.send(card, INS_WRITE_PROFILE, 400, Arrays.copyOfRange(profile, 400, 400 + tailLength), false);
    switch (tailLength) {
      case 1 -> first[12] ^= 1;
      case 2 -> first[212] ^= 1;
      case 3 -> {
        byte[] originalFirst = first;
        first = second;
        second = originalFirst;
      }
      default -> throw new IllegalArgumentException("Unknown GCM fixture");
    }

    if (!Arrays.equals(first, CardWorker.send(card, INS_READ_RAW_PROFILE, 0, null, true))

        || !Arrays.equals(second, CardWorker.send(card, INS_READ_RAW_PROFILE, 200, null, true))) {
      throw new AssertionError(name + ": stored records did not match the expected fault");

    }
    expectSw(card, INS_READ_PROFILE, 0, null, true, SW_SECURITY_NOT_SATISFIED, name + " (SW 6982)");
  }

  private static void verifyPinLockout(Card card, String aid) throws Exception {
    CardWorker.select(card, aid);
    expectSw(card, INS_VERIFY_PIN, 0, "000000".getBytes(), false, 0x63C2);
    expectSw(card, INS_VERIFY_PIN, 0, "000000".getBytes(), false, 0x63C1);
    expectSw(card, INS_VERIFY_PIN, 0, "000000".getBytes(), false, 0x63C0);
    expectSw(card, INS_VERIFY_PIN, 0, "123456".getBytes(), false, SW_PIN_BLOCKED);
  }

  private static void check(boolean ok, String name) {
    if (!ok) {
      throw new AssertionError(name);
    }
    System.out.println("PASS " + name);
  }

  private static void expectSw(
      Card card, int ins, int offset, byte[] data, boolean read, int expected) throws Exception {
    expectSw(
        card,
        ins,
        offset,
        data,
        read,
        expected,
        "SW " + Integer.toHexString(expected) + " INS " + Integer.toHexString(ins));
  }

  private static void expectSw(
      Card card, int ins, int offset, byte[] data, boolean read, int expected, String name)
      throws Exception {
    try {
      CardWorker.send(card, ins, offset, data, read);
      throw new AssertionError(name + ": read or command unexpectedly succeeded");
    } catch (CardWorker.SW e) {
      if (e.value != expected) {
        throw new AssertionError(name + ": unexpected SW " + Integer.toHexString(e.value));
      }
      System.out.println("PASS " + name);
    }
  }
}
