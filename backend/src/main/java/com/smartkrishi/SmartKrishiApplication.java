package com.smartkrishi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the Smart Krishi – Karnataka backend.
 * Run it with:  mvnw spring-boot:run   (Windows: .\mvnw.cmd spring-boot:run)
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SmartKrishiApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartKrishiApplication.class, args);
    }
}
