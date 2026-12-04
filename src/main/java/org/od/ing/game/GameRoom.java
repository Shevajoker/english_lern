package org.od.ing.game;

import org.od.ing.domain.Game;
import org.od.ing.domain.GamePlayer;
import org.od.ing.domain.Player;
import org.od.ing.domain.PlayerWordStat;
import org.od.ing.domain.Round;
import org.od.ing.domain.RoundAttempt;
import org.od.ing.domain.Translation;
import org.od.ing.domain.Word;
import org.od.ing.domain.WordList;
import org.od.ing.repo.GamePlayerRepository;
import org.od.ing.repo.GameRepository;
import org.od.ing.repo.PlayerRepository;
import org.od.ing.repo.PlayerWordStatRepository;
import org.od.ing.repo.RoundAttemptRepository;
import org.od.ing.repo.RoundRepository;
import org.od.ing.repo.TranslationRepository;
import org.od.ing.repo.WordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;

public class GameRoom implements RoundEngine.Listener {

    private static final Logger log = LoggerFactory.getLogger(GameRoom.class);

    private final Game game;
    private volatile List<UUID> memberIds;
    private volatile Map<UUID, String> memberRoles = Map.of();
    private final UUID hostId;
    private final GameScheduler scheduler;
    private final ScheduledExecutorService executor;
    private final Runnable onAbandoned;
    private final Clock clock;
    private final Random random = new Random();

    private final GameRepository gameRepository;
    private final GamePlayerRepository gamePlayerRepository;
    private final RoundRepository roundRepository;
    private final RoundAttemptRepository roundAttemptRepository;
    private final PlayerWordStatRepository playerWordStatRepository;
    private final WordRepository wordRepository;
    private final TranslationRepository translationRepository;
    private final PlayerRepository playerRepository;
    private final Consumer<Runnable> transactionRunner;
    private final TargetGenerator targetGenerator;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Map<UUID, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, UUID> sessionPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Long> rttMs = new ConcurrentHashMap<>();

    private volatile RoundEngine engine;
    private volatile boolean started;
    private volatile boolean finished;
    private volatile boolean reconnectPending;
    private volatile boolean heartbeatStarted;
    private volatile Prepared lastPrepared;
    private volatile String lastRevealWord;

    private record Prepared(int round, long serverTime, long revealIn,
                            List<TargetGenerator.Target> targets) {
    }

    public GameRoom(Game game, List<UUID> memberIds, UUID hostId, GameScheduler scheduler,
                    ScheduledExecutorService executor, Runnable onAbandoned, Clock clock,
                    GameRepository gameRepository, GamePlayerRepository gamePlayerRepository,
                    RoundRepository roundRepository, RoundAttemptRepository roundAttemptRepository,
                    PlayerWordStatRepository playerWordStatRepository, WordRepository wordRepository,
                    TranslationRepository translationRepository,
                    PlayerRepository playerRepository, Consumer<Runnable> transactionRunner,
                    TargetGenerator targetGenerator) {
        this.game = game;
        this.memberIds = List.copyOf(memberIds);
        this.hostId = hostId;
        this.scheduler = scheduler;
        this.executor = executor;
        this.onAbandoned = onAbandoned;
        this.clock = clock;
        this.gameRepository = gameRepository;
        this.gamePlayerRepository = gamePlayerRepository;
        this.roundRepository = roundRepository;
        this.roundAttemptRepository = roundAttemptRepository;
        this.playerWordStatRepository = playerWordStatRepository;
        this.wordRepository = wordRepository;
        this.translationRepository = translationRepository;
        this.playerRepository = playerRepository;
        this.transactionRunner = transactionRunner;
        this.targetGenerator = targetGenerator;
    }

    public boolean isMember(UUID playerId) {
        return memberIds.contains(playerId);
    }

    public boolean isStarted() {
        return started;
    }

    public boolean isFinished() {
        return finished;
    }

    public void attach(UUID playerId, WebSocketSession session) {
        executor.execute(() -> guarded("attach", () -> doAttach(playerId, session)));
    }

