package vn.agricard.card;

import javacard.framework.*;
import javacard.security.*;
import javacardx.crypto.*;

/**
 * Java Card 3.2 employee identity applet (one instance per employee).
 *
 * <p>Security model:
 * <ul>
 *   <li>PIN authentication managed by {@link OwnerPIN} (max 3 consecutive failures).</li>
 *   <li>Persistent profile and JPEG photo buffers store AES-256-GCM records only:
 *       {@code nonce[12] | ciphertext[200] | tag[16]}.</li>
 *   <li>Per-instance RSA-2048 keypair signs 32-byte server challenges before PIN verification.</li>
 * </ul>
 */
public final class EmployeeApplet extends Applet {

  // ---------------------------------------------------------------------------
  // APDU protocol & cryptographic layout constants
  // ---------------------------------------------------------------------------

  private static final byte CLA_PROPRIETARY = (byte) 0x80;

  // PIN instructions
  private static final byte INS_SET_PIN = 0x10;
  private static final byte INS_VERIFY_PIN = 0x20;
  private static final byte INS_CHANGE_PIN = 0x21;

  // Encrypted storage write & allocation instructions
  private static final byte INS_WRITE_PROFILE = 0x30;
  private static final byte INS_WRITE_IMAGE = 0x31;
  private static final byte INS_ALLOCATE_IMAGE = 0x32;

  // Encrypted storage read instructions (decrypted & raw ciphertext inspection)
  private static final byte INS_READ_PROFILE = 0x40;
  private static final byte INS_READ_IMAGE = 0x41;
  private static final byte INS_READ_RAW_PROFILE = 0x42;
  private static final byte INS_READ_RAW_IMAGE = 0x43;

  // Status & RSA challenge-response instructions
  private static final byte INS_GET_STATUS = 0x50;
  private static final byte INS_GET_RSA_MODULUS = 0x60;
  private static final byte INS_GET_RSA_EXPONENT = 0x61;
  private static final byte INS_SIGN_CHALLENGE = 0x62;

  // Status words
  private static final short SW_PIN_BLOCKED = (short) 0x6983;
  private static final short SW_PIN_TRIES_PREFIX = (short) 0x63C0;

  // Storage & buffer limits (CHUNK and RECORD names kept for APDU tamper-test fixture)
  private static final short CHUNK = 200;
  private static final short NONCE_LEN = 12;
  private static final short TAG_LEN = 16;
  private static final short RECORD = (short) (NONCE_LEN + CHUNK + TAG_LEN); // 228 bytes
  private static final short AAD_LEN = 5;
  private static final short INPUT_BUF_LEN = 240;
  private static final short OUTPUT_BUF_LEN = 256;
  private static final short MAX_PROFILE_LEN = 512;
  private static final short PROFILE_STORAGE_LEN = (short) (3 * RECORD); // 684 bytes
  private static final short MAX_IMAGE_LEN = 12288;
  private static final short RSA_CHUNK_MAX = 220;
  private static final short CHALLENGE_LEN = 32;
  private static final byte PIN_MIN_LEN = 4;
  private static final byte PIN_MAX_LEN = 8;
  private static final byte PIN_MAX_TRIES = 3;
  private static final byte AES_KEY_BYTES = 32;
  private static final byte CRYPTO_VERSION = 2;

  // ---------------------------------------------------------------------------
  // Per-instance persistent state (names `info` and `record` preserved for fixture)
  // ---------------------------------------------------------------------------

  private final OwnerPIN pin = new OwnerPIN(PIN_MAX_TRIES, PIN_MAX_LEN);
  private final byte[] info = new byte[PROFILE_STORAGE_LEN];
  private byte[] image;
  private final AESKey aes =
      (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_256, false);
  private final KeyPair rsa = new KeyPair(KeyPair.ALG_RSA_CRT, KeyBuilder.LENGTH_RSA_2048);

  private short infoLen;
  private short imageLen;
  private short imageTarget;
  private boolean ready;

  // ---------------------------------------------------------------------------
  // Shared transient scratch buffers & crypto engines (serialized basic channel)
  // ---------------------------------------------------------------------------

  private static byte[] input;
  private static byte[] record;
  private static byte[] aad;
  private static byte[] output;
  private static RandomData random;
  private static AEADCipher gcm;
  private static Signature signer;

