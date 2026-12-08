package vn.agricard.card;

import javacard.framework.*;
import javacard.security.*;
import javacardx.crypto.*;

/** One employee per instance. Persistent profile/photo buffers contain AES-GCM records only. */
public final class EmployeeApplet extends Applet {
  private static final short CHUNK = 200, RECORD = 228;
  private final OwnerPIN pin = new OwnerPIN((byte) 3, (byte) 8);
  // Per record: nonce[12] | ciphertext[200] | authentication tag[16].
  private final byte[] info = new byte[684];
  private byte[] image;
  // Instances share one package context and serialized basic-channel access. Reuse bounded
  // RAM scratch buffers; the AES/RSA keys and encrypted persistent data remain per-instance.
  private static byte[] input, record, aad, output;
  private final AESKey aes =
      (AESKey) KeyBuilder.buildKey(KeyBuilder.TYPE_AES, KeyBuilder.LENGTH_AES_256, false);
  private final KeyPair rsa = new KeyPair(KeyPair.ALG_RSA_CRT, KeyBuilder.LENGTH_RSA_2048);
  private static RandomData random;
  private static AEADCipher gcm;
  private static Signature signer;
  private short infoLen, imageLen, imageTarget;
  private boolean ready;

  private EmployeeApplet() {
    if (input == null) {
      input = JCSystem.makeTransientByteArray((short) 240, JCSystem.CLEAR_ON_DESELECT);
      record = JCSystem.makeTransientByteArray(RECORD, JCSystem.CLEAR_ON_DESELECT);
      aad = JCSystem.makeTransientByteArray((short) 5, JCSystem.CLEAR_ON_DESELECT);
      output = JCSystem.makeTransientByteArray((short) 256, JCSystem.CLEAR_ON_DESELECT);
      random = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
      gcm = (AEADCipher) Cipher.getInstance(AEADCipher.ALG_AES_GCM, false);
      signer = Signature.getInstance(Signature.ALG_RSA_SHA_256_PKCS1, false);
    }
    random.generateData(input, (short) 0, (short) 32);
    aes.setKey(input, (short) 0);
    Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
    rsa.genKeyPair();
  }

  public static void install(byte[] b, short o, byte n) {
    new EmployeeApplet().register(b, (short) (o + 1), b[o]);
  }

  public void deselect() {
    pin.reset();
  }

  private short receive(APDU a) {
    short n = a.setIncomingAndReceive(), total = a.getIncomingLength(), copied = 0;
    if (total > 240) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
    while (copied < total) {
      if (n <= 0 || n > total - copied) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
      Util.arrayCopyNonAtomic(a.getBuffer(), a.getOffsetCdata(), input, copied, n);
      copied += n;
      if (copied < total) n = a.receiveBytes(a.getOffsetCdata());
    }
    return total;
  }

  private void require() {
    if (!ready || !pin.isValidated())
      ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
  }

  private void metadata(byte type, short offset, short n) {
    aad[0] = type;
    Util.setShort(aad, (short) 1, offset);
    Util.setShort(aad, (short) 3, n);
  }

  private void write(byte type, short offset, short n) {
    short limit = type == 0x30 ? (short) 512 : imageTarget;
    short length = type == 0x30 ? infoLen : imageLen;
    if (offset < 0
        || offset % CHUNK != 0
        || n < 1
        || n > CHUNK
        || offset + n > limit
        || (offset != 0 && offset != length)) ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    metadata(type, offset, n);
    Util.arrayFillNonAtomic(input, n, (short) (CHUNK - n), (byte) 0);
    random.generateData(record, (short) 0, (short) 12);
    gcm.init(aes, Cipher.MODE_ENCRYPT, record, (short) 0, (short) 12);
    gcm.updateAAD(aad, (short) 0, (short) 5);
    gcm.doFinal(input, (short) 0, CHUNK, record, (short) 12);
    gcm.retrieveTag(record, (short) 212, (short) 16);
    byte[] dest = type == 0x30 ? info : image;
    JCSystem.beginTransaction();
    Util.arrayCopy(record, (short) 0, dest, (short) ((offset / CHUNK) * RECORD), RECORD);
    if (type == 0x30) infoLen = (short) (offset + n);
    else imageLen = (short) (offset + n);
    JCSystem.commitTransaction();
    Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
  }

  private void read(APDU a, byte type, short offset, boolean raw) {
    short length = type == 0x30 ? infoLen : imageLen;
    if (offset < 0 || offset >= length || offset % CHUNK != 0)
      ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    short n = (short) (length - offset);
    if (n > CHUNK) n = CHUNK;
    byte[] src = type == 0x30 ? info : image;
    Util.arrayCopyNonAtomic(src, (short) ((offset / CHUNK) * RECORD), record, (short) 0, RECORD);
    if (raw) {
      a.setOutgoing();
      a.setOutgoingLength(RECORD);
      a.sendBytesLong(record, (short) 0, RECORD);
      return;
    }
    metadata(type, offset, n);
    gcm.init(aes, Cipher.MODE_DECRYPT, record, (short) 0, (short) 12);
    gcm.updateAAD(aad, (short) 0, (short) 5);
    gcm.doFinal(record, (short) 12, CHUNK, input, (short) 0);
    if (!gcm.verifyTag(record, (short) 212, (short) 16, (short) 16)) {
      Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
      ISOException.throwIt(ISO7816.SW_SECURITY_STATUS_NOT_SATISFIED);
    }
    // The final outgoing bytes must remain intact until process() returns.
    Util.arrayCopyNonAtomic(input, (short) 0, a.getBuffer(), (short) 0, n);
    Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
    a.setOutgoingAndSend((short) 0, n);
  }

