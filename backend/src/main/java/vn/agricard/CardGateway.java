package vn.agricard;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** Invokes the isolated CardWorker JVM process over stdin/stdout and maps APDU status words to HTTP faults. */
@Component
public class CardGateway {

  private static final long WORKER_TIMEOUT_SECONDS = 45;
  private static final long OUTPUT_READ_TIMEOUT_SECONDS = 5;

  private final String appRoot = System.getenv("AGRI_HOME");
  private final String smartcardHome = System.getenv("SMARTCARD_HOME");

  public synchronized String[] call(
      String operation, String aid, String pin, String extra, String photo) {
    return call(operation, aid, pin, extra, photo, "");
  }

  public synchronized String[] call(
      String operation, String aid, String pin, String extra, String photo, String publicKey) {
    try {
      Process process = startWorkerProcess();
      writeStdinPayload(process, operation, aid, pin, extra, photo, publicKey);

      CompletableFuture<String> outputFuture = readStdoutAsync(process);
      if (!process.waitFor(WORKER_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        throw new Api.Fault(503, "Thẻ ảo phản hồi quá thời gian. Vui lòng thử lại.");
      }

      String[] responseFields = parseLastResultLine(outputFuture.get(OUTPUT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS));
      validateWorkerResponse(operation, responseFields);
      return responseFields;
    } catch (Api.Fault e) {
      throw e;
    } catch (Exception e) {
      throw new Api.Fault(503, "Không kết nối được thẻ ảo.");
    }
  }

  private Process startWorkerProcess() throws IOException {
    String simDir = smartcardHome + "/tools/oracle-javacard-26.0";
    String javaBinary =
        System.getenv("JAVA_HOME")
            + "/bin/"
            + (System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java");
    String modulePath =
        simDir + "/client/AMService" + File.pathSeparator + simDir + "/client/COMService";

    return new ProcessBuilder(
            javaBinary,
            "--module-path",
            modulePath,
            "--add-modules",
            "ALL-MODULE-PATH",
            "-cp",
            appRoot + "/bridge/build",
            "CardWorker",
            smartcardHome,
            appRoot)
        .redirectError(ProcessBuilder.Redirect.appendTo(Path.of(appRoot, "logs/bridge.err").toFile()))
        .start();
  }

  private static void writeStdinPayload(
      Process process,
      String operation,
      String aid,
      String pin,
      String extra,
      String photo,
      String publicKey)
      throws IOException {
    String pinHex = HexFormat.of().formatHex(pin.getBytes(StandardCharsets.US_ASCII));
    String line = operation + ";" + aid + ";" + pinHex + ";" + extra + ";" + photo + ";" + publicKey + "\n";
    process.getOutputStream().write(line.getBytes(StandardCharsets.UTF_8));
    process.getOutputStream().close();
  }

  private static CompletableFuture<String> readStdoutAsync(Process process) {
    return CompletableFuture.supplyAsync(
        () -> {
          try {
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
        });
  }

  private static String[] parseLastResultLine(String stdout) {
    String line =
        stdout
            .lines()
            .filter(x -> x.startsWith("OK") || x.startsWith("SW|") || x.startsWith("ERROR|"))
            .reduce((first, second) -> second)
            .orElse("ERROR");
    return line.split("\\|", -1);
  }

  private static void validateWorkerResponse(String operation, String[] fields) {
    String tag = fields[0];
    String detail = fields.length > 1 ? fields[1] : "";

    if (("ERROR".equals(tag) && "PinConfirmationRequired".equals(detail))
        || (operation.endsWith("_PENDING")
            && "SW".equals(tag)
            && "63c2".equalsIgnoreCase(detail))) {
      throw new Api.Fault(409, "Cần xác nhận PIN hiện tại bằng cách đăng nhập lại tại kiosk.");
    }

    if ("ERROR".equals(tag) && "GeneralSecurityException".equals(detail)) {
      throw new Api.Fault(
          401, "Không xác thực được RSA của thẻ. Kiểm tra khóa công khai đã đăng ký.");
    }

    if ("SW".equals(tag)) {
      int sw = Integer.parseInt(detail, 16);
      if (sw == 0x6983 || sw == 0x63C0) {
        throw new Api.Fault(423, "PIN đã khóa. Liên hệ admin để cấp lại thẻ.");
      }
      if ((sw & 0xFFF0) == 0x63C0) {
        throw new Api.Fault(401, "PIN không đúng. Còn " + (sw & 15) + " lần thử.");
      }
      throw new Api.Fault(409, "Thẻ từ chối thao tác (SW=" + detail.toUpperCase() + ").");
    }

    if (!"OK".equals(tag)) {
      throw new Api.Fault(
          503, "Không thể giao tiếp thẻ ảo. Kiểm tra Simulator và nhật ký cầu nối.");
    }
  }
}
