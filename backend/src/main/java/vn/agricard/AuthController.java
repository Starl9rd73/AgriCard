package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Authentication, current user profile/password, and system health endpoints. */
@RestController
@RequestMapping("/api")
public class AuthController {

  private final Api core;

  public AuthController(Api core) {
    this.core = core;
  }

  @PostMapping("/auth/login")
  Object login(@RequestBody Map<String, Object> body) {
    List<Map<String, Object>> rows =
        core.db.queryForList("SELECT * FROM app_users WHERE username=?", Api.s(body, "username"));
    if (rows.isEmpty()
        || !core.passwords.matches(
            Api.s(body, "password"), rows.getFirst().get("password_hash").toString())) {
      throw new Api.Fault(401, "Tài khoản hoặc mật khẩu không đúng.");
    }

    Map<String, Object> user = rows.getFirst();
    if (!Boolean.TRUE.equals(user.get("active"))) {
      throw new Api.Fault(403, "Tài khoản đã bị khóa.");
    }

    String role = user.get("role").toString();
    String token = core.token(new Api.Session(Api.num(user.get("id")), 0, role));
    return Map.of("token", token, "role", role, "name", user.get("full_name"));
  }

  @PostMapping("/auth/logout")
  Object logout(HttpServletRequest request) {
    Api.Session removed = core.removeSession(request);
    if (removed != null && removed.card > 0) {
      core.log(removed.user, null, null, "SESSION_END", "Kết thúc phiên kiosk", "SUCCESS");
    }
    return Map.of("ok", true);
  }

  @GetMapping("/me")
  Object currentUser(HttpServletRequest request) {
    Api.Session session = core.session(request, null);
    return core.one(
        "SELECT id,username,full_name,role,active,group_id FROM app_users WHERE id=?",
        session.user);
  }

  @PostMapping("/me/password")
  Object changePassword(HttpServletRequest request, @RequestBody Map<String, Object> body) {
    Api.Session session = core.session(request, null);
    Map<String, Object> user =
        core.one("SELECT password_hash FROM app_users WHERE id=?", session.user);
    Api.need(
        core.passwords.matches(Api.s(body, "oldPassword"), user.get("password_hash").toString()),
        "Mật khẩu hiện tại không đúng.");

    String newPassword = Api.text(body, "newPassword", 100);
    Api.need(newPassword.length() >= 8, "Mật khẩu mới cần ít nhất 8 ký tự.");
    core.db.update(
        "UPDATE app_users SET password_hash=? WHERE id=?",
        core.passwords.encode(newPassword),
        session.user);
    return Map.of("ok", true);
  }

  @GetMapping("/health")
  Object health() {
    boolean mqttConnected = core.hardware != null && core.hardware.isConnected();
    return Map.of(
        "status",
        "UP",
        "database",
        core.db.queryForObject("SELECT version()", String.class).split(" on ")[0],
        "mode",
        mqttConnected ? "MQTT" : "VIRTUAL",
        "mqttConnected",
        mqttConnected,
        "farm",
        "Trang trại An Nhiên");
  }
}
