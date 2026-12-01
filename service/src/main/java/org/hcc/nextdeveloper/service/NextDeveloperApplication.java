package org.hcc.nextdeveloper.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(exclude = OAuth2ResourceServerAutoConfiguration.class)
@ConfigurationPropertiesScan
public class NextDeveloperApplication {

    public static void main(String[] args) {
        SpringApplication.run(NextDeveloperApplication.class, args);
    }
}
