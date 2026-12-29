package vn.agricard;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Handles kiosk device control commands (MQTT hardware + virtual confirmation), timed irrigation
 * completion, periodic virtual sensor sampling, and automated soil-moisture watering.
 */
@Service
public class DeviceControlService {

  private static final List<String> VALID_ACTIONS = List.of("ON", "OFF", "AUTO", "IRRIGATE");
  private static final long COMMAND_ACK_DELAY_MS = 1_200L;
  private static final int DEFAULT_AUTO_COOLDOWN_SECONDS = 3_600;

  private final Api core;
  private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(2);

  public DeviceControlService(Api core) {
    this.core = core;
  }

  public Map<String, Object> dispatchCommand(
      Api.Session session, long deviceId, Map<String, Object> body) {
    Map<String, Object> device = core.one("SELECT * FROM devices WHERE id=?", deviceId);
    long areaId = Api.num(device.get("area_id"));
    String deviceType = String.valueOf(device.get("type"));
    String action = Api.s(body, "action");

    validateCommandAndPermissions(session, areaId, deviceType, action);

    int durationSeconds = body.get("duration") == null ? 10 : (int) core.id(body, "duration");
    Api.need(
        durationSeconds >= 1 && durationSeconds <= 300, "Thời gian phải từ 1 đến 300 giây.");

    double threshold =
        body.get("threshold") == null ? 30 : Double.parseDouble(body.get("threshold").toString());
    Api.need(
        Double.isFinite(threshold) && threshold >= 0 && threshold <= 100,
        "Ngưỡng phải từ 0 đến 100.");

    boolean autoEnabled = Boolean.TRUE.equals(body.get("enabled"));
    session.last = System.currentTimeMillis();

    if (!Boolean.TRUE.equals(device.get("online"))) {
      core.log(session.user, areaId, deviceId, action, "Thiết bị mô phỏng đang mất kết nối", "FAILED");
      throw new Api.Fault(409, "Thiết bị đang offline. Lệnh chưa được thực hiện.");
    }

    long logId =
        core.db.queryForObject(
            "INSERT INTO action_logs(user_id,area_id,device_id,action,detail,status)"
                + " VALUES(?,?,?,?,?,'SENT') RETURNING id",
            Long.class,
            session.user,
            areaId,
            deviceId,
            action,
            "IRRIGATE".equals(action) ? durationSeconds + " giây" : "Yêu cầu từ kiosk");

    forwardToMqttIfBound(areaId, deviceType, action, durationSeconds, threshold, autoEnabled, logId);
    scheduleConfirmation(deviceId, logId, action, durationSeconds, threshold, autoEnabled);
    return Map.of("id", logId, "status", "SENT");
  }

  private void validateCommandAndPermissions(
      Api.Session session, long areaId, String deviceType, String action) {
    Api.need(VALID_ACTIONS.contains(action), "Lệnh không hợp lệ.");
    Api.need(
        !"AUTO".equals(action) || "PUMP".equals(deviceType),
        "Chế độ tự động này chỉ dành cho bơm.");
    String requiredPermission = "AUTO".equals(action) ? "AUTO" : deviceType;
    core.access(session, areaId, requiredPermission);
    Api.need(
        !"IRRIGATE".equals(action) || "PUMP".equals(deviceType),
        "Chỉ bơm hỗ trợ tưới theo thời gian.");
  }

  private void forwardToMqttIfBound(
      long areaId,
      String deviceType,
      String action,
      int durationSeconds,
      double threshold,
      boolean autoEnabled,
      long logId) {
    String hwId =
        core.hardware != null && core.hardware.isConnected()
            ? core.hardware.getDeviceIdForArea(areaId)
            : null;
    if (hwId == null) {
      return;
    }
    try {
      switch (action) {
        case "ON" -> {
          if ("PUMP".equals(deviceType)) core.hardware.sendPumpCommand(hwId, true);
          else core.hardware.sendLightCommand(hwId, true);
        }
        case "OFF" -> {
          if ("PUMP".equals(deviceType)) core.hardware.sendPumpCommand(hwId, false);
          else core.hardware.sendLightCommand(hwId, false);
        }
        case "IRRIGATE" -> core.hardware.sendIrrigateCommand(hwId, durationSeconds);
        case "AUTO" ->
            core.hardware.updateAutoModeConfig(
                hwId, autoEnabled, threshold, durationSeconds, DEFAULT_AUTO_COOLDOWN_SECONDS);
      }
    } catch (Exception e) {
      core.db.update(
          "UPDATE action_logs SET status='FAILED',detail=?,completed_at=now() WHERE id=?",
          "Lỗi gửi lệnh MQTT: " + e.getMessage(),
          logId);
      throw new Api.Fault(502, "Không gửi được lệnh tới phần cứng qua MQTT.");
    }
  }

  private void scheduleConfirmation(
      long deviceId,
      long logId,
      String action,
      int durationSeconds,
      double threshold,
      boolean autoEnabled) {
    executor.schedule(
        () -> {
          try {
            core.tx.executeWithoutResult(
                t ->
                    applyCommand(deviceId, logId, action, durationSeconds, threshold, autoEnabled));
          } catch (Exception e) {
            core.db.update(
                "UPDATE action_logs SET status='FAILED',completed_at=now() WHERE id=?", logId);
          }
        },
        COMMAND_ACK_DELAY_MS,
        TimeUnit.MILLISECONDS);
  }

