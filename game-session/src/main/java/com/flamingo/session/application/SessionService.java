package com.flamingo.session.application;

import com.flamingo.session.domain.Session;
import com.flamingo.session.infrastructure.engine.EngineClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    private final SessionRepository repository;
    private final EngineClient engineClient;
    private final Clock clock;

    public SessionService(SessionRepository repository, EngineClient engineClient, Clock clock) {
        this.repository = repository;
        this.engineClient = engineClient;
        this.clock = clock;
    }

    public Session create() {
        UUID id = UUID.randomUUID();
        // Initialize the game in Engine first; if Engine is down this throws before we persist, so we
        // never leave an orphaned session that can't be simulated. The advice maps the failure to 503.
        engineClient.createGame(id);
        Session session = new Session(id, Instant.now(clock));
        repository.save(session);
        log.info("Created session {}", id);
        return session;
    }

    public Session get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Session not found: " + id));
    }
}
