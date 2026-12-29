package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Admin endpoints for card issuance requests, issued cards lifecycle, APDU read, and crypto verification. */
@RestController
@RequestMapping("/api/admin")
public class AdminCardController {

  private final Api core;
  private final CardService cardService;

  public AdminCardController(Api core, CardService cardService) {
    this.core = core;
    this.cardService = cardService;
  }

  @GetMapping("/requests")
  Object listRequests(HttpServletRequest request) {
    core.session(request, "ADMIN");
    return cardService.listRequests();
  }

  @PostMapping("/requests/{rid}/review")
  Object reviewRequest(
      HttpServletRequest request, @PathVariable long rid, @RequestBody Map<String, Object> body) {
    Api.Session admin = core.session(request, "ADMIN");
    cardService.reviewRequest(admin, rid, Api.s(body, "status"), Api.text(body, "note", 500));
    return Map.of("ok", true);
  }

  @PostMapping("/requests/{rid}/issue")
  Object issueCard(
      HttpServletRequest request, @PathVariable long rid, @RequestBody Map<String, Object> body) {
    Api.Session admin = core.session(request, "ADMIN");
    return cardService.issueCard(admin, rid, core.id(body, "groupId"));
  }

  @GetMapping("/cards")
  Object listCards(HttpServletRequest request) {
    core.session(request, "ADMIN");
    return cardService.listCards();
  }

  @PostMapping("/cards/{cid}/status")
  Object updateCardStatus(
      HttpServletRequest request, @PathVariable long cid, @RequestBody Map<String, Object> body) {
    Api.Session admin = core.session(request, "ADMIN");
    cardService.updateCardStatus(admin, cid, Api.s(body, "status"));
    return Map.of("ok", true);
  }

  @PostMapping("/cards/{cid}/read")
  Object readCard(HttpServletRequest request, @PathVariable long cid) {
    core.session(request, "ADMIN");
    return cardService.readCard(cid);
  }

  @PostMapping("/cards/{cid}/crypto")
  Object inspectCrypto(HttpServletRequest request, @PathVariable long cid) {
    Api.Session admin = core.session(request, "ADMIN");
    return cardService.inspectCrypto(admin, cid);
  }
}
