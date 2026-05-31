package com.flamingo.session.api;

import com.flamingo.session.api.dto.SessionResponse;
import com.flamingo.session.application.SessionService;
import com.flamingo.session.application.SimulationOrchestrator;
import com.flamingo.session.domain.Session;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.http.MediaType;

import com.flamingo.session.infrastructure.sse.SseEventBus;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

    private final SessionService sessions;
    private final SimulationOrchestrator orchestrator;
    private final SseEventBus eventBus;

    public SessionController(SessionService sessions, SimulationOrchestrator orchestrator, SseEventBus eventBus) {
        this.sessions = sessions;
        this.orchestrator = orchestrator;
        this.eventBus = eventBus;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> create() {
        Session s = sessions.create();
        return ResponseEntity.created(URI.create("/api/v1/sessions/" + s.id())).body(SessionResponse.from(s));
    }

    @GetMapping("/{id}")
    public SessionResponse get(@PathVariable UUID id) {
        return SessionResponse.from(sessions.get(id));
    }

    @PostMapping("/{id}/simulate")
    public ResponseEntity<Void> simulate(@PathVariable UUID id) {
        // Touch the session first so 404 is reported on the HTTP thread, not lost in the background.
        sessions.get(id);
        orchestrator.startAsync(id);
        return ResponseEntity.accepted().build();
    }

    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable UUID id) {
        sessions.get(id); // 404 fast if unknown
        return eventBus.subscribe(id);
    }
}
