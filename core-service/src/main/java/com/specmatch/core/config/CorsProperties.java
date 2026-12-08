package com.specmatch.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Exact origins allowed to call the API from a browser. Never use "*" together with credentials. */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}
