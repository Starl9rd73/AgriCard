package vn.agricard;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import org.springframework.stereotype.Service;

/**
 * Serializes all Java Card applet lifecycle, verification, crypto inspection, and PIN change
 * operations across admin and kiosk workflows.
 */
@Service
public class CardService {

  private static final int MAX_PROFILE_ASCII_BYTES = 512;
  private static final int REQUIRED_CRYPTO_VERSION = 2;

  private final Api core;

  public CardService(Api core) {
    this.core = core;
  }

  private record CardLoginOutcome(Map<String, Object> card, Api.Fault rejection) {}

  // ---------------------------------------------------------------------------
  // Card request review & provisioning
  // ---------------------------------------------------------------------------

  public List<Map<String, Object>> listRequests() {
    return core.db.queryForList(
        "SELECT"
            + " r.id,r.user_id,r.full_name,r.dob,r.cccd,r.photo,r.status,r.note,r.created_at,u.username"
            + " FROM card_requests r JOIN app_users u ON u.id=r.user_id ORDER BY r.id DESC");
  }

  public void reviewRequest(Api.Session admin, long requestId, String status, String note) {
    Api.need(List.of("REVISION", "REJECTED").contains(status), "Trạng thái không hợp lệ.");
    int updated =
        core.db.update(
            "UPDATE card_requests SET status=?,note=?,reviewer_id=?,updated_at=now() WHERE id=?"
                + " AND status IN ('PENDING','FAILED')",
            status,
            note,
            admin.user,
            requestId);
    Api.need(updated == 1, "Yêu cầu đã được xử lý.");
  }

  public synchronized Map<String, Object> issueCard(
      Api.Session admin, long requestId, long groupId) {
    core.one("SELECT id FROM permission_groups WHERE id=?", groupId);
    Map<String, Object> req = core.one("SELECT * FROM card_requests WHERE id=?", requestId);
    Api.need(
        List.of("PENDING", "FAILED").contains(req.get("status")),
        "Yêu cầu không thể cấp thẻ ở trạng thái này.");

    long userId = Api.num(req.get("user_id"));
    long existingCards =
        core.db.queryForObject(
            "SELECT count(*) FROM cards WHERE user_id=? AND status IN"
                + " ('ACTIVE','LOCKED','PIN_BLOCKED')",
            Long.class,
            userId);
    Api.need(existingCards == 0, "Nhân viên đã có thẻ. Thu hồi thẻ cũ trước.");

    String serial = "AG-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    String aid =
        "F041475249" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
    String profileAscii = buildAsciiProfile(serial, userId, req);

    long cardId = createProvisioningRecord(admin.user, userId, requestId, serial, aid, profileAscii, req);
    try {
      String photo = req.get("photo").toString();
      String imageHex =
          HexFormat.of()
              .formatHex(Base64.getDecoder().decode(photo.substring(photo.indexOf(',') + 1)));
      String[] provisioned =
          core.gateway.call(
              "PROVISION",
              aid,
              core.vault.decrypt(req.get("pin_cipher").toString()),
              HexFormat.of().formatHex(profileAscii.getBytes(StandardCharsets.US_ASCII)),
              imageHex);

      core.tx.executeWithoutResult(
          t -> {
            core.db.update(
                "UPDATE cards SET status='ACTIVE',crypto_version=2,rsa_public_key=? WHERE id=?",
                provisioned[3],
                cardId);
            core.db.update(
                "UPDATE card_requests SET status='ISSUED',note='',updated_at=now() WHERE id=?",
                requestId);
            core.db.update("UPDATE app_users SET group_id=? WHERE id=?", groupId, userId);
            core.log(admin.user, null, null, "CARD_ISSUE", serial, "SUCCESS");
          });
      return Map.of("serial", serial, "id", cardId);
    } catch (Exception e) {
      core.db.update("UPDATE cards SET status='FAILED' WHERE id=?", cardId);
      core.db.update(
          "UPDATE card_requests SET status='FAILED',note='Ghi thẻ chưa hoàn tất. Admin có thể thử"
              + " lại.',updated_at=now() WHERE id=?",
          requestId);
      core.log(admin.user, null, null, "CARD_ISSUE", serial, "FAILED");
      throw e;
    }
  }

