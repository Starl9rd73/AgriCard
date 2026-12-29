package vn.agricard;

import org.springframework.web.bind.annotation.*;

/** Unauthenticated read-only telemetry endpoints for the kiosk idle display. */
@RestController
@RequestMapping("/api/public")
public class PublicController {

  private final AreaService areaService;

  public PublicController(AreaService areaService) {
    this.areaService = areaService;
  }

  @GetMapping("/areas")
  Object publicAreas() {
    return areaService.listAreas(null);
  }

  @GetMapping("/readings/{area}")
  Object publicReadings(@PathVariable long area) {
    return areaService.getRecentReadings(area);
  }
}
