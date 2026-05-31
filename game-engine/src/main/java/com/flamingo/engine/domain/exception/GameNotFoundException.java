package com.flamingo.engine.domain.exception;

import java.util.UUID;

public class GameNotFoundException extends DomainException {
    public GameNotFoundException(UUID id) {
        super("Game not found: " + id);
    }
}
