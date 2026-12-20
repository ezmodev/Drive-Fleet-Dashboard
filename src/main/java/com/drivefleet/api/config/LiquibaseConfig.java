package com.drivefleet.api.config;

import org.springframework.context.annotation.Configuration;

/** Liquibase must not send usage data out of our servers (it calls config.liquibase.com by default). */
@Configuration
public class LiquibaseConfig {

    static {
        if (System.getProperty("liquibase.analytics.enabled") == null) {
            System.setProperty("liquibase.analytics.enabled", "false");
        }
    }
}
