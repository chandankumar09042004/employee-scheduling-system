package com.shiftflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ShiftFlowApplication {
    public static void main(String[] args) {
        SpringApplication.run(ShiftFlowApplication.class, args);
    }
}
