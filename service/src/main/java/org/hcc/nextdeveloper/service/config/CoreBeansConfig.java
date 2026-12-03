package org.hcc.nextdeveloper.service.config;

import java.time.Clock;
import org.hcc.nextdeveloper.core.engine.AuthorizationPolicy;
import org.hcc.nextdeveloper.core.engine.WorkflowEngine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@org.springframework.scheduling.annotation.EnableScheduling
@Configuration
public class CoreBeansConfig {

    @Bean
    public org.springframework.transaction.support.TransactionTemplate transactionTemplate(org.springframework.transaction.PlatformTransactionManager manager) {
        return new org.springframework.transaction.support.TransactionTemplate(manager);
    }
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
