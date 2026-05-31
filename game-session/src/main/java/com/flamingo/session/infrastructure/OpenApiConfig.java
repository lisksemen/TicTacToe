package com.flamingo.session.infrastructure;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI sessionOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Game Session API")
                .version("v1")
                .description("Session orchestration + automated simulation + SSE event stream."));
    }
}
