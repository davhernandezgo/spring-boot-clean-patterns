package com.davhernandezgo.cleanpatterns.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("Hexagonal Architecture & Clean Patterns API")
                .version("1.0.0")
                .description("Production Reference Architecture: Ports & Adapters, Transactional Outbox, CQRS, and Domain-Driven Design on Spring Boot 3 & Java 21.")
                .contact(new Contact()
                    .name("David E. Hernandez G")
                    .url("https://github.com/davhernandezgo")
                    .email("davhernandezgo@gmail.com"))
                .license(new License().name("MIT").url("https://opensource.org/licenses/MIT")));
    }
}
