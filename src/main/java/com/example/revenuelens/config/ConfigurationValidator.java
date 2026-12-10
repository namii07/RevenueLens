package com.example.revenuelens.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ConfigurationValidator implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(ConfigurationValidator.class);

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    @Value("${JWT_SECRET:}")
    private String jwtSecret;

    @Value("${rag.service.token:}")
    private String ragServiceToken;

    @Override
    public void run(ApplicationArguments args) {
        List<String> missing = new ArrayList<>();
        if (dbPassword == null || dbPassword.isBlank()) {
            missing.add("DB_PASSWORD");
        }
        if (jwtSecret == null || jwtSecret.isBlank()) {
            missing.add("JWT_SECRET");
        }
        if (ragServiceToken == null || ragServiceToken.isBlank()) {
            missing.add("RAG_SERVICE_TOKEN");
        }
        if (!missing.isEmpty()) {
            logger.warn("Missing configuration environment keys: {}. Check root .env or environment variables.", String.join(", ", missing));
        } else {
            logger.info("RevenueLens core configuration validated (DB, JWT, and RAG token configured).");
        }
    }
}
