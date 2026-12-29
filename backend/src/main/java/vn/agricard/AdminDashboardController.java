package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Admin dashboard overview, farm area management, logs, and virtual hardware simulation. */
@RestController
@RequestMapping("/api/admin")
public class AdminDashboardController {

  private final Api core;
  private final AreaService areaService;

  public AdminDashboardController(Api core, AreaService areaService) {
    this.core = core;
    this.areaService = areaService;
  }

  @GetMapping("/overview")
  Object overview(HttpServletRequest request) {
    core.session(request, "ADMIN");
    return Map.of(
        "users",
        core.db.queryForObject("SELECT count(*) FROM app_users WHERE role='NV'", Long.class),
        "pending",
        core.db.queryForObject(
            "SELECT count(*) FROM card_requests WHERE status IN ('PENDING','FAILED')", Long.class),
        "cards",
        core.db.queryForObject("SELECT count(*) FROM cards WHERE status='ACTIVE'", Long.class),
        "online",
        core.db.queryForObject("SELECT count(*) FROM devices WHERE online", Long.class),
        "areas",
        core.db.queryForObject("SELECT count(*) FROM areas WHERE active", Long.class),
        "logs",
        core.db.queryForList(
            "SELECT l.*,u.full_name,a.name area_name FROM action_logs l LEFT JOIN app_users u ON"
                + " u.id=l.user_id LEFT JOIN areas a ON a.id=l.area_id ORDER BY l.id DESC LIMIT"
                + " 8"));
  }

  @GetMapping("/logs")
  Object logs(HttpServletRequest request, @RequestParam(required = false) Long area) {
    core.session(request, "ADMIN");
    return areaService.listLogs(area);
  }

  @GetMapping("/areas")
  Object areas(HttpServletRequest request) {
    core.session(request, "ADMIN");
    return areaService.listAreas(null);
  }

  @PostMapping("/areas")
  Object addArea(HttpServletRequest request, @RequestBody Map<String, Object> body) {
    core.session(request, "ADMIN");
    String name = Api.text(body, "name", 80);
    return areaService.createArea(name, Api.s(body, "description"));
  }

  @PostMapping("/devices/{device}/simulation")
  Object updateDeviceSimulation(
      HttpServletRequest request,
      @PathVariable long device,
      @RequestBody Map<String, Object> body) {
    core.session(request, "ADMIN");
    areaService.setDeviceOnline(device, Boolean.TRUE.equals(body.get("online")));
    return Map.of("ok", true);
  }

  @PostMapping("/sensors/{sensor}/sample")
  Object recordManualSample(
      HttpServletRequest request,
      @PathVariable long sensor,
      @RequestBody Map<String, Object> body) {
    core.session(request, "ADMIN");
    areaService.recordManualSample(sensor, Api.s(body, "value"));
    return Map.of("ok", true);
  }
}
