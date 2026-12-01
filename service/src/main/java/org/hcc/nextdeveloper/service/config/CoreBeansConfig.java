package org.hcc.nextdeveloper.service.config;

import java.time.Clock;
import org.hcc.nextdeveloper.core.engine.AuthorizationPolicy;
import org.hcc.nextdeveloper.core.engine.WorkflowEngine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CoreBeansConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public AuthorizationPolicy authorizationPolicy() {
        return new AuthorizationPolicy();
    }

    @Bean
    public WorkflowEngine workflowEngine(AuthorizationPolicy authorizationPolicy) {
        return new WorkflowEngine(authorizationPolicy);
    }
}
