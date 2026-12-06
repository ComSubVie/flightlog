package com.flightlog.backend.config;

import java.util.List;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile("production")
public class ProductionDataSourceConfiguration {
    @Bean
    public static BeanFactoryPostProcessor requireProductionDataSourceVariables(Environment environment) {
        return beanFactory -> {
            for (String variable : List.of(
                    "SPRING_DATASOURCE_URL", "SPRING_DATASOURCE_USERNAME", "SPRING_DATASOURCE_PASSWORD")) {
                String value = environment.getProperty(variable);
                if (value == null || value.isBlank()) {
                    throw new IllegalStateException("Production requires environment variable " + variable);
                }
            }
        };
    }
}
