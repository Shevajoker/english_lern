package org.od.ing.game;

import org.od.ing.domain.Game;
import org.od.ing.repo.GamePlayerRepository;
import org.od.ing.repo.GameRepository;
import org.od.ing.repo.PlayerRepository;
import org.od.ing.repo.PlayerWordStatRepository;
import org.od.ing.repo.RoundAttemptRepository;
import org.od.ing.repo.RoundRepository;
import org.od.ing.repo.TranslationRepository;
import org.od.ing.repo.WordRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class GameRegistry {

    public record SessionBinding(GameRoom room, UUID playerId) {
    }

    private final Map<UUID, GameRoom> rooms = new ConcurrentHashMap<>();
    private final Map<String, SessionBinding> bindings = new ConcurrentHashMap<>();

    private final GameRepository gameRepository;
    private final GamePlayerRepository gamePlayerRepository;
    private final RoundRepository roundRepository;
    private final RoundAttemptRepository roundAttemptRepository;
    private final PlayerWordStatRepository playerWordStatRepository;
    private final WordRepository wordRepository;
    private final TranslationRepository translationRepository;
    private final PlayerRepository playerRepository;
    private final TransactionTemplate transactionTemplate;
    private final TargetGenerator targetGenerator;
    private final Clock clock;
    private final ThreadFactory threadFactory;

    public GameRegistry(GameRepository gameRepository,
                        GamePlayerRepository gamePlayerRepository,
                        RoundRepository roundRepository,
                        RoundAttemptRepository roundAttemptRepository,
                        PlayerWordStatRepository playerWordStatRepository,
                        WordRepository wordRepository,
                        TranslationRepository translationRepository,
                        PlayerRepository playerRepository,
                        TransactionTemplate transactionTemplate,
                        TargetGenerator targetGenerator,
                        Clock clock) {
        this.gameRepository = gameRepository;
        this.gamePlayerRepository = gamePlayerRepository;
        this.roundRepository = roundRepository;
        this.roundAttemptRepository = roundAttemptRepository;
        this.playerWordStatRepository = playerWordStatRepository;
        this.wordRepository = wordRepository;
        this.translationRepository = translationRepository;
        this.playerRepository = playerRepository;
        this.transactionTemplate = transactionTemplate;
        this.targetGenerator = targetGenerator;
        this.clock = clock;
        AtomicInteger counter = new AtomicInteger();
        this.threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "game-room-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    public GameRoom bind(Game game, List<UUID> memberIds, UUID hostId) {
        GameRoom room = rooms.computeIfAbsent(game.getId(), id ->
                createRoom(game, memberIds, hostId));
        return room;
    }

    public void bindSession(String sessionId, GameRoom room, UUID playerId) {
        bindings.put(sessionId, new SessionBinding(room, playerId));
    }

    public SessionBinding binding(String sessionId) {
        return bindings.get(sessionId);
    }

    public void unbind(String sessionId) {
        bindings.remove(sessionId);
    }

    private GameRoom createRoom(Game game, List<UUID> memberIds, UUID hostId) {
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(threadFactory);
        ScheduledGameScheduler scheduler = new ScheduledGameScheduler(executor, clock);
        Runnable onAbandoned = () -> {
            GameRoom removed = rooms.remove(game.getId());
            if (removed != null) {
                removed.close();
            }
        };
        return new GameRoom(game, memberIds, hostId, scheduler, executor, onAbandoned, clock,
                gameRepository, gamePlayerRepository, roundRepository, roundAttemptRepository,
                playerWordStatRepository, wordRepository, translationRepository, playerRepository,
                runnable -> transactionTemplate.executeWithoutResult(status -> runnable.run()),
                targetGenerator);
    }
}