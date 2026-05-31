package com.flamingo.session.infrastructure.persistence;

import com.flamingo.session.application.SessionRepository;
import com.flamingo.session.domain.Session;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Repository
public class InMemorySessionRepository implements SessionRepository {

    private final ConcurrentMap<UUID, Session> store = new ConcurrentHashMap<>();

    @Override
    public Session save(Session session) {
        store.put(session.id(), session);
        return session;
    }

    @Override
    public Optional<Session> findById(UUID id) {
        return Optional.ofNullable(store.get(id));
    }
}
