package com.flamingo.engine.api;

import com.flamingo.engine.api.dto.CreateGameRequest;
import com.flamingo.engine.api.dto.GameResponse;
import com.flamingo.engine.api.dto.MoveRequest;
import com.flamingo.engine.application.GameService;
import com.flamingo.engine.domain.MoveResult;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/games")
public class GameController {

    private final GameService service;

    public GameController(GameService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<GameResponse> create(@RequestBody(required = false) CreateGameRequest body) {
        UUID id = (body != null && body.gameId() != null) ? body.gameId() : UUID.randomUUID();
        MoveResult r = service.createGame(id);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(location).body(GameResponse.from(id, r));
    }

    @GetMapping("/{id}")
    public GameResponse get(@PathVariable UUID id) {
        return GameResponse.from(id, service.getGame(id));
    }

    @PostMapping("/{id}/moves")
    public GameResponse move(@PathVariable UUID id, @Valid @RequestBody MoveRequest req) {
        MoveResult r = service.makeMove(id, req.symbol(), req.row(), req.col());
        return GameResponse.from(id, r);
    }
}