  public void process(APDU a) {
    if (selectingApplet()) return;
    byte[] b = a.getBuffer();
    if (b[0] != (byte) 0x80) ISOException.throwIt(ISO7816.SW_CLA_NOT_SUPPORTED);
    byte ins = b[1];
    short offset = Util.getShort(b, (short) 2), n;
    if (ins != 0x30
        && ins != 0x31
        && ins != 0x40
        && ins != 0x41
        && ins != 0x42
        && ins != 0x43
        && ins != 0x60
        && offset != 0) ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
    switch (ins) {
      case 0x10:
        if (ready) ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        n = receive(a);
        if (n < 4 || n > 8) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        pin.update(input, (short) 0, (byte) n);
        ready = true;
        Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
        break;
      case 0x20:
        n = receive(a);
        if (pin.getTriesRemaining() == 0) ISOException.throwIt((short) 0x6983);
        if (!ready || n < 4 || n > 8) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        if (!pin.check(input, (short) 0, (byte) n))
          ISOException.throwIt((short) (0x63C0 | pin.getTriesRemaining()));
        Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
        break;
      case 0x21:
        n = receive(a);
        if (n < 9) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        byte old = input[0];
        short fresh = (short) (n - 1 - old);
        if (old < 4 || old > 8 || fresh < 4 || fresh > 8)
          ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        if (pin.getTriesRemaining() == 0) ISOException.throwIt((short) 0x6983);
        if (!pin.check(input, (short) 1, old))
          ISOException.throwIt((short) (0x63C0 | pin.getTriesRemaining()));
        pin.update(input, (short) (1 + old), (byte) fresh);
        Util.arrayFillNonAtomic(input, (short) 0, (short) 240, (byte) 0);
        break;
      case 0x30:
      case 0x31:
        require();
        write(ins, offset, receive(a));
        break;
      case 0x32: // Reserve only the storage needed for this JPEG, not 12 KB for every employee.
        require();
        n = receive(a);
        if (n != 2) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        short target = Util.getShort(input, (short) 0);
        if (target < 1 || target > 12288) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        short capacity = (short) (((target + 199) / CHUNK) * RECORD);
        if (image == null || image.length < capacity) {
          image = new byte[capacity];
          if (JCSystem.isObjectDeletionSupported()) JCSystem.requestObjectDeletion();
        }
        imageTarget = target;
        imageLen = 0;
        break;
      case 0x40:
      case 0x41:
        require();
        read(a, (byte) (ins - 0x10), offset, false);
        break;
      case 0x42:
      case 0x43:
        require();
        read(a, (byte) (ins - 0x12), offset, true);
        break;
      case 0x50:
        b[0] = (byte) (ready ? 1 : 0);
        b[1] = pin.getTriesRemaining();
        b[2] = (byte) (pin.isValidated() ? 1 : 0);
        Util.setShort(b, (short) 3, infoLen);
        Util.setShort(b, (short) 5, imageLen);
        b[7] = 2;
        a.setOutgoingAndSend((short) 0, (short) 8);
        break;
      case 0x60:
        n = ((RSAPublicKey) rsa.getPublic()).getModulus(output, (short) 0);
        if (offset < 0 || offset >= n) ISOException.throwIt(ISO7816.SW_INCORRECT_P1P2);
        n = (short) (n - offset);
        if (n > 220) n = 220;
        a.setOutgoing();
        a.setOutgoingLength(n);
        a.sendBytesLong(output, offset, n);
        break;
      case 0x61:
        n = ((RSAPublicKey) rsa.getPublic()).getExponent(output, (short) 0);
        a.setOutgoing();
        a.setOutgoingLength(n);
        a.sendBytesLong(output, (short) 0, n);
        break;
      case 0x62:
        if (!ready) ISOException.throwIt(ISO7816.SW_CONDITIONS_NOT_SATISFIED);
        n = receive(a);
        if (n != 32) ISOException.throwIt(ISO7816.SW_WRONG_LENGTH);
        signer.init(rsa.getPrivate(), Signature.MODE_SIGN);
        n = signer.sign(input, (short) 0, n, output, (short) 0);
        a.setOutgoing();
        a.setOutgoingLength(n);
        a.sendBytesLong(output, (short) 0, n);
        break;
      default:
        ISOException.throwIt(ISO7816.SW_INS_NOT_SUPPORTED);
    }
  }
}
