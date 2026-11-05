package com.capsule;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CapsuleBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(CapsuleBackendApplication.class, args);
    }
}