  private String buildAsciiProfile(String serial, long userId, Map<String, Object> req) {
    String raw =
        serial
            + "|"
            + userId
            + "|"
            + req.get("full_name")
            + "|"
            + req.get("dob")
            + "|"
            + req.get("cccd");
    String normalized =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .replace('Đ', 'D')
            .replace('đ', 'd')
            .replaceAll("[^\\x20-\\x7E]", "");
    Api.need(
        normalized.getBytes(StandardCharsets.US_ASCII).length <= MAX_PROFILE_ASCII_BYTES,
        "Hồ sơ thẻ quá dài.");
    return normalized;
  }

  private long createProvisioningRecord(
      long adminId,
      long userId,
      long requestId,
      String serial,
      String aid,
      String profileAscii,
      Map<String, Object> req) {
    return core.tx.execute(
        t -> {
          core.db.update(
              "UPDATE card_requests SET status='PROVISIONING',reviewer_id=?,updated_at=now()"
                  + " WHERE id=?",
              adminId,
              requestId);
          return core.db.queryForObject(
              "INSERT INTO"
                  + " cards(user_id,request_id,serial,aid,status,profile_ascii,photo,pin_cipher)"
                  + " VALUES(?,?,?,?,'PROVISIONING',?,?,?) RETURNING id",
              Long.class,
              userId,
              requestId,
              serial,
              aid,
              profileAscii,
              req.get("photo"),
              req.get("pin_cipher"));
        });
  }

  // ---------------------------------------------------------------------------
  // Admin card inspection & status management
  // ---------------------------------------------------------------------------

  public List<Map<String, Object>> listCards() {
    return core.db.queryForList(
        "SELECT"
            + " c.id,c.user_id,c.serial,c.aid,c.status,c.photo,c.profile_ascii,c.issued_at,c.crypto_version,u.full_name"
            + " FROM cards c JOIN app_users u ON u.id=c.user_id ORDER BY c.id DESC");
  }

  public void updateCardStatus(Api.Session admin, long cardId, String status) {
    Api.need(List.of("ACTIVE", "LOCKED", "REVOKED").contains(status), "Trạng thái không hợp lệ.");
    Map<String, Object> card = core.one("SELECT * FROM cards WHERE id=?", cardId);
    Api.need(
        !"PIN_BLOCKED".equals(card.get("status")) || "REVOKED".equals(status),
        "PIN đã khóa: cần thu hồi và cấp lại thẻ.");
    Api.need(
        List.of("ACTIVE", "LOCKED", "PIN_BLOCKED").contains(card.get("status")),
        "Thẻ đã thu hồi hoặc cấp lỗi.");

    core.db.update("UPDATE cards SET status=? WHERE id=?", status, cardId);
    core.invalidateCardSessions(cardId);
    core.log(admin.user, null, null, "CARD_" + status, card.get("serial").toString(), "SUCCESS");
  }

  public synchronized Map<String, Object> readCard(long cardId) {
    String[] result = readWithStoredPin(cardId, "READ");
    return Map.of(
        "profile",
        decodeAsciiHex(result[1]),
        "photo",
        encodeJpegDataUrl(result[2]),
        "source",
        "Oracle Java Card Simulator · APDU");
  }

  public synchronized Map<String, Object> inspectCrypto(Api.Session admin, long cardId) {
    Map<String, Object> card = core.one("SELECT * FROM cards WHERE id=?", cardId);
    Api.need("ACTIVE".equals(card.get("status")), "Chỉ kiểm tra thẻ đang hoạt động.");
    requireCrypto(card);

    byte[] challenge = CardRsa.challenge();
    String[] proof =
        core.gateway.call(
            "PROVE", card.get("aid").toString(), "", HexFormat.of().formatHex(challenge), "");
    byte[] signature = HexFormat.of().parseHex(proof[1]);
    boolean verified = CardRsa.verify(card.get("rsa_public_key").toString(), challenge, signature);

    core.log(
        admin.user,
        null,
        null,
        "CARD_RSA_VERIFY",
        card.get("serial").toString(),
        verified ? "SUCCESS" : "REJECTED");
    if (!verified) {
      throw new Api.Fault(401, "RSA: thẻ không khớp khóa công khai đã đăng ký.");
    }

    String[] data = readWithStoredPin(cardId, "INSPECT");
    return Map.ofEntries(
        Map.entry("aid", card.get("aid")),
        Map.entry("serial", card.get("serial")),
        Map.entry("rsaVerified", true),
        Map.entry("challenge", HexFormat.of().formatHex(challenge)),
        Map.entry("signature", proof[1]),
        Map.entry("publicKey", card.get("rsa_public_key")),
        Map.entry("algorithm", "AES-256-GCM / RSA-2048 SHA-256 PKCS#1 v1.5"),
        Map.entry("profile", decodeAsciiHex(data[1])),
        Map.entry("photo", encodeJpegDataUrl(data[2])),
        Map.entry("profileRecord", data[3]),
        Map.entry("photoRecord", data[4]),
        Map.entry("source", "Oracle Java Card Simulator / APDU"));
  }

