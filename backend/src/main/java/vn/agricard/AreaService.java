package vn.agricard;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Manages farm areas, attached devices/sensors, telemetry queries, and area activity logs. */
@Service
public class AreaService {

  private static final String[][] DEFAULT_SENSORS = {
    {"TEMP", "°C"},
    {"HUMIDITY", "%"},
    {"SOIL", "%"},
    {"LIGHT", "lux"}
  };

  private final Api core;

  public AreaService(Api core) {
    this.core = core;
  }

  public List<Map<String, Object>> listAreas(Api.Session session) {
    List<Map<String, Object>> list =
        session == null
            ? core.db.queryForList("SELECT * FROM areas WHERE active ORDER BY id")
            : core.db.queryForList(
                "SELECT DISTINCT a.* FROM areas a JOIN permission_entries p ON p.area_id=a.id JOIN"
                    + " app_users u ON u.group_id=p.group_id WHERE u.id=? AND a.active ORDER BY"
                    + " a.id",
                session.user);

    for (Map<String, Object> area : list) {
      long areaId = Api.num(area.get("id"));
      area.put(
          "devices", core.db.queryForList("SELECT * FROM devices WHERE area_id=? ORDER BY id", areaId));
      area.put(
          "readings",
          core.db.queryForList(
              "SELECT s.id,s.type,s.unit,x.value,x.measured_at FROM sensors s LEFT JOIN LATERAL"
                  + " (SELECT value,measured_at FROM sensor_readings WHERE sensor_id=s.id ORDER BY"
                  + " measured_at DESC LIMIT 1)x ON true WHERE s.area_id=? ORDER BY s.id",
              areaId));
      if (session != null) {
        area.put(
            "permissions",
            core.db.queryForList(
                "SELECT action FROM permission_entries WHERE group_id=(SELECT group_id FROM"
                    + " app_users WHERE id=?) AND area_id=?",
                session.user,
                areaId));
      }
    }
    return list;
  }

  public Map<String, Object> createArea(String name, String description) {
    return core.tx.execute(
        t -> {
          long areaId =
              core.db.queryForObject(
                  "INSERT INTO areas(name,description) VALUES(?,?) RETURNING id",
                  Long.class,
                  name,
                  description);
          setupDefaultResources(areaId);
          return Map.of("id", areaId);
        });
  }

  public void setupDefaultResources(long areaId) {
    core.db.update(
        "INSERT INTO devices(area_id,name,type) VALUES(?,?,'PUMP'),(?,?,'LIGHT')",
        areaId,
        "Bơm tưới",
        areaId,
        "Đèn trồng cây");
    for (String[] sensor : DEFAULT_SENSORS) {
      core.db.update(
          "INSERT INTO sensors(area_id,type,unit) VALUES(?,?,?)", areaId, sensor[0], sensor[1]);
    }
  }

  public List<Map<String, Object>> getRecentReadings(long areaId) {
    return core.db.queryForList(
        "SELECT s.type,s.unit,r.value,r.measured_at FROM sensor_readings r JOIN sensors s ON"
            + " s.id=r.sensor_id JOIN areas a ON a.id=s.area_id WHERE a.active AND s.area_id=? AND"
            + " r.measured_at>now()-interval '24 hours' ORDER BY r.measured_at DESC LIMIT 240",
        areaId);
  }

  public List<Map<String, Object>> listLogs(Long areaId) {
    return core.db.queryForList(
        "SELECT l.*,u.full_name,a.name area_name,d.name device_name FROM action_logs l LEFT JOIN"
            + " app_users u ON u.id=l.user_id LEFT JOIN areas a ON a.id=l.area_id LEFT JOIN devices"
            + " d ON d.id=l.device_id WHERE (?::bigint IS NULL OR l.area_id=?) ORDER BY l.id DESC"
            + " LIMIT 200",
        areaId,
        areaId);
  }

  public void setDeviceOnline(long deviceId, boolean online) {
    core.one("SELECT id FROM devices WHERE id=?", deviceId);
    core.db.update("UPDATE devices SET online=? WHERE id=?", online, deviceId);
  }

  public void recordManualSample(long sensorId, String rawValue) {
    Map<String, Object> sensor = core.one("SELECT type FROM sensors WHERE id=?", sensorId);
    double value;
    try {
      value = Double.parseDouble(rawValue);
    } catch (Exception e) {
      throw new Api.Fault(400, "Giá trị không hợp lệ.");
    }
    double maxAllowed = "LIGHT".equals(sensor.get("type")) ? 100_000 : 100;
    Api.need(Double.isFinite(value) && value >= 0 && value <= maxAllowed, "Giá trị ngoài phạm vi.");
    core.db.update("INSERT INTO sensor_readings(sensor_id,value) VALUES(?,?)", sensorId, value);
  }
}
