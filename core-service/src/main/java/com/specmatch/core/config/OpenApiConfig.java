package com.specmatch.core.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/** Swagger UI at /swagger-ui.html. Use "Authorize" with the accessToken returned by /api/v1/auth/login. */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "SpecMatch Core API",
        version = "v1",
        description = "Authentication, users and (from Day 2) the standards catalogue and spec analyses. Errors use RFC 7807 problem+json."))
@SecurityScheme(name = OpenApiConfig.BEARER_SCHEME, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";
}