  private void applyCommand(
      long deviceId,
      long logId,
      String action,
      int durationSeconds,
      double threshold,
      boolean autoEnabled) {
    if (!Boolean.TRUE.equals(
        core.db.queryForObject(
            "SELECT online FROM devices WHERE id=? FOR UPDATE", Boolean.class, deviceId))) {
      core.db.update(
          "UPDATE action_logs SET status='FAILED',detail='Mất kết nối trước khi thực thi',"
              + "completed_at=now() WHERE id=?",
          logId);
      return;
    }

    if (Boolean.TRUE.equals(
        core.db.queryForObject(
            """
            SELECT EXISTS(SELECT 1 FROM action_logs WHERE device_id=? AND id>?
              AND action IN ('ON','OFF','IRRIGATE','AUTO') AND status IN ('SENT','SUCCESS'))
            """,
            Boolean.class,
            deviceId,
            logId))) {
      core.db.update(
          "UPDATE action_logs SET status='SUPERSEDED',detail='Được thay thế bởi lệnh mới',"
              + "completed_at=now() WHERE id=?",
          logId);
      return;
    }

    switch (action) {
      case "AUTO" ->
          core.db.update(
              """
              UPDATE devices SET auto_enabled=?,threshold=?,duration=?,state=false,irrigation_ends_at=NULL
              WHERE id=?
              """,
              autoEnabled,
              threshold,
              durationSeconds,
              deviceId);
      case "IRRIGATE" ->
          core.db.update(
              """
              UPDATE devices SET state=true,auto_enabled=false,
                irrigation_ends_at=statement_timestamp() + ? * interval '1 second' WHERE id=?
              """,
              durationSeconds,
              deviceId);
      default ->
          core.db.update(
              "UPDATE devices SET state=?,auto_enabled=false,irrigation_ends_at=NULL WHERE id=?",
              "ON".equals(action),
              deviceId);
    }

    Long areaId =
        core.db.queryForObject("SELECT area_id FROM devices WHERE id=?", Long.class, deviceId);
    String ackDetail =
        areaId != null && core.hardware != null && core.hardware.isAreaBound(areaId)
            ? "Thiết bị phần cứng MQTT xác nhận"
            : "Thiết bị ảo xác nhận";
    core.db.update(
        "UPDATE action_logs SET status='SUCCESS',detail=?,completed_at=statement_timestamp()"
            + " WHERE id=?",
        ackDetail,
        logId);
  }

  // ---------------------------------------------------------------------------
  // Scheduled background loops (irrigation deadlines, telemetry, auto-watering)
  // ---------------------------------------------------------------------------

  @Scheduled(fixedDelay = 250)
  public void finishDueIrrigation() {
    core.db.update(
        """
        WITH finished AS (
          UPDATE devices SET state=false, irrigation_ends_at=NULL
          WHERE irrigation_ends_at <= statement_timestamp()
          RETURNING area_id, id, auto_enabled
        )
        INSERT INTO action_logs(area_id,device_id,action,detail,status,completed_at)
        SELECT area_id, id,
          CASE WHEN auto_enabled THEN 'AUTO_END' ELSE 'IRRIGATION_END' END,
          CASE WHEN auto_enabled THEN 'Kết thúc chu kỳ tưới tự động' ELSE 'Hết thời gian tưới' END,
          'SUCCESS', statement_timestamp() FROM finished
        """);
  }

  @Scheduled(fixedDelay = 10_000)
  public void sample() {
    for (Map<String, Object> sensor : core.db.queryForList("SELECT * FROM sensors")) {
      if (core.hardware != null && core.hardware.isAreaBound(Api.num(sensor.get("area_id")))) {
        continue;
      }
      String type = sensor.get("type").toString();
      double base =
          switch (type) {
            case "TEMP" -> 28;
            case "HUMIDITY" -> 71;
            case "SOIL" -> 43;
            default -> 680;
          };
      double amplitude = "LIGHT".equals(type) ? 90 : 4;
      double value =
          Math.round(
                  (base
                          + Math.sin(
                                  System.currentTimeMillis() / 45_000.0
                                      + Api.num(sensor.get("id")))
                              * amplitude)
                      * 10)
              / 10.0;
      core.db.update(
          "INSERT INTO sensor_readings(sensor_id,value) VALUES(?,?)", sensor.get("id"), value);
    }
    core.db.update("DELETE FROM sensor_readings WHERE measured_at<now()-interval '7 days'");
  }

  @Scheduled(fixedDelay = 15_000)
  public void autoWater() {
    core.db.update(
        """
        WITH started AS (
          UPDATE devices d SET state=true,
            irrigation_ends_at=statement_timestamp() + d.duration * interval '1 second'
          FROM sensors s
          WHERE s.area_id=d.area_id AND s.type='SOIL' AND d.type='PUMP'
            AND d.auto_enabled AND d.online AND NOT d.state
            AND (SELECT r.value FROM sensor_readings r WHERE r.sensor_id=s.id
                 ORDER BY r.measured_at DESC LIMIT 1) < d.threshold
          RETURNING d.area_id, d.id
        )
        INSERT INTO action_logs(area_id,device_id,action,detail,status,completed_at)
        SELECT area_id,id,'AUTO_START','Độ ẩm dưới ngưỡng','SUCCESS',statement_timestamp() FROM started
        """);
  }
}
