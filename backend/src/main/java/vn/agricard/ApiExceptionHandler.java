package vn.agricard;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps application faults and database constraint errors into uniform JSON error responses. */
@RestControllerAdvice
public class ApiExceptionHandler {

  @ExceptionHandler(Api.Fault.class)
  ResponseEntity<Map<String, String>> handleFault(Api.Fault fault) {
    return ResponseEntity.status(fault.status).body(Map.of("error", fault.getMessage()));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<Map<String, String>> handleConflict(DataIntegrityViolationException ex) {
    return ResponseEntity.status(409)
        .body(Map.of("error", "Dữ liệu đã tồn tại hoặc đang được sử dụng. Vui lòng kiểm tra lại."));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Map<String, String>> handleUnexpected(Exception ex) {
    System.err.println("API error: " + ex.getClass().getSimpleName());
    return ResponseEntity.status(500)
        .body(
            Map.of("error", "Không thể hoàn tất thao tác. Dữ liệu chưa được xác nhận thành công."));
  }
}
