package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Gate kiosk endpoints: card login, session keepalive, PIN change, authorized areas, and device commands. */
@RestController
@RequestMapping("/api/kiosk")
public class KioskController {

  private final Api core;
  private final AreaService areaService;
  private final CardService cardService;
  private final DeviceControlService deviceControlService;

  public KioskController(
      Api core,
      AreaService areaService,
      CardService cardService,
      DeviceControlService deviceControlService) {
    this.core = core;
    this.areaService = areaService;
    this.cardService = cardService;
    this.deviceControlService = deviceControlService;
  }

  @GetMapping("/cards")
  Object listActiveCards() {
    return cardService.listActiveKioskCards();
  }

  @PostMapping("/login")
  Object login(@RequestBody Map<String, Object> body) {
    return cardService.loginKiosk(core.id(body, "cardId"), Api.pin(body, "pin"));
  }

  @GetMapping("/areas")
  Object areas(HttpServletRequest request) {
    return areaService.listAreas(core.session(request, "KIOSK"));
  }

  @PostMapping("/touch")
  Object touch(HttpServletRequest request) {
    Api.Session session = core.session(request, "KIOSK");
    session.last = System.currentTimeMillis();
    return Map.of("expiresAt", session.last + Api.KIOSK_TIMEOUT_MS);
  }

  @PostMapping("/pin")
  Object changePin(HttpServletRequest request, @RequestBody Map<String, Object> body) {
    Api.Session session = core.session(request, "KIOSK");
    cardService.changeKioskPin(session, Api.pin(body, "oldPin"), Api.pin(body, "newPin"));
    return Map.of("ok", true);
  }

  @GetMapping("/readings/{area}")
  Object readings(HttpServletRequest request, @PathVariable long area) {
    Api.Session session = core.session(request, "KIOSK");
    core.access(session, area, "");
    return areaService.getRecentReadings(area);
  }

  @GetMapping("/logs/{area}")
  Object logs(HttpServletRequest request, @PathVariable long area) {
    Api.Session session = core.session(request, "KIOSK");
    core.access(session, area, "");
    return areaService.listLogs(area);
  }

  @PostMapping("/devices/{device}/command")
  Object command(
      HttpServletRequest request,
      @PathVariable long device,
      @RequestBody Map<String, Object> body) {
    Api.Session session = core.session(request, "KIOSK");
    return deviceControlService.dispatchCommand(session, device, body);
  }
}
