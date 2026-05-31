package com.flamingo.engine.application;

import com.flamingo.engine.domain.Symbol;
import com.flamingo.engine.domain.exception.CellOccupiedException;
import com.flamingo.engine.domain.exception.WrongTurnException;
import com.flamingo.engine.infrastructure.InMemoryGameRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class GameServiceConcurrencyTest {

    @Test
    void fiftyConcurrentMovesToSameCell_exactlyOneSucceeds() throws Exception {
        GameService service = new GameService(new InMemoryGameRepository(), java.time.Clock.systemUTC());
        UUID gameId = UUID.randomUUID();
        service.createGame(gameId);

        int threads = 50;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger cellOccupied = new AtomicInteger();
        AtomicInteger wrongTurn = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        service.makeMove(gameId, Symbol.X, 1, 1);
                        successes.incrementAndGet();
                    } catch (CellOccupiedException ignored) {
                        cellOccupied.incrementAndGet();
                    } catch (WrongTurnException ignored) {
                        wrongTurn.incrementAndGet();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        // Exactly one move must succeed; the other 49 must fail deterministically
        // (no race, no exception other than the two expected).
        assertThat(successes.get()).isEqualTo(1);
        assertThat(cellOccupied.get() + wrongTurn.get()).isEqualTo(threads - 1);
    }
}
