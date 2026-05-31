package com.flamingo.session.infrastructure.engine;

import org.springframework.http.HttpStatus;

/**
 * A transient, server-side Engine failure (HTTP 5xx). Kept distinct from {@link EngineClientException}
 * (4xx) precisely so the resilience layer can retry this and never retry a logical 4xx — the retry
 * exception allow-list in {@code application.yml} names this type, not {@code EngineClientException}.
 */
public class EngineUnavailableException extends RuntimeException {

    private final HttpStatus status;

    public EngineUnavailableException(HttpStatus status, String message) {
        super("Engine returned " + status.value() + ": " + message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
