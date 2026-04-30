package com.algotrading.selector.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "monolith")
public class MonolithProperties {

    /** Base URL of the algo-trading-monolith service. */
    private String baseUrl = "http://localhost:8080";

    /** Whether to auto-push the shortlist to the monolith after each scan. */
    private boolean pushEnabled = false;

    /** Source tag sent in the monolith replace request. */
    private String pushSource = "selector-service";

    /** Connect timeout in milliseconds for HTTP calls to monolith. */
    private int connectTimeoutMs = 3000;

    /** Read timeout in milliseconds for HTTP calls to monolith. */
    private int readTimeoutMs = 5000;
}
