package com.flamingo.engine.infrastructure;

import com.flamingo.engine.application.GameRepository;
import com.flamingo.engine.domain.Game;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Repository
public class InMemoryGameRepository implements GameRepository {

    private final ConcurrentMap<UUID, Game> store = new ConcurrentHashMap<>();

    @Override
    public Game save(Game game) {
        store.put(game.id(), game);
        return game;
    }

    @Override
    public Optional<Game> findById(UUID id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public boolean exists(UUID id) {
        return store.containsKey(id);
    }
}
