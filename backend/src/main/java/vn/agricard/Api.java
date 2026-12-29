package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Shared backend core: session store, request validation helpers, RBAC permission checks, and
 * audit logging. Feature endpoints live in dedicated controllers and services.
 */
@Component
public class Api {

  public static final long KIOSK_TIMEOUT_MS = 135_000L;
  public static final long USER_TIMEOUT_MS = 8L * 3_600_000L;

  final JdbcTemplate db;
  final Vault vault;
  final CardGateway gateway;
  final HardwareGateway hardware;
  final TransactionTemplate tx;
  final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(11);
  final Map<String, Session> sessions = new ConcurrentHashMap<>();

  public static class Session {
    public final long user;
    public final long card;
    public volatile long last;
    public final String role;

    public Session(long userId, long cardId, String role) {
      this.user = userId;
      this.card = cardId;
      this.role = role;
      this.last = System.currentTimeMillis();
    }
  }

  public static class Fault extends RuntimeException {
    public final int status;

    public Fault(int status, String message) {
      super(message);
      this.status = status;
    }
  }

  public Api(
      JdbcTemplate db,
      Vault vault,
      CardGateway gateway,
      HardwareGateway hardware,
      PlatformTransactionManager transactionManager) {
    this.db = db;
    this.vault = vault;
    this.gateway = gateway;
    this.hardware = hardware;
    this.tx = new TransactionTemplate(transactionManager);
  }

  // ---------------------------------------------------------------------------
  // Request parsing & validation helpers
  // ---------------------------------------------------------------------------

  public static String s(Map<String, Object> body, String key) {
    return Objects.toString(body.get(key), "").trim();
  }

  public static long num(Object value) {
    try {
      return Long.parseLong(value.toString());
    } catch (Exception e) {
      throw new Fault(400, "Mã dữ liệu không hợp lệ.");
    }
  }

  public static void need(boolean condition, String message) {
    if (!condition) {
      throw new Fault(400, message);
    }
  }

  public static String text(Map<String, Object> body, String key, int maxLength) {
    String value = s(body, key);
    need(!value.isBlank() && value.length() <= maxLength, "Vui lòng nhập " + key + " hợp lệ.");
    return value;
  }

  public static String pin(Map<String, Object> body, String key) {
    String value = s(body, key);
    need(value.matches("[0-9]{4,8}"), "PIN gồm 4 đến 8 chữ số.");
    return value;
  }

  public long id(Map<String, Object> body, String key) {
    return num(body.get(key));
  }

  // ---------------------------------------------------------------------------
  // Database query & audit helpers
  // ---------------------------------------------------------------------------

  Map<String, Object> one(String sql, Object... args) {
    List<Map<String, Object>> rows = db.queryForList(sql, args);
    if (rows.isEmpty()) {
      throw new Fault(404, "Không tìm thấy dữ liệu.");
    }
    return rows.getFirst();
  }

  public void log(
      long userId, Long areaId, Long deviceId, String action, String detail, String status) {
    db.update(
        "INSERT INTO action_logs(user_id,area_id,device_id,action,detail,status,completed_at)"
            + " VALUES(?,?,?,?,?,?,CASE WHEN ?='SENT' THEN NULL ELSE now() END)",
        userId == 0 ? null : userId,
        areaId,
        deviceId,
        action,
        detail,
        status,
        status);
  }

  // ---------------------------------------------------------------------------
  // Session management & RBAC checks
  // ---------------------------------------------------------------------------

  public String token(Session session) {
    String key = UUID.randomUUID().toString() + UUID.randomUUID().toString();
    sessions.put(key, session);
    return key;
  }

  public Session removeSession(HttpServletRequest request) {
    String key = extractBearerToken(request);
    return sessions.remove(key);
  }

  public void invalidateUserSessions(long userId) {
    sessions.entrySet().removeIf(entry -> entry.getValue().user == userId);
  }

  public void invalidateCardSessions(long cardId) {
    sessions.entrySet().removeIf(entry -> entry.getValue().card == cardId);
  }

  public Session session(HttpServletRequest request, String expectedRole) {
    String key = extractBearerToken(request);
    Session active = sessions.get(key);
    if (active == null) {
      throw new Fault(401, "Vui lòng đăng nhập.");
    }

    long timeout = "KIOSK".equals(active.role) ? KIOSK_TIMEOUT_MS : USER_TIMEOUT_MS;
    if (System.currentTimeMillis() - active.last > timeout) {
      sessions.remove(key);
      throw new Fault(401, "Phiên đã hết hạn. Vui lòng xác thực lại.");
    }

    Map<String, Object> user = one("SELECT active,role FROM app_users WHERE id=?", active.user);
    if (!Boolean.TRUE.equals(user.get("active"))) {
      throw new Fault(403, "Tài khoản đã bị khóa.");
    }
    if (active.card > 0
        && !"ACTIVE".equals(one("SELECT status FROM cards WHERE id=?", active.card).get("status"))) {
      throw new Fault(403, "Thẻ đã khóa hoặc thu hồi.");
    }
    if (expectedRole != null && !active.role.equals(expectedRole)) {
      throw new Fault(403, "Bạn không có quyền thực hiện thao tác này.");
    }
    return active;
  }

  public void access(Session session, long areaId, String action) {
    if (!allowed(session, areaId, action)) {
      log(session.user, areaId, null, "DENIED", action, "REJECTED");
      throw new Fault(403, "Bạn không có quyền tại area hoặc thao tác này.");
    }
  }

  public boolean allowed(Session session, long areaId, String action) {
    return Boolean.TRUE.equals(
        db.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM app_users u JOIN permission_entries p ON"
                + " p.group_id=u.group_id JOIN areas a ON a.id=p.area_id WHERE u.id=? AND a.id=?"
                + " AND a.active AND (?='' OR p.action=?))",
            Boolean.class,
            session.user,
            areaId,
            action,
            action));
  }

  private static String extractBearerToken(HttpServletRequest request) {
    return Objects.toString(request.getHeader("Authorization"), "").replaceFirst("^Bearer ", "");
  }
}
