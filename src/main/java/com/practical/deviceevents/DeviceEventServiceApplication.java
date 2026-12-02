package com.practical.deviceevents;

import com.practical.deviceevents.config.SecurityProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(SecurityProperties.class)
public class DeviceEventServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeviceEventServiceApplication.class, args);
    }
}
