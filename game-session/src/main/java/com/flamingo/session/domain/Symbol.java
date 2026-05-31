package com.flamingo.session.domain;

/**
 * Mirror of Engine's Symbol, defined here so Session has no compile-time dependency on Engine.
 * Coupling is via REST + DTOs, not shared types.
 */
public enum Symbol {
    X, O;

    public Symbol opposite() {
        return this == X ? O : X;
    }
}
