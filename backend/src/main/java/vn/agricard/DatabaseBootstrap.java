package vn.agricard;

import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Runs idempotent schema migrations, seeds default farm records on empty databases, and recovers
 * interrupted card/command states on backend startup.
 */
@Component
public class DatabaseBootstrap implements ApplicationRunner {

  private final Api core;
  private final JdbcTemplate db;
  private final AreaService areaService;
  private final DeviceControlService deviceControlService;

  public DatabaseBootstrap(
      Api core, AreaService areaService, DeviceControlService deviceControlService) {
    this.core = core;
    this.db = core.db;
    this.areaService = areaService;
    this.deviceControlService = deviceControlService;
  }

  @Override
  public void run(ApplicationArguments args) {
    applyMigrations();
    seedInitialDataIfEmpty();
    recoverInterruptedOperations();
  }

  private void applyMigrations() {
    db.execute(
        "CREATE TABLE IF NOT EXISTS schema_migrations(version INTEGER PRIMARY KEY,applied_at"
            + " TIMESTAMPTZ DEFAULT now())");

    if (db.queryForObject("SELECT count(*) FROM schema_migrations WHERE version=2", Long.class)
        == 0) {
      core.tx.executeWithoutResult(
          t -> {
            db.execute(
                "ALTER TABLE permission_entries DROP CONSTRAINT IF EXISTS"
                    + " permission_entries_action_check");
            db.execute(
                "ALTER TABLE permission_entries ADD CONSTRAINT permission_entries_action_check"
                    + " CHECK(action IN ('VIEW','PUMP','LIGHT','AUTO'))");
            db.execute("DROP INDEX IF EXISTS one_active_card");
            db.execute(
                "CREATE UNIQUE INDEX one_active_card ON cards(user_id) WHERE status IN"
                    + " ('ACTIVE','LOCKED','PIN_BLOCKED')");
            db.update("INSERT INTO schema_migrations(version) VALUES(2)");
          });
    }

    if (db.queryForObject(
            "SELECT count(*) FROM pg_constraint WHERE conname='user_group_fk'", Long.class)
        == 0) {
      db.execute(
          "ALTER TABLE app_users ADD CONSTRAINT user_group_fk FOREIGN KEY(group_id) REFERENCES"
              + " permission_groups(id)");
    }
  }

  private void seedInitialDataIfEmpty() {
    if (db.queryForObject("SELECT count(*) FROM app_users", Long.class) == 0) {
      db.update(
          "INSERT INTO app_users(username,password_hash,full_name,role) VALUES(?,?,?,'ADMIN')",
          "admin",
          core.passwords.encode(System.getenv("AGRI_ADMIN_PASSWORD")),
          "Quản trị viên");
      db.update(
          "INSERT INTO app_users(username,password_hash,full_name,role) VALUES(?,?,?,'NV')",
          "nv01",
          core.passwords.encode("NhanVien@2026"),
          "Nguyễn Minh An");
    }

    if (db.queryForObject("SELECT count(*) FROM areas", Long.class) == 0) {
      String[][] defaultAreas = {
        {"Nhà kính A", "Rau sạch • 1.200 m²"},
        {"Vườn rau B", "Canh tác ngoài trời • 2.000 m²"},
        {"Vườn cây C", "Cây ăn quả • 3.500 m²"}
      };
      for (String[] area : defaultAreas) {
        long areaId =
            db.queryForObject(
                "INSERT INTO areas(name,description) VALUES(?,?) RETURNING id",
                Long.class,
                area[0],
                area[1]);
        areaService.setupDefaultResources(areaId);
      }
    }

    if (db.queryForObject("SELECT count(*) FROM permission_groups", Long.class) == 0) {
      long groupId =
          db.queryForObject(
              "INSERT INTO permission_groups(name,description) VALUES('Chăm sóc nhà kính','Điều"
                  + " khiển nhà kính A, theo dõi vườn rau B') RETURNING id",
              Long.class);
      List<Map<String, Object>> areas = db.queryForList("SELECT id FROM areas ORDER BY id");
      long areaA = Api.num(areas.get(0).get("id"));
      long areaB = Api.num(areas.get(1).get("id"));
      for (String action : List.of("PUMP", "LIGHT", "AUTO")) {
        db.update("INSERT INTO permission_entries VALUES(?,?,?)", groupId, areaA, action);
      }
      db.update("INSERT INTO permission_entries VALUES(?,?,?)", groupId, areaB, "VIEW");
    }

    if (db.queryForObject("SELECT count(*) FROM sensor_readings", Long.class) == 0) {
      deviceControlService.sample();
    }
  }

  private void recoverInterruptedOperations() {
    db.update(
        "UPDATE card_requests SET status='FAILED',note='Quá trình cấp thẻ bị gián đoạn. Vui lòng"
            + " cấp lại.' WHERE status='PROVISIONING'");
    db.update("UPDATE cards SET status='FAILED' WHERE status='PROVISIONING'");
    db.update(
        "UPDATE action_logs SET status='FAILED',detail=detail||' • Server khởi động"
            + " lại',completed_at=now() WHERE status='SENT'");

    // Before deadlines were persisted, a successful IRRIGATE log no longer held its duration.
    // End such an interrupted cycle on upgrade; a manual ON has no deadline.
    db.update(
        """
        UPDATE devices d SET irrigation_ends_at = (
          SELECT CASE l.action
            WHEN 'IRRIGATE' THEN statement_timestamp()
            WHEN 'AUTO_START' THEN l.completed_at + d.duration * interval '1 second'
          END
          FROM action_logs l WHERE l.device_id=d.id AND l.status='SUCCESS'
            AND l.action IN ('ON','OFF','IRRIGATE','AUTO','IRRIGATION_END','AUTO_START','AUTO_END')
          ORDER BY l.completed_at DESC NULLS LAST, l.id DESC LIMIT 1
        ) WHERE d.type='PUMP' AND d.state AND d.irrigation_ends_at IS NULL
        """);

    deviceControlService.finishDueIrrigation();
  }
}
