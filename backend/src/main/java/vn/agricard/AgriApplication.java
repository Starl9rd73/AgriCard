package vn.agricard;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AgriApplication {
  public static void main(String[] args) {
    SpringApplication.run(AgriApplication.class, args);
  }
}
