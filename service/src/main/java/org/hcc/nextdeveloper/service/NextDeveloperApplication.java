package org.hcc.nextdeveloper.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NextDeveloperApplication {

    public static void main(String[] args) {
        SpringApplication.run(NextDeveloperApplication.class, args);
    }
}