  // ---------------------------------------------------------------------------
  // Lifecycle
  // ---------------------------------------------------------------------------

  private EmployeeApplet() {
    initSharedResources();
    initializeInstanceKeys();
  }

  private static void initSharedResources() {
    if (input != null) {
      return;
    }
    input = JCSystem.makeTransientByteArray(INPUT_BUF_LEN, JCSystem.CLEAR_ON_DESELECT);
    record = JCSystem.makeTransientByteArray(RECORD, JCSystem.CLEAR_ON_DESELECT);
    aad = JCSystem.makeTransientByteArray(AAD_LEN, JCSystem.CLEAR_ON_DESELECT);
    output = JCSystem.makeTransientByteArray(OUTPUT_BUF_LEN, JCSystem.CLEAR_ON_DESELECT);
    random = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
    gcm = (AEADCipher) Cipher.getInstance(AEADCipher.ALG_AES_GCM, false);
    signer = Signature.getInstance(Signature.ALG_RSA_SHA_256_PKCS1, false);
  }

  private void initializeInstanceKeys() {
    random.generateData(input, (short) 0, AES_KEY_BYTES);
    aes.setKey(input, (short) 0);
    clearInputBuffer();
    rsa.genKeyPair();
  }

  public static void install(byte[] bArray, short bOffset, byte bLength) {
    new EmployeeApplet().register(bArray, (short) (bOffset + 1), bArray[bOffset]);
  }

  public void deselect() {
    pin.reset();
  }

  // ---------------------------------------------------------------------------
  // APDU Dispatcher
  // ---------------------------------------------------------------------------

  public void process(APDU apdu) {
    if (selectingApplet()) {
      return;
    }
    byte[] buf = apdu.getBuffer();
    if (buf[ISO7816.OFFSET_CLA] != CLA_PROPRIETARY) {
      ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
    }

    byte ins = buf[ISO7816.OFFSET_INS];
    short offset = Util.getShort(buf, ISO7816.OFFSET_P1);
    validateP1P2(ins, offset);

    switch (ins) {
      case INS_SET_PIN:
        handleSetPin(apdu);
        break;
      case INS_VERIFY_PIN:
        handleVerifyPin(apdu);
        break;
      case INS_CHANGE_PIN:
        handleChangePin(apdu);
        break;
      case INS_WRITE_PROFILE:
      case INS_WRITE_IMAGE:
        requireAuthenticated();
        writeEncryptedRecord(ins, offset, receivePayload(apdu));
        break;
      case INS_ALLOCATE_IMAGE:
        handleAllocateImage(apdu);
        break;
      case INS_READ_PROFILE:
      case INS_READ_IMAGE:
        requireAuthenticated();
        readRecord(apdu, (byte) (ins - 0x10), offset, false);
        break;
      case INS_READ_RAW_PROFILE:
      case INS_READ_RAW_IMAGE:
        requireAuthenticated();
        readRecord(apdu, (byte) (ins - 0x12), offset, true);
        break;
      case INS_GET_STATUS:
        handleGetStatus(apdu, buf);
        break;
      case INS_GET_RSA_MODULUS:
        handleGetRsaModulus(apdu, offset);
        break;
      case INS_GET_RSA_EXPONENT:
        handleGetRsaExponent(apdu);
        break;
      case INS_SIGN_CHALLENGE:
        handleSignChallenge(apdu);
        break;
      default:
        ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
    }
  }

  private void validateP1P2(byte ins, short offset) {
    boolean usesOffset =
        ins == INS_WRITE_PROFILE
            || ins == INS_WRITE_IMAGE
            || ins == INS_READ_PROFILE
            || ins == INS_READ_IMAGE
            || ins == INS_READ_RAW_PROFILE
            || ins == INS_READ_RAW_IMAGE
            || ins == INS_GET_RSA_MODULUS;
    if (!usesOffset && offset != 0) {
      ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    }
  }

  // ---------------------------------------------------------------------------
  // Feature 1: PIN Management (SET / VERIFY / CHANGE)
  // ---------------------------------------------------------------------------

