package com.flamingo.engine.infrastructure;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI engineOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Game Engine API")
                .version("v1")
                .description("Core Tic-Tac-Toe game logic. Pure domain, no session knowledge."));
    }
}
