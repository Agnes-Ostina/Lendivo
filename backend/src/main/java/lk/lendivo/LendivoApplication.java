package lk.lendivo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LendivoApplication {
    public static void main(String[] args) {
        SpringApplication.run(LendivoApplication.class, args);
    }
}
