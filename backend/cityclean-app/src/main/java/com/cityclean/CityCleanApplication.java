package com.cityclean;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.cityclean")
@MapperScan({"com.cityclean.**.mapper", "com.cityclean.infra.file", "com.cityclean.infra.audit", "com.cityclean.infra.notification"})
@EnableScheduling
public class CityCleanApplication {
    public static void main(String[] args) {
        SpringApplication.run(CityCleanApplication.class, args);
    }
}
