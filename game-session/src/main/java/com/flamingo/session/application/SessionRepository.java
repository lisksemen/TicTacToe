package com.flamingo.session.application;

import com.flamingo.session.domain.Session;

import java.util.Optional;
import java.util.UUID;

public interface SessionRepository {
    Session save(Session session);
    Optional<Session> findById(UUID id);
}
