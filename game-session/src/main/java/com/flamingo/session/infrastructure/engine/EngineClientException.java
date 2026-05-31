package com.flamingo.session.infrastructure.engine;

import org.springframework.http.HttpStatus;

public class EngineClientException extends RuntimeException {

    private final HttpStatus status;
    private final EngineErrorCode code;

    public EngineClientException(HttpStatus status, EngineErrorCode code, String message) {
        super("Engine returned " + status.value() + " " + code + ": " + message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() { return status; }
    public EngineErrorCode code() { return code; }
}
