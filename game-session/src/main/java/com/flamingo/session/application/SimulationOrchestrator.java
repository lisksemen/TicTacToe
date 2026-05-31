package com.flamingo.session.application;

import com.flamingo.session.domain.Session;
import com.flamingo.session.domain.SessionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs a match off the HTTP thread answering {@code POST /simulate}. This is purely the async shell:
 * it owns the executor and propagates the {@code requestId} into the worker thread; the match itself
 * lives in {@link MatchSimulator}.
 */
@Service
public class SimulationOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(SimulationOrchestrator.class);
    private static final String REQUEST_ID = "requestId";

    private final SessionRepository repository;
    private final MatchSimulator matchSimulator;

    private ExecutorService executor;

    public SimulationOrchestrator(SessionRepository repository, MatchSimulator matchSimulator) {
        this.repository = repository;
        this.matchSimulator = matchSimulator;
    }

    @PostConstruct
    void init() {
        this.executor = Executors.newCachedThreadPool(daemonThreadFactory());
    }

    @PreDestroy
    void shutdown() {
        if (executor != null) executor.shutdownNow();
    }

    public void startAsync(UUID sessionId) {
        Session session = repository.findById(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Session not found: " + sessionId));
        if (session.status() != SessionStatus.CREATED) {
            log.info("Simulation for {} already started or finished (status={})", sessionId, session.status());
            return;
        }
        String requestId = MDC.get(REQUEST_ID);
        executor.submit(() -> runWithMdc(requestId, () -> matchSimulator.play(session)));
    }

    private static ThreadFactory daemonThreadFactory() {
        AtomicInteger seq = new AtomicInteger(0);
        return r -> {
            Thread t = new Thread(r, "simulation-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }

    private static void runWithMdc(String requestId, Runnable body) {
        if (requestId != null) MDC.put(REQUEST_ID, requestId);
        try { body.run(); }
        finally { if (requestId != null) MDC.remove(REQUEST_ID); }
    }
}
