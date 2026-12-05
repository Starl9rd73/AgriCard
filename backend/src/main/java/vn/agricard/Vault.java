package vn.agricard;

import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.stereotype.Component;

@Component
public class Vault {
  private final byte[] key;

  public Vault(
      @org.springframework.beans.factory.annotation.Value("${AGRI_MASTER_KEY}")
          String configuredKey) {
    key = HexFormat.of().parseHex(configuredKey);
    if (key.length != 32) throw new IllegalArgumentException("AES key must contain 32 bytes");
  }

  public String encrypt(String value) {
    try {
      byte[] iv = new byte[12];
      new SecureRandom().nextBytes(iv);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
      return Base64.getEncoder().encodeToString(iv)
          + "."
          + Base64.getEncoder()
              .encodeToString(c.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("Encryption failed");
    }
  }

  public String decrypt(String value) {
    try {
      String[] p = value.split("\\.");
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(
          Cipher.DECRYPT_MODE,
          new SecretKeySpec(key, "AES"),
          new GCMParameterSpec(128, Base64.getDecoder().decode(p[0])));
      return new String(
          c.doFinal(Base64.getDecoder().decode(p[1])), java.nio.charset.StandardCharsets.UTF_8);
    } catch (Exception e) {
      throw new IllegalStateException("Cannot decrypt card PIN");
    }
  }
}
