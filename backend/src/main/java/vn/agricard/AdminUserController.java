package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Admin employee account management (list, create, assign permission group, lock/unlock). */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

  private final Api core;

  public AdminUserController(Api core) {
    this.core = core;
  }

  @GetMapping
  Object listUsers(HttpServletRequest request) {
    core.session(request, "ADMIN");
    return core.db.queryForList(
        "SELECT u.id,u.username,u.full_name,u.role,u.active,u.group_id,u.created_at,g.name"
            + " group_name FROM app_users u LEFT JOIN permission_groups g ON g.id=u.group_id ORDER"
            + " BY u.id");
  }

  @PostMapping
  Object createUser(HttpServletRequest request, @RequestBody Map<String, Object> body) {
    core.session(request, "ADMIN");
    String fullName = Api.text(body, "fullName", 80);
    String username = Api.text(body, "username", 40);
    String password = Api.text(body, "password", 100);
    Api.need(username.matches("[a-zA-Z0-9_.-]{3,40}"), "Tên tài khoản cần 3–40 ký tự không dấu.");
    Api.need(password.length() >= 8, "Mật khẩu cần ít nhất 8 ký tự.");

    core.db.update(
        "INSERT INTO app_users(username,password_hash,full_name,role) VALUES(?,?,?,'NV')",
        username,
        core.passwords.encode(password),
        fullName);
    return Map.of("ok", true);
  }

  @PutMapping("/{uid}")
  Object updateUser(
      HttpServletRequest request, @PathVariable long uid, @RequestBody Map<String, Object> body) {
    Api.Session admin = core.session(request, "ADMIN");
    Map<String, Object> user = core.one("SELECT role FROM app_users WHERE id=?", uid);
    Api.need(!"ADMIN".equals(user.get("role")), "Không sửa quản trị viên tại đây.");

    Long groupId = body.get("groupId") == null ? null : core.id(body, "groupId");
    if (groupId != null) {
      core.one("SELECT id FROM permission_groups WHERE id=?", groupId);
    }
    boolean active = Boolean.TRUE.equals(body.get("active"));
    core.db.update("UPDATE app_users SET active=?,group_id=? WHERE id=?", active, groupId, uid);
    if (!active) {
      core.invalidateUserSessions(uid);
    }
    core.log(admin.user, null, null, "USER_UPDATE", "Tài khoản #" + uid, "SUCCESS");
    return Map.of("ok", true);
  }
}
