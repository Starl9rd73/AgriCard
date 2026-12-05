package vn.agricard;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class Spa {
  @GetMapping({"/", "/admin", "/employee", "/kiosk"})
  public String app() {
    return "forward:/index.html";
  }
}
