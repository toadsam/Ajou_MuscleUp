package com.ajou.muscleup;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.TimeZone;

// Flyway 를 누가 돌리는지는 설정이 정한다(#85 옮기는 중).
// - spring.flyway.enabled=true: Spring Boot 기본 Flyway 가 Hibernate 보다 먼저 표를 만든다(테스트 · 로컬 · 운영).
// - false(기본): config/DataMigrationRunner 가 Hibernate 다음에 돌린다(이제 쓰는 곳 없음 — #85 마지막에 지운다).
@SpringBootApplication(scanBasePackages = "com.ajou.muscleup")
public class BackendApplication {

    public static void main(String[] args) {
        // 서비스의 날짜·시각은 한국 시간 기준. 서버 기본 시간대(UTC 등)에 휘둘리지 않게 가장 먼저 고정한다.
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        SpringApplication.run(BackendApplication.class, args);
    }

    @Autowired
    private JavaMailSenderImpl mailSender;

    @Value("${mail.test-on-startup:false}")
    private boolean mailTestOnStartup;

    @EventListener(ApplicationReadyEvent.class)
    public void testMailConnection() {
        if (!mailTestOnStartup) {
            return;
        }

        try {
            mailSender.testConnection();
            System.out.println("SMTP connection success");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}