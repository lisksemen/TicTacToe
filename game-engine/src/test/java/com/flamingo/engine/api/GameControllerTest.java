package com.flamingo.engine.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flamingo.engine.api.dto.MoveRequest;
import com.flamingo.engine.application.GameService;
import com.flamingo.engine.domain.BoardSnapshot;
import com.flamingo.engine.domain.GameStatus;
import com.flamingo.engine.domain.MoveResult;
import com.flamingo.engine.domain.Symbol;
import com.flamingo.engine.domain.exception.CellOccupiedException;
import com.flamingo.engine.domain.exception.GameNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GameController.class)
class GameControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean GameService service;

    private MoveResult emptyResult() {
        return new MoveResult(GameStatus.IN_PROGRESS, Symbol.X, new BoardSnapshot(new Symbol[3][3]),
                Collections.emptyList(), 0L);
    }

    @Test
    void post_move_returns_200_and_status() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.makeMove(any(), any(), anyInt(), anyInt())).thenReturn(emptyResult());

        mvc.perform(post("/api/v1/games/{id}/moves", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new MoveRequest(Symbol.X, 1, 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void get_unknownGame_returns_404_problem() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getGame(id)).thenThrow(new GameNotFoundException(id));

        mvc.perform(get("/api/v1/games/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("game-not-found"));
    }

    @Test
    void post_occupied_returns_409_problem() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.makeMove(any(), any(), anyInt(), anyInt())).thenThrow(new CellOccupiedException(1, 1));

        mvc.perform(post("/api/v1/games/{id}/moves", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new MoveRequest(Symbol.X, 1, 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("cell-occupied"));
    }

    @Test
    void post_invalidPayload_returns_400_problem() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(post("/api/v1/games/{id}/moves", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new MoveRequest(Symbol.X, 7, 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-request"));
    }
}
