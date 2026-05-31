package com.flamingo.session.infrastructure.sse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Fan-out of {@link GameEvent}s to all subscribers of a session.
 *
 * <p>Per-emitter cleanup is wired in {@link #subscribe} via {@code onCompletion / onTimeout /
 * onError}. Without that hook, dropped client connections would leak emitters forever.
 *
 * <p>Order of events matters: UI must subscribe BEFORE the simulation starts publishing — otherwise
 * early MOVE_MADE events are lost. That ordering is enforced by the controller contract:
 * {@code GET /events} returns immediately, {@code POST /simulate} only triggers the async loop.
 */
@Component
public class SseEventBus {

    private static final Logger log = LoggerFactory.getLogger(SseEventBus.class);
    private static final long DEFAULT_TIMEOUT_MS = 10 * 60 * 1000L;

    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID sessionId) {
        SseEmitter emitter = new SseEmitter(DEFAULT_TIMEOUT_MS);
        subscribers.computeIfAbsent(sessionId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable cleanup = () -> {
            CopyOnWriteArrayList<SseEmitter> list = subscribers.get(sessionId);
            if (list != null) list.remove(emitter);
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        try {
            emitter.send(SseEmitter.event().name("SUBSCRIBED").data("ok"));
        } catch (IOException e) {
            cleanup.run();
        }
        return emitter;
    }

    public void publish(UUID sessionId, GameEvent event) {
        List<SseEmitter> list = subscribers.get(sessionId);
        if (list == null || list.isEmpty()) return;
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(event.type()).data(event));
            } catch (Exception ex) {
                log.debug("Emitter delivery failed; completing", ex);
                try { emitter.completeWithError(ex); } catch (Exception ignored) {}
            }
        }
    }

    public void complete(UUID sessionId) {
        List<SseEmitter> list = subscribers.remove(sessionId);
        if (list == null) return;
        for (SseEmitter emitter : list) {
            try { emitter.complete(); } catch (Exception ignored) {}
        }
    }

    int subscriberCount(UUID sessionId) {
        List<SseEmitter> list = subscribers.get(sessionId);
        return list == null ? 0 : list.size();
    }
}
