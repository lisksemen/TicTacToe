package com.flamingo.session.api;

import com.flamingo.session.application.SessionService;
import com.flamingo.session.application.SimulationOrchestrator;
import com.flamingo.session.domain.Session;
import com.flamingo.session.infrastructure.sse.SseEventBus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer slice for the session API — mirrors the engine's GameControllerTest. Asserts the
 * contract the integration test doesn't: the 201 + Location header, the 404 problem+json mapping,
 * and crucially that {@code simulate} on an unknown id is rejected on the HTTP thread <em>before</em>
 * any async work is kicked off.
 */
@WebMvcTest(SessionController.class)
class SessionControllerTest {

    @Autowired MockMvc mvc;
    @MockBean SessionService sessions;
    @MockBean SimulationOrchestrator orchestrator;
    @MockBean SseEventBus eventBus;

    @Test
    void create_returns201_withLocationAndId() throws Exception {
        UUID id = UUID.randomUUID();
        when(sessions.create()).thenReturn(new Session(id, Instant.EPOCH));

        mvc.perform(post("/api/v1/sessions"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/sessions/" + id))
                .andExpect(jsonPath("$.sessionId").value(id.toString()))
                .andExpect(jsonPath("$.sessionStatus").value("CREATED"));
    }

    @Test
    void get_unknownSession_returns404Problem() throws Exception {
        UUID id = UUID.randomUUID();
        when(sessions.get(id)).thenThrow(new NoSuchElementException("Session not found: " + id));

        mvc.perform(get("/api/v1/sessions/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("session-not-found"));
    }

    @Test
    void simulate_knownSession_returns202_andStartsAsync() throws Exception {
        UUID id = UUID.randomUUID();
        when(sessions.get(id)).thenReturn(new Session(id, Instant.EPOCH));

        mvc.perform(post("/api/v1/sessions/{id}/simulate", id))
                .andExpect(status().isAccepted());

        verify(orchestrator).startAsync(id);
    }

    @Test
    void simulate_unknownSession_returns404_andNeverStartsAsync() throws Exception {
        UUID id = UUID.randomUUID();
        when(sessions.get(id)).thenThrow(new NoSuchElementException("Session not found: " + id));

        mvc.perform(post("/api/v1/sessions/{id}/simulate", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("session-not-found"));

        verify(orchestrator, never()).startAsync(any());
    }
}