    public void detach(WebSocketSession session) {
        executor.execute(() -> guarded("detach", () -> doDetach(session)));
    }

    public void handleText(UUID playerId, String text) {
        executor.execute(() -> guarded("handleText", () -> doHandleText(playerId, text)));
    }

    private void guarded(String what, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            log.error("game room {} failed for game {}", what, game.getCode(), t);
        }
    }

    public void close() {
        executor.shutdownNow();
    }

    private void doAttach(UUID playerId, WebSocketSession session) {
        WebSocketSession previous = sessions.put(playerId, session);
        sessionPlayer.put(session.getId(), playerId);
        if (previous != null && previous.isOpen() && !previous.getId().equals(session.getId())) {
            try {
                previous.close();
            } catch (Exception ignored) {
            }
        }
        refreshMembers();
        startHeartbeat();
        broadcastLobby();
        if (finished) {
            return;
        }
        if (!started) {
            if (game.getExpiresAt().isBefore(clock.instant())) {
                sendToSession(session, error("game_expired", "game link expired"));
                closeSession(session);
                return;
            }
            if (memberIds.size() >= game.getMaxPlayers() && allAttached()
                    && game.getStatus() == Game.Status.WAITING) {
                startGame();
            }
            return;
        }
        replayState(session);
        if (reconnectPending && allAttached()) {
            reconnectPending = false;
            if (engine != null && engine.phase() == RoundEngine.Phase.RESOLVED) {
                engine.nextRound();
            }
        }
    }

    private void doDetach(WebSocketSession session) {
        UUID playerId = sessionPlayer.remove(session.getId());
        if (playerId != null) {
            sessions.remove(playerId, session);
        }
        if (!finished) {
            broadcastLobby();
        }
        if (sessions.isEmpty() && (!started || finished)) {
            onAbandoned.run();
        }
    }

    private void doHandleText(UUID playerId, String text) {
        tools.jackson.databind.JsonNode node;
        try {
            node = JSON.readTree(text);
        } catch (Exception e) {
            return;
        }
        String type = node.path("type").asText("");
        if ("start".equals(type)) {
            handleStartRequest(playerId);
            return;
        }
        if (finished || engine == null) {
            return;
        }
        switch (type) {
            case "sync" -> {
                long t1 = node.path("t1").asLong(0);
                Map<String, Object> reply = new LinkedHashMap<>();
                reply.put("type", "sync");
                reply.put("t1", t1);
                reply.put("t2", scheduler.now());
                sendTo(playerId, reply);
            }
            case "shoot" -> {
                int round = node.path("round").asInt(0);
                long targetId = node.path("targetId").asLong(-1);
                engine.shoot(playerId, round, targetId, scheduler.now(), rttMs.getOrDefault(playerId, 0L));
            }
            case "net:pong" -> {
                long t1 = node.path("t1").asLong(0);
                long now = scheduler.now();
                if (t1 > 0 && t1 <= now) {
                    long sample = now - t1;
                    long previous = rttMs.getOrDefault(playerId, sample);
                    rttMs.put(playerId, previous * 7 / 10 + sample * 3 / 10);
                }
            }
            default -> {
            }
        }
    }

    private void startGame() {
        started = true;
        game.setStatus(Game.Status.PLAYING);
        transactionRunner.accept(() -> gameRepository.save(game));
        broadcast(gameStartMessage());
        engine = new RoundEngine(scheduler, buildWordSource(), this, memberIds,
                game.getRounds(), game.isPenaltyEnabled());
        engine.start();
    }

    private RoundContentSource buildWordSource() {
        List<Word> words = wordRepository.findByListId(game.getListId());
        List<UUID> wordIds = words.stream().map(Word::getId).toList();
        Map<UUID, List<Translation>> translations = new HashMap<>();
        for (Translation t : translationRepository.findByWordIdIn(wordIds)) {
            translations.computeIfAbsent(t.getWordId(), k -> new ArrayList<>()).add(t);
        }
        Map<UUID, Integer> hotWeights = new HashMap<>();
        Map<UUID, Integer> errorWeights = new HashMap<>();
        for (Word word : words) {
            hotWeights.put(word.getId(), word.getHotWeight());
        }
        List<PlayerWordStat> stats = playerWordStatRepository.findByPlayerIdIn(memberIds);
        for (PlayerWordStat stat : stats) {
            errorWeights.merge(stat.getWordId(), stat.getErrors(), Integer::sum);
        }
        List<RoundContentSource.WordData> data = new ArrayList<>();
        for (Word word : words) {
            List<Translation> ru = translations.get(word.getId());
            if (ru == null || ru.isEmpty()) {
                continue;
            }
            data.add(new RoundContentSource.WordData(word.getId(), word.getEn(), ru.get(0).getRu()));
        }
        Map<UUID, Integer> weights = new HashMap<>();
        for (RoundContentSource.WordData word : data) {
            weights.put(word.wordId(),
                    errorWeights.getOrDefault(word.wordId(), 0) + hotWeights.getOrDefault(word.wordId(), 0));
        }
        return new SnapshotWordSource(data, game.getTargetCount(), targetGenerator, random,
                wordId -> weights.getOrDefault(wordId, 0));
    }

    private void replayState(WebSocketSession session) {
        sendToSession(session, gameStartMessage());
        Prepared prepared = lastPrepared;
        RoundEngine current = engine;
        if (prepared == null || current == null || finished) {
            return;
        }
        if (current.currentRound() != prepared.round()) {
            return;
        }
        sendToSession(session, prepareMessage(prepared, shuffle(prepared.targets())));
        if (current.phase() == RoundEngine.Phase.FIGHT && lastRevealWord != null) {
            Map<String, Object> reveal = new LinkedHashMap<>();
            reveal.put("type", "round:reveal");
            reveal.put("round", prepared.round());
            reveal.put("word", lastRevealWord);
            sendToSession(session, reveal);
        }
    }

    private void refreshMembers() {
        List<GamePlayer> rows = gamePlayerRepository.findByGameId(game.getId());
        if (!rows.isEmpty()) {
            Map<UUID, String> roles = new LinkedHashMap<>();
            for (GamePlayer row : rows) {
                roles.put(row.getPlayerId(), row.getRole());
            }
            memberRoles = roles;
            memberIds = List.copyOf(roles.keySet());
        }
    }

    private int connectedCount() {
        int count = 0;
        for (UUID member : memberIds) {
            if (sessions.containsKey(member)) {
                count++;
            }
        }
        return count;
    }

    private void handleStartRequest(UUID playerId) {
        if (finished || started || game.getStatus() != Game.Status.WAITING) {
            return;
        }
        if (!playerId.equals(hostId)) {
            sendTo(playerId, error("forbidden", "only the host can start the game"));
            return;
        }
        if (connectedCount() < 2) {
            sendTo(playerId, error("not_enough_players", "need at least 2 connected players"));
            return;
        }
        startGame();
    }

    private boolean allAttached() {
        for (UUID member : memberIds) {
            if (!sessions.containsKey(member)) {
                return false;
            }
        }
        return true;
    }

    private void startHeartbeat() {
        if (heartbeatStarted) {
            return;
        }
        heartbeatStarted = true;
        scheduleHeartbeat();
    }

    private void scheduleHeartbeat() {
        scheduler.schedule(() -> guarded("heartbeat", () -> {
            if (finished && sessions.isEmpty()) {
                return;
            }
            for (WebSocketSession session : sessions.values()) {
                Map<String, Object> ping = new LinkedHashMap<>();
                ping.put("type", "net:ping");
                ping.put("t1", scheduler.now());
                sendToSession(session, ping);
            }
            scheduleHeartbeat();
        }), GameTiming.HEARTBEAT_MS);
    }

    // --- engine listener (room thread) ---

    @Override
    public void onRoundPrepare(int round, long serverTime, long revealIn,
                               List<TargetGenerator.Target> targets) {
        Prepared prepared = new Prepared(round, serverTime, revealIn, targets);
        lastPrepared = prepared;
        lastRevealWord = null;
        for (Map.Entry<UUID, WebSocketSession> entry : sessions.entrySet()) {
            sendToSession(entry.getValue(), prepareMessage(prepared, shuffle(targets)));
        }
    }

    @Override
    public void onRoundReveal(int round, String word) {
        lastRevealWord = word;
        Map<String, Object> reveal = new LinkedHashMap<>();
        reveal.put("type", "round:reveal");
        reveal.put("round", round);
        reveal.put("word", word);
        broadcast(reveal);
    }

    @Override
    public void onPenalty(UUID playerId, long until) {
        Map<String, Object> penalty = new LinkedHashMap<>();
        penalty.put("type", "penalty");
        penalty.put("playerId", playerId);
        penalty.put("until", until);
        broadcast(penalty);
    }

    @Override
    public void onRoundResult(RoundEngine.RoundResult result) {
        scheduler.schedule(() -> guarded("roundTransition", this::roundTransition),
                GameTiming.RESOLVE_MS + GameTiming.TRANSITION_MS);
        guarded("persistRound", () -> persistRound(result));
        broadcast(resultMessage(result));
    }

    @Override
    public void onGameOver(RoundEngine.GameOverResult result) {
        finished = true;
        reconnectPending = false;
        guarded("persistGameOver", () -> persistGameOver(result));
        broadcast(gameOverMessage(result));
        if (sessions.isEmpty()) {
            onAbandoned.run();
        }
    }

    private void roundTransition() {
        if (finished || engine == null || engine.phase() == RoundEngine.Phase.GAME_OVER) {
            return;
        }
        if (!allAttached()) {
            startReconnectWait();
            return;
        }
        engine.nextRound();
    }

    private void startReconnectWait() {
        if (reconnectPending || finished) {
            return;
        }
        reconnectPending = true;
        scheduler.schedule(() -> guarded("reconnectWatch", () -> {
            if (!reconnectPending || finished) {
                return;
            }
            if (allAttached()) {
                reconnectPending = false;
                if (engine != null && engine.phase() == RoundEngine.Phase.RESOLVED) {
                    engine.nextRound();
                }
                return;
            }
            reconnectPending = false;
            if (connectedCount() >= 2) {
                if (engine != null && engine.phase() == RoundEngine.Phase.RESOLVED) {
                    engine.nextRound();
                }
                return;
            }
            UUID winner = connectedMemberOr(null);
            engine.forceGameOver(winner);
        }), GameTiming.RECONNECT_GRACE_MS);
    }

    private UUID connectedMemberOr(UUID fallback) {
        UUID connected = null;
        int count = 0;
        for (UUID member : memberIds) {
            if (sessions.containsKey(member)) {
                connected = member;
                count++;
            }
        }
        return count == 1 ? connected : fallback;
    }

    // --- persistence ---

    private void persistRound(RoundEngine.RoundResult result) {
        transactionRunner.accept(() -> {
            Round row = new Round();
            row.setId(UUID.randomUUID());
            row.setGameId(game.getId());
            row.setIndex(result.round());
            row.setWordId(result.wordId());
            row.setCorrectTargetId(result.correctTargetId());
            row.setTargetsSnapshot(writeTargets(result.targets()));
            Prepared prepared = lastPrepared;
            if (prepared != null && prepared.round() == result.round()) {
                row.setTReveal(Instant.ofEpochMilli(
                        prepared.serverTime() + GameTiming.ANNOUNCE_MS + prepared.revealIn()));
            }
            row.setResolvedAt(Instant.ofEpochMilli(scheduler.now()));
            row.setWinnerPlayerId(result.winnerId());
            row.setWinnerEffMs(result.reactionMs() == null ? null : Math.toIntExact(result.reactionMs()));
            roundRepository.save(row);
            for (RoundEngine.Attempt attempt : result.attempts()) {
                RoundAttempt attemptRow = new RoundAttempt();
                attemptRow.setRoundId(row.getId());
                attemptRow.setPlayerId(attempt.playerId());
                attemptRow.setTargetId(attempt.targetId());
                attemptRow.setServerReceiveAt(Instant.ofEpochMilli(attempt.serverReceiveAt()));
                attemptRow.setEffMs((int) attempt.effMs());
                attemptRow.setCorrect(attempt.correct());
                roundAttemptRepository.save(attemptRow);
            }
        });
    }

    private void persistGameOver(RoundEngine.GameOverResult result) {
        transactionRunner.accept(() -> {
            game.setStatus(Game.Status.FINISHED);
            gameRepository.save(game);
            for (UUID memberId : memberIds) {
                Optional<GamePlayer> slot = gamePlayerRepository.findByGameIdAndPlayerId(game.getId(), memberId);
                if (slot.isPresent()) {
                    GamePlayer gamePlayer = slot.get();
                    gamePlayer.setScore(result.finalScores().getOrDefault(memberId, 0));
                    gamePlayerRepository.save(gamePlayer);
                }
            }
            Instant now = Instant.ofEpochMilli(scheduler.now());
            Map<String, PlayerWordStat> stats = new HashMap<>();
            for (PlayerWordStat stat : playerWordStatRepository.findByPlayerIdIn(memberIds)) {
                stats.put(stat.getPlayerId() + "/" + stat.getWordId(), stat);
            }
            List<RoundEngine.PlayedRoundSnapshot> rounds = engine.playedRounds();
            for (RoundEngine.PlayedRoundSnapshot round : rounds) {
                for (UUID memberId : memberIds) {
                    String key = memberId + "/" + round.wordId();
                    PlayerWordStat stat = stats.computeIfAbsent(key, k -> {
                        PlayerWordStat created = new PlayerWordStat();
                        created.setPlayerId(memberId);
                        created.setWordId(round.wordId());
                        created.setErrors(0);
                        created.setTimesSeen(0);
                        return created;
                    });
                    stat.setTimesSeen(stat.getTimesSeen() + 1);
                    long wrong = round.attempts().stream()
                            .filter(a -> a.playerId().equals(memberId) && !a.correct())
                            .count();
                    int errors = (int) wrong;
                    if (round.winnerId() == null) {
                        errors += 1;
                    }
                    stat.setErrors(stat.getErrors() + errors);
                    stat.setLastSeen(now);
                }
                if (round.winnerId() == null) {
                    wordRepository.findById(round.wordId()).ifPresent(word -> {
                        word.setHotWeight(word.getHotWeight() + 1);
                        wordRepository.save(word);
                    });
                }
            }
            playerWordStatRepository.saveAll(stats.values());
        });
    }

    // --- message building ---

    private Map<String, Object> error(String code, String message) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "error");
        msg.put("code", code);
        msg.put("message", message);
        return msg;
    }

    private Map<String, Object> gameStartMessage() {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("rounds", game.getRounds());
        settings.put("targetCount", game.getTargetCount());
        settings.put("penaltyEnabled", game.isPenaltyEnabled());
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "game:start");
        msg.put("settings", settings);
        msg.put("roundsCount", game.getRounds());
        return msg;
    }

    private Map<String, Object> prepareMessage(Prepared prepared,
                                               List<TargetGenerator.Target> targets) {
        List<Map<String, Object>> view = new ArrayList<>();
        for (TargetGenerator.Target target : targets) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", target.id());
            item.put("text", target.text());
            view.add(item);
        }
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "round:prepare");
        msg.put("round", prepared.round());
        msg.put("total", game.getRounds());
        msg.put("serverTime", prepared.serverTime());
        msg.put("revealIn", prepared.revealIn());
        msg.put("targets", view);
        return msg;
    }

    private Map<String, Object> resultMessage(RoundEngine.RoundResult result) {
        List<Map<String, Object>> attempts = new ArrayList<>();
        for (RoundEngine.Attempt attempt : result.attempts()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("playerId", attempt.playerId());
            item.put("targetId", attempt.targetId());
            item.put("effMs", attempt.effMs());
            item.put("correct", attempt.correct());
            attempts.add(item);
        }
        Map<String, Object> score = new LinkedHashMap<>();
        result.score().forEach((id, value) -> score.put(id.toString(), value));
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "round:result");
        msg.put("round", result.round());
        msg.put("correctTargetId", result.correctTargetId());
        msg.put("winnerId", result.winnerId());
        msg.put("reactionMs", result.reactionMs());
        msg.put("attempts", attempts);
        msg.put("score", score);
        return msg;
    }

    private Map<String, Object> gameOverMessage(RoundEngine.GameOverResult result) {
        List<Map<String, Object>> misses = new ArrayList<>();
        for (RoundEngine.MissedRound miss : result.misses()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("round", miss.round());
            item.put("word", miss.en());
            misses.add(item);
        }
        List<Map<String, Object>> review = new ArrayList<>();
        for (RoundEngine.ReviewWord word : result.reviewWords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("en", word.en());
            item.put("ru", word.ru());
            review.add(item);
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("avgReactionMs", result.avgReactionMs());
        stats.put("misses", misses);
        Map<String, Object> msg = new LinkedHashMap<>();
        List<Map<String, Object>> standings = new ArrayList<>();
        Map<UUID, String> names = new HashMap<>();
        for (Player player : playerRepository.findAllById(memberIds)) {
            names.put(player.getId(), player.getNickname());
        }
        for (RoundEngine.Standing standing : result.standings()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("playerId", standing.playerId());
            item.put("nickname", names.getOrDefault(standing.playerId(), ""));
            item.put("score", standing.score());
            item.put("reactionMsSum", standing.reactionMsSum());
            standings.add(item);
        }
        msg.put("type", "game:over");
        msg.put("winnerId", result.winnerId());
        msg.put("stats", stats);
        msg.put("reviewWords", review);
        msg.put("standings", standings);
        return msg;
    }

    private void broadcastLobby() {
        Map<UUID, Player> byId = new HashMap<>();
        for (Player player : playerRepository.findAllById(memberIds)) {
            byId.put(player.getId(), player);
        }
        List<Map<String, Object>> view = new ArrayList<>();
        for (UUID memberId : memberIds) {
            Player player = byId.get(memberId);
            if (player == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", player.getId());
            item.put("nickname", player.getNickname());
            item.put("role", memberRoles.getOrDefault(memberId, GamePlayer.ROLE_GUEST));
            item.put("connected", sessions.containsKey(player.getId()));
            view.add(item);
        }
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "lobby:joined");
        msg.put("players", view);
        msg.put("hostId", hostId);
        msg.put("maxPlayers", game.getMaxPlayers());
        broadcast(msg);
    }

    private void broadcast(Map<String, Object> message) {
        String payload = write(message);
        for (WebSocketSession session : sessions.values()) {
            sendPayload(session, payload);
        }
    }

    private void sendTo(UUID playerId, Map<String, Object> message) {
        WebSocketSession session = sessions.get(playerId);
        if (session != null) {
            sendToSession(session, message);
        }
    }

    private void sendToSession(WebSocketSession session, Map<String, Object> message) {
        sendPayload(session, write(message));
    }

    private void sendPayload(WebSocketSession session, String payload) {
        try {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(payload));
            }
        } catch (Exception ignored) {
        }
    }

    private void closeSession(WebSocketSession session) {
        try {
            session.close();
        } catch (Exception ignored) {
        }
    }

    private String write(Map<String, Object> message) {
        try {
            return JSON.writeValueAsString(message);
        } catch (RuntimeException e) {
            return "{\"type\":\"error\",\"code\":\"internal_error\",\"message\":\"serialization failed\"}";
        }
    }

    private String writeTargets(List<TargetGenerator.Target> targets) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (TargetGenerator.Target target : targets) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", target.id());
            item.put("text", target.text());
            item.put("sourceWordId", target.sourceWordId());
            items.add(item);
        }
        try {
            return JSON.writeValueAsString(items);
        } catch (RuntimeException e) {
            return "[]";
        }
    }

    private List<TargetGenerator.Target> shuffle(List<TargetGenerator.Target> targets) {
        List<TargetGenerator.Target> copy = new ArrayList<>(targets);
        Collections.shuffle(copy, random);
        return copy;
    }
}