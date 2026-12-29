package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Admin RBAC permission group matrix management (area × action). */
@RestController
@RequestMapping("/api/admin/groups")
public class AdminGroupController {

  private static final List<String> VALID_ACTIONS = List.of("VIEW", "PUMP", "LIGHT", "AUTO");

  private final Api core;

  public AdminGroupController(Api core) {
    this.core = core;
  }

  @GetMapping
  Object listGroups(HttpServletRequest request) {
    core.session(request, "ADMIN");
    List<Map<String, Object>> groups =
        core.db.queryForList("SELECT * FROM permission_groups ORDER BY id");
    for (Map<String, Object> group : groups) {
      Object groupId = group.get("id");
      group.put(
          "entries",
          core.db.queryForList(
              "SELECT area_id,action FROM permission_entries WHERE group_id=?", groupId));
      group.put(
          "members",
          core.db.queryForObject(
              "SELECT count(*) FROM app_users WHERE group_id=?", Long.class, groupId));
    }
    return groups;
  }

  @SuppressWarnings("unchecked")
  @PostMapping
  Object saveGroup(HttpServletRequest request, @RequestBody Map<String, Object> body) {
    Api.Session admin = core.session(request, "ADMIN");
    String name = Api.text(body, "name", 80);
    String description = Api.s(body, "description");
    long existingId = body.get("id") == null ? 0 : core.id(body, "id");
    Api.need(body.get("entries") instanceof List, "Ma trận quyền chưa hợp lệ.");
    List<Map<String, Object>> entries = (List<Map<String, Object>>) body.get("entries");

    return core.tx.execute(
        t -> {
          long groupId = upsertGroupMetadata(existingId, name, description);
          replacePermissionEntries(groupId, entries);
          core.log(admin.user, null, null, "GROUP_UPDATE", name, "SUCCESS");
          return Map.of("id", groupId);
        });
  }

  private long upsertGroupMetadata(long existingId, String name, String description) {
    if (existingId == 0) {
      return core.db.queryForObject(
          "INSERT INTO permission_groups(name,description) VALUES(?,?) RETURNING id",
          Long.class,
          name,
          description);
    }
    core.one("SELECT id FROM permission_groups WHERE id=?", existingId);
    core.db.update(
        "UPDATE permission_groups SET name=?,description=? WHERE id=?",
        name,
        description,
        existingId);
    core.db.update("DELETE FROM permission_entries WHERE group_id=?", existingId);
    return existingId;
  }

  private void replacePermissionEntries(long groupId, List<Map<String, Object>> entries) {
    for (Map<String, Object> entry : entries) {
      long areaId = core.id(entry, "areaId");
      core.one("SELECT id FROM areas WHERE id=?", areaId);
      String action = Api.s(entry, "action");
      Api.need(VALID_ACTIONS.contains(action), "Thao tác không hợp lệ.");
      core.db.update(
          "INSERT INTO permission_entries VALUES(?,?,?) ON CONFLICT DO NOTHING",
          groupId,
          areaId,
          action);
    }
  }
}