  private void handleSetPin(APDU apdu) {
    if (ready) {
      ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
    }
    short len = receivePayload(apdu);
    if (len < PIN_MIN_LEN || len > PIN_MAX_LEN) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    pin.update(input, (short) 0, (byte) len);
    ready = true;
    clearInputBuffer();
  }

  private void handleVerifyPin(APDU apdu) {
    short len = receivePayload(apdu);
    if (pin.getTriesRemaining() == 0) {
      ISOException.throwIt(SW_PIN_BLOCKED);
    }
    if (!ready || len < PIN_MIN_LEN || len > PIN_MAX_LEN) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    if (!pin.check(input, (short) 0, (byte) len)) {
      ISOException.throwIt((short) (SW_PIN_TRIES_PREFIX | pin.getTriesRemaining()));
    }
    clearInputBuffer();
  }

  private void handleChangePin(APDU apdu) {
    short len = receivePayload(apdu);
    if (len < (short) (1 + PIN_MIN_LEN + PIN_MIN_LEN)) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    byte oldLen = input[0];
    short newLen = (short) (len - 1 - oldLen);
    if (oldLen < PIN_MIN_LEN || oldLen > PIN_MAX_LEN || newLen < PIN_MIN_LEN || newLen > PIN_MAX_LEN) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    if (pin.getTriesRemaining() == 0) {
      ISOException.throwIt(SW_PIN_BLOCKED);
    }
    if (!pin.check(input, (short) 1, oldLen)) {
      ISOException.throwIt((short) (SW_PIN_TRIES_PREFIX | pin.getTriesRemaining()));
    }
    pin.update(input, (short) (1 + oldLen), (byte) newLen);
    clearInputBuffer();
  }

  // ---------------------------------------------------------------------------
  // Feature 2: Encrypted Persistent Storage (AES-256-GCM)
  // ---------------------------------------------------------------------------

  /** Reserves only the exact EEPROM capacity needed for this employee's JPEG portrait. */
  private void handleAllocateImage(APDU apdu) {
    requireAuthenticated();
    short len = receivePayload(apdu);
    if (len != 2) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    short target = Util.getShort(input, (short) 0);
    if (target < 1 || target > MAX_IMAGE_LEN) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    short capacity = (short) (((target + (CHUNK - 1)) / CHUNK) * RECORD);
    if (image == null || image.length < capacity) {
      image = new byte[capacity];
      if (JCSystem.isObjectDeletionSupported()) {
        JCSystem.requestObjectDeletion();
      }
    }
    imageTarget = target;
    imageLen = 0;
  }

  private void writeEncryptedRecord(byte type, short offset, short n) {
    short limit = type == INS_WRITE_PROFILE ? MAX_PROFILE_LEN : imageTarget;
    short length = type == INS_WRITE_PROFILE ? infoLen : imageLen;
    if (offset < 0
        || offset % CHUNK != 0
        || n < 1
        || n > CHUNK
        || offset + n > limit
        || (offset != 0 && offset != length)) {
      ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    }

    buildAad(type, offset, n);
    Util.arrayFillNonAtomic(input, n, (short) (CHUNK - n), (byte) 0);

    // Format: nonce[12] | ciphertext[200] | tag[16]
    random.generateData(record, (short) 0, NONCE_LEN);
    gcm.init(aes, Cipher.MODE_ENCRYPT, record, (short) 0, NONCE_LEN);
    gcm.updateAAD(aad, (short) 0, AAD_LEN);
    gcm.doFinal(input, (short) 0, CHUNK, record, NONCE_LEN);
    gcm.retrieveTag(record, (short) (NONCE_LEN + CHUNK), TAG_LEN);

    byte[] dest = type == INS_WRITE_PROFILE ? info : image;
    short recordOffset = (short) ((offset / CHUNK) * RECORD);

    JCSystem.beginTransaction();
    Util.arrayCopy(record, (short) 0, dest, recordOffset, RECORD);
    if (type == INS_WRITE_PROFILE) {
      infoLen = (short) (offset + n);
    } else {
      imageLen = (short) (offset + n);
    }
    JCSystem.commitTransaction();

    clearInputBuffer();
  }