  // ---------------------------------------------------------------------------
  // Kiosk authentication & PIN change
  // ---------------------------------------------------------------------------

  public List<Map<String, Object>> listActiveKioskCards() {
    return core.db.queryForList(
        "SELECT c.id,c.serial,u.full_name FROM cards c JOIN app_users u ON u.id=c.user_id WHERE"
            + " c.status='ACTIVE' AND u.active ORDER BY c.id");
  }

  public synchronized Map<String, Object> loginKiosk(long cardId, String pin) {
    CardLoginOutcome outcome = core.tx.execute(t -> verifyKioskCard(cardId, pin));
    if (outcome.rejection() != null) {
      throw outcome.rejection();
    }

    Map<String, Object> card = outcome.card();
    long userId = Api.num(card.get("user_id"));
    Api.Session session = new Api.Session(userId, cardId, "KIOSK");
    core.log(userId, null, null, "CARD_LOGIN", card.get("serial").toString(), "SUCCESS");

    return Map.of(
        "token",
        core.token(session),
        "name",
        card.get("full_name"),
        "photo",
        card.get("photo"),
        "serial",
        card.get("serial"),
        "expiresAt",
        session.last + Api.KIOSK_TIMEOUT_MS);
  }

  public synchronized void changeKioskPin(Api.Session session, String oldPin, String newPin) {
    Api.need(!oldPin.equals(newPin), "PIN mới phải khác PIN hiện tại.");

    // Commit intent BEFORE issuing CHANGE so crash recovery can reconcile the pending PIN.
    String encryptedNewPin = core.vault.encrypt(newPin);
    int marked =
        core.db.update(
            "UPDATE cards SET pending_pin_cipher=? WHERE id=? AND status='ACTIVE' "
                + "AND pending_pin_cipher IS NULL",
            encryptedNewPin,
            session.card);
    if (marked != 1) {
      throw new Api.Fault(409, "Vui lòng đăng nhập lại tại kiosk để xác nhận PIN hiện tại.");
    }

    Api.Fault failure =
        core.tx.execute(
            t -> {
              Map<String, Object> card =
                  core.one("SELECT * FROM cards WHERE id=? FOR UPDATE", session.card);
              if (!encryptedNewPin.equals(card.get("pending_pin_cipher"))
                  || !"ACTIVE".equals(card.get("status"))) {
                throw new Api.Fault(409, "Trạng thái thẻ đã thay đổi. Vui lòng đăng nhập lại.");
              }
              try {
                String newPinHex =
                    HexFormat.of().formatHex(newPin.getBytes(StandardCharsets.US_ASCII));
                cardCall(card, "CHANGE", oldPin, newPinHex, "");
              } catch (Api.Fault e) {
                if (e.status == 503) {
                  // Transport outcome unknown; retain pending_pin_cipher for reconciliation.
                  core.log(
                      session.user,
                      null,
                      null,
                      "PIN_CHANGE_PENDING",
                      (String) card.get("serial"),
                      "PENDING");
                  return new Api.Fault(
                      503,
                      "Chưa xác nhận được kết quả đổi PIN. Khi có kết nối, "
                          + "hãy đăng nhập lại tại kiosk bằng PIN hiện tại.");
                }
                core.db.update("UPDATE cards SET pending_pin_cipher=NULL WHERE id=?", session.card);
                if (e.status == 423) {
                  core.db.update("UPDATE cards SET status='PIN_BLOCKED' WHERE id=?", session.card);
                  core.invalidateCardSessions(session.card);
                }
                core.log(
                    session.user, null, null, "PIN_CHANGE_FAILED", "Thẻ từ chối đổi PIN", "REJECTED");
                return e;
              }

              saveConfirmedPin(card, encryptedNewPin);
              core.log(session.user, null, null, "PIN_CHANGE", "Đổi PIN thành công", "SUCCESS");
              return null;
            });

    if (failure != null) {
      throw failure;
    }
    session.last = System.currentTimeMillis();
  }

