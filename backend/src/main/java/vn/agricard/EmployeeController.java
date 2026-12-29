package vn.agricard;

import jakarta.servlet.http.HttpServletRequest;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.springframework.web.bind.annotation.*;

/** Employee portal endpoints: overview of cards/requests/areas and card issuance requests. */
@RestController
@RequestMapping("/api/employee")
public class EmployeeController {

  private static final int MAX_PHOTO_BYTES = 12_288;
  private static final int MIN_PHOTO_BYTES = 50;
  private static final int MAX_IMAGE_DIMENSION = 600;

  private final Api core;
  private final AreaService areaService;

  public EmployeeController(Api core, AreaService areaService) {
    this.core = core;
    this.areaService = areaService;
  }

  @GetMapping("/overview")
  Object overview(HttpServletRequest request) {
    Api.Session session = core.session(request, "NV");
    List<Map<String, Object>> requests =
        core.db.queryForList(
            "SELECT id,full_name,dob,cccd,photo,status,note,created_at FROM card_requests WHERE"
                + " user_id=? ORDER BY id DESC LIMIT 1",
            session.user);
    List<Map<String, Object>> cards =
        core.db.queryForList(
            "SELECT id,serial,status,photo,issued_at,profile_ascii FROM cards WHERE user_id=? AND"
                + " status<>'FAILED' ORDER BY id DESC",
            session.user);
    return Map.of("requests", requests, "cards", cards, "areas", areaService.listAreas(session));
  }

  @PostMapping("/requests")
  Object submitCardRequest(HttpServletRequest request, @RequestBody Map<String, Object> body) {
    Api.Session session = core.session(request, "NV");
    String fullName = Api.text(body, "fullName", 80);
    String cccd = Api.s(body, "cccd");
    String photo = Api.text(body, "photo", 30_000);
    String pin = Api.pin(body, "pin");

    Api.need(cccd.matches("[0-9]{12}"), "CCCD cần đúng 12 chữ số.");
    LocalDate dob = parseAndValidateDob(Api.s(body, "dob"));
    validatePortraitJpeg(photo);
    ensureEligibleForNewRequest(session.user, cccd);

    return core.tx.execute(
        t -> {
          core.db.update(
              "UPDATE card_requests SET status='SUPERSEDED' WHERE user_id=? AND status='REVISION'",
              session.user);
          long requestId =
              core.db.queryForObject(
                  "INSERT INTO card_requests(user_id,full_name,dob,cccd,photo,pin_cipher)"
                      + " VALUES(?,?,?,?,?,?) RETURNING id",
                  Long.class,
                  session.user,
                  fullName,
                  Date.valueOf(dob),
                  cccd,
                  photo,
                  core.vault.encrypt(pin));
          core.db.update("UPDATE app_users SET full_name=? WHERE id=?", fullName, session.user);
          return Map.of("id", requestId);
        });
  }

  private static LocalDate parseAndValidateDob(String rawDob) {
    LocalDate dob;
    try {
      dob = LocalDate.parse(rawDob);
    } catch (Exception e) {
      throw new Api.Fault(400, "Ngày sinh không hợp lệ.");
    }
    Api.need(
        dob.isBefore(LocalDate.now()) && dob.isAfter(LocalDate.of(1900, 1, 1)),
        "Ngày sinh không hợp lệ.");
    return dob;
  }

  private static void validatePortraitJpeg(String photoDataUrl) {
    Api.need(photoDataUrl.startsWith("data:image/jpeg;base64,"), "Ảnh phải là JPEG.");
    try {
      byte[] bytes =
          Base64.getDecoder().decode(photoDataUrl.substring(photoDataUrl.indexOf(',') + 1));
      Api.need(
          bytes.length > MIN_PHOTO_BYTES && bytes.length <= MAX_PHOTO_BYTES,
          "Ảnh nén phải nhỏ hơn 12 KB.");
      BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
      Api.need(
          image != null
              && image.getWidth() <= MAX_IMAGE_DIMENSION
              && image.getHeight() <= MAX_IMAGE_DIMENSION,
          "Ảnh cần tối đa 600 × 600 pixel.");
    } catch (Api.Fault e) {
      throw e;
    } catch (Exception e) {
      throw new Api.Fault(400, "Ảnh không hợp lệ.");
    }
  }

  private void ensureEligibleForNewRequest(long userId, String cccd) {
    long existingCards =
        core.db.queryForObject(
            "SELECT count(*) FROM cards WHERE user_id=? AND status IN"
                + " ('ACTIVE','LOCKED','PIN_BLOCKED')",
            Long.class,
            userId);
    Api.need(existingCards == 0, "Bạn đã có thẻ. Liên hệ admin để thu hồi/cấp lại.");

    long duplicateCccd =
        core.db.queryForObject(
            "SELECT count(*) FROM card_requests WHERE cccd=? AND user_id<>? AND status NOT IN"
                + " ('REJECTED','REVISION')",
            Long.class,
            cccd,
            userId);
    Api.need(duplicateCccd == 0, "CCCD đã được sử dụng.");
  }
}