  private void readRecord(APDU apdu, byte type, short offset, boolean raw) {
    short length = type == INS_WRITE_PROFILE ? infoLen : imageLen;
    if (offset < 0 || offset >= length || offset % CHUNK != 0) {
      ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    }
    short n = (short) (length - offset);
    if (n > CHUNK) {
      n = CHUNK;
    }

    byte[] src = type == INS_WRITE_PROFILE ? info : image;
    Util.arrayCopyNonAtomic(src, (short) ((offset / CHUNK) * RECORD), record, (short) 0, RECORD);

    if (raw) {
      sendLong(apdu, record, (short) 0, RECORD);
      return;
    }

    buildAad(type, offset, n);
    gcm.init(aes, Cipher.MODE_DECRYPT, record, (short) 0, NONCE_LEN);
    gcm.updateAAD(aad, (short) 0, AAD_LEN);
    gcm.doFinal(record, NONCE_LEN, CHUNK, input, (short) 0);
    if (!gcm.verifyTag(record, (short) (NONCE_LEN + CHUNK), TAG_LEN, TAG_LEN)) {
      clearInputBuffer();
      ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
    }

    // Final outgoing bytes must remain intact in APDU buffer until process() returns.
    Util.arrayCopyNonAtomic(input, (short) 0, apdu.getBuffer(), (short) 0, n);
    clearInputBuffer();
    apdu.setOutgoingAndSend((short) 0, n);
  }

  private void buildAad(byte type, short offset, short n) {
    aad[0] = type;
    Util.setShort(aad, (short) 1, offset);
    Util.setShort(aad, (short) 3, n);
  }

  // ---------------------------------------------------------------------------
  // Feature 3: Card Status & RSA-2048 Challenge-Response
  // ---------------------------------------------------------------------------

  private void handleGetStatus(APDU apdu, byte[] buf) {
    buf[0] = (byte) (ready ? 1 : 0);
    buf[1] = pin.getTriesRemaining();
    buf[2] = (byte) (pin.isValidated() ? 1 : 0);
    Util.setShort(buf, (short) 3, infoLen);
    Util.setShort(buf, (short) 5, imageLen);
    buf[7] = CRYPTO_VERSION;
    apdu.setOutgoingAndSend((short) 0, (short) 8);
  }

  private void handleGetRsaModulus(APDU apdu, short offset) {
    short total = ((RSAPublicKey) rsa.getPublic()).getModulus(output, (short) 0);
    if (offset < 0 || offset >= total) {
      ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    }
    short len = (short) (total - offset);
    if (len > RSA_CHUNK_MAX) {
      len = RSA_CHUNK_MAX;
    }
    sendLong(apdu, output, offset, len);
  }

  private void handleGetRsaExponent(APDU apdu) {
    short len = ((RSAPublicKey) rsa.getPublic()).getExponent(output, (short) 0);
    sendLong(apdu, output, (short) 0, len);
  }

  private void handleSignChallenge(APDU apdu) {
    if (!ready) {
      ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
    }
    short len = receivePayload(apdu);
    if (len != CHALLENGE_LEN) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    signer.init(rsa.getPrivate(), Signature.MODE_SIGN);
    short sigLen = signer.sign(input, (short) 0, len, output, (short) 0);
    sendLong(apdu, output, (short) 0, sigLen);
  }

  // ---------------------------------------------------------------------------
  // Low-level APDU & security helpers
  // ---------------------------------------------------------------------------

  private short receivePayload(APDU apdu) {
    short received = apdu.setIncomingAndReceive();
    short total = apdu.getIncomingLength();
    short copied = 0;
    if (total > INPUT_BUF_LEN) {
      ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    }
    while (copied < total) {
      if (received <= 0 || received > total - copied) {
        ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
      }
      Util.arrayCopyNonAtomic(apdu.getBuffer(), apdu.getOffsetCdata(), input, copied, received);
      copied += received;
      if (copied < total) {
        received = apdu.receiveBytes(apdu.getOffsetCdata());
      }
    }
    return total;
  }

  private void requireAuthenticated() {
    if (!ready || !pin.isValidated()) {
      ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
    }
  }

  private void clearInputBuffer() {
    Util.arrayFillNonAtomic(input, (short) 0, INPUT_BUF_LEN, (byte) 0);
  }

  private static void sendLong(APDU apdu, byte[] data, short offset, short len) {
    apdu.setOutgoing();
    apdu.setOutgoingLength(len);
    apdu.sendBytesLong(data, offset, len);
  }
}