  // ---------------------------------------------------------------------------
  // Internal APDU & PIN synchronization helpers
  // ---------------------------------------------------------------------------

  private CardLoginOutcome verifyKioskCard(long cardId, String pin) {
    Map<String, Object> card =
        core.one(
            "SELECT c.*,u.active,u.full_name FROM cards c JOIN app_users u ON u.id=c.user_id WHERE"
                + " c.id=? FOR UPDATE OF c",
            cardId);
    Api.need(
        "ACTIVE".equals(card.get("status")) && Boolean.TRUE.equals(card.get("active")),
        "Thẻ hoặc tài khoản không hoạt động.");

    String[] result;
    try {
      result = cardCall(card, "VERIFY", pin, "", "");
    } catch (Api.Fault e) {
      core.log(
          Api.num(card.get("user_id")),
          null,
          null,
          "CARD_AUTH_FAILED",
          e.status == 423 ? "PIN khóa" : "Xác thực không thành công",
          "REJECTED");
      if (e.status == 423) {
        core.db.update("UPDATE cards SET status='PIN_BLOCKED' WHERE id=?", cardId);
        core.invalidateCardSessions(cardId);
      }
      return new CardLoginOutcome(card, e);
    }

    verifyProfile(card, result);
    if (card.get("pending_pin_cipher") != null
        || !pin.equals(core.vault.decrypt((String) card.get("pin_cipher")))) {
      saveConfirmedPin(card, core.vault.encrypt(pin));
      core.log(0, null, null, "PIN_SYNC", (String) card.get("serial"), "SUCCESS");
    }
    return new CardLoginOutcome(card, null);
  }

  private String[] readWithStoredPin(long cardId, String operation) {
    return core.tx.execute(
        t -> {
          Map<String, Object> card = core.one("SELECT * FROM cards WHERE id=? FOR UPDATE", cardId);
          Api.need("ACTIVE".equals(card.get("status")), "Chỉ đọc thẻ đang hoạt động.");
          String pendingPin = (String) card.get("pending_pin_cipher");
          if (pendingPin == null) {
            return cardCall(
                card, operation, core.vault.decrypt((String) card.get("pin_cipher")), "", "");
          }
          String[] result =
              cardCall(card, operation + "_PENDING", core.vault.decrypt(pendingPin), "", "");
          verifyProfile(card, result);
          saveConfirmedPin(card, pendingPin);
          core.log(0, null, null, "PIN_SYNC", (String) card.get("serial"), "SUCCESS");
          return result;
        });
  }

  private String[] cardCall(
      Map<String, Object> card, String operation, String pin, String extra, String photo) {
    requireCrypto(card);
    return core.gateway.call(
        operation,
        card.get("aid").toString(),
        pin,
        extra,
        photo,
        card.get("rsa_public_key").toString());
  }

  private void requireCrypto(Map<String, Object> card) {
    Api.need(
        Objects.equals(card.get("crypto_version"), REQUIRED_CRYPTO_VERSION)
            && card.get("rsa_public_key") != null,
        "Thẻ cũ chưa có AES/RSA. Thu hồi và cấp lại thẻ.");
  }

  private void saveConfirmedPin(Map<String, Object> card, String encryptedPin) {
    core.db.update(
        "UPDATE cards SET pin_cipher=?,pending_pin_cipher=NULL WHERE id=?",
        encryptedPin,
        card.get("id"));
    core.db.update(
        "UPDATE card_requests SET pin_cipher=? WHERE id=?", encryptedPin, card.get("request_id"));
  }

  private void verifyProfile(Map<String, Object> card, String[] result) {
    String profile = decodeAsciiHex(result[1]);
    Api.need(profile.equals(card.get("profile_ascii")), "Danh tính trên thẻ không khớp hồ sơ.");
  }

  private static String decodeAsciiHex(String hex) {
    return new String(HexFormat.of().parseHex(hex), StandardCharsets.US_ASCII);
  }

  private static String encodeJpegDataUrl(String hex) {
    return "data:image/jpeg;base64,"
        + Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hex));
  }
}
