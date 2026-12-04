package org.od.ing;

import org.junit.jupiter.api.Test;
import org.od.ing.domain.GamePlayer;
import org.od.ing.domain.PlayerWordStat;
import org.od.ing.domain.Round;
import org.od.ing.repo.GamePlayerRepository;
import org.od.ing.repo.GameRepository;
import org.od.ing.repo.PlayerWordStatRepository;
import org.od.ing.repo.RoundAttemptRepository;
import org.od.ing.repo.RoundRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class WsDuelIntegrationTest extends PostgresBackedTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Value("${local.server.port}")
    int port;

    @Autowired
    RoundRepository roundRepository;
    @Autowired
    RoundAttemptRepository roundAttemptRepository;
    @Autowired
    GamePlayerRepository gamePlayerRepository;
    @Autowired
    PlayerWordStatRepository playerWordStatRepository;
    @Autowired
    GameRepository gameRepository;

    private final HttpClient http = HttpClient.newHttpClient();

    static class WsClient {
        final String name;
        final List<JsonNode> received = new ArrayList<>();
        volatile CloseStatus closeStatus;
        final CountDownLatch closed = new CountDownLatch(1);
        WebSocketSession session;

        WsClient(String name) {
            this.name = name;
        }

        void connect(String url) throws Exception {
            StandardWebSocketClient client = new StandardWebSocketClient();
            session = client.execute(new TextWebSocketHandler() {
                @Override
                protected void handleTextMessage(WebSocketSession s, TextMessage message) {
                    synchronized (received) {
                        received.add(JSON.readTree(message.getPayload()));
                    }
                }

                @Override
                public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
                    closeStatus = status;
                    closed.countDown();
                }
            }, null, URI.create(url)).get(15, TimeUnit.SECONDS);
        }

        JsonNode await(String type, long timeoutMs) {
            return await(type, -1, timeoutMs);
        }

        JsonNode awaitMatching(String type, java.util.function.Predicate<JsonNode> predicate,
                               long timeoutMs) {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                synchronized (received) {
                    Iterator<JsonNode> iterator = received.iterator();
                    while (iterator.hasNext()) {
                        JsonNode node = iterator.next();
                        if (type.equals(node.path("type").asText()) && predicate.test(node)) {
                            iterator.remove();
                            return node;
                        }
                    }
                }
                try {
                    Thread.sleep(25);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
            throw new AssertionError(name + ": timed out waiting for matching " + type
                    + ", still pending: " + describePending());
        }

        JsonNode await(String type, int round, long timeoutMs) {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                synchronized (received) {
                    Iterator<JsonNode> iterator = received.iterator();
                    while (iterator.hasNext()) {
                        JsonNode node = iterator.next();
                        if (type.equals(node.path("type").asText())
                                && (round < 0 || node.path("round").asInt(-1) == round)) {
                            iterator.remove();
                            return node;
                        }
                    }
                }
                try {
                    Thread.sleep(25);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
            throw new AssertionError(name + ": timed out waiting for " + type
                    + ", still pending: " + describePending());
        }

        List<JsonNode> snapshot() {
            synchronized (received) {
                return new ArrayList<>(received);
            }
        }

        private String describePending() {
            synchronized (received) {
                List<String> types = new ArrayList<>();
                for (JsonNode node : received) {
                    types.add(node.path("type").asText());
                }
                return types.toString();
            }
        }

        void send(Map<String, Object> message) throws Exception {
            session.sendMessage(new TextMessage(JSON.writeValueAsString(message)));
        }

        void close() throws Exception {
            session.close();
        }
    }

    private record Account(String token, UUID id) {
    }

    private Account register(String nickname) throws Exception {
        HttpResponse<String> response = post("/api/device", null,
                "{\"nickname\":\"" + nickname + "\"}");
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode node = JSON.readTree(response.body());
        return new Account(node.path("player").path("token").asText(),
                UUID.fromString(node.path("player").path("id").asText()));
    }

    private HttpResponse<String> post(String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private record Setup(String hostToken, String guestToken, UUID hostId, UUID guestId,
                         String code, Map<String, String> enToRu) {
    }

    private Setup setupGame() throws Exception {
        return setupGame(2, 2);
    }

    private Setup setupGame(int maxPlayers, int rounds) throws Exception {
        String bulkText = """
                alpha - альфа
                bravo - браво
                charlie - чарли
                delta - дельта
                """;
        Account hostAccount = register("Duel Host");
        Account guestAccount = register("Duel Guest");
        String hostToken = hostAccount.token();
        String guestToken = guestAccount.token();
        UUID hostId = hostAccount.id();
        UUID guestId = guestAccount.id();

        HttpResponse<String> listResp = post("/api/lists", hostToken, "{\"name\":\"duel words\"}");
        assertThat(listResp.statusCode()).isEqualTo(201);
        UUID listId = UUID.fromString(JSON.readTree(listResp.body()).path("id").asText());

        HttpResponse<String> bulk = post("/api/lists/" + listId + "/words/bulk", hostToken,
                JSON.writeValueAsString(Map.of("text", bulkText)));
        assertThat(bulk.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(bulk.body()).path("added").asInt()).isEqualTo(4);

        HttpResponse<String> create = post("/api/games", hostToken,
                "{\"listId\":\"" + listId + "\",\"rounds\":" + rounds
                        + ",\"targetCount\":3,\"penaltyEnabled\":true,\"maxPlayers\":" + maxPlayers + "}");
        assertThat(create.statusCode()).isEqualTo(201);
        String code = JSON.readTree(create.body()).path("code").asText();

        HttpResponse<String> join = post("/api/games/join", guestToken,
                "{\"code\":\"" + code + "\"}");
        assertThat(join.statusCode()).isEqualTo(200);

        Map<String, String> enToRu = new LinkedHashMap<>();
        enToRu.put("alpha", "альфа");
        enToRu.put("bravo", "браво");
        enToRu.put("charlie", "чарли");
        enToRu.put("delta", "дельта");
        return new Setup(hostToken, guestToken, hostId, guestId, code, enToRu);
    }

    private static long correctTarget(JsonNode prepare, String ru) {
        for (JsonNode target : prepare.path("targets")) {
            if (ru.equals(target.path("text").asText())) {
                return target.path("id").asLong();
            }
        }
        throw new AssertionError("correct target not found for " + ru);
    }

    private static long wrongTarget(JsonNode prepare, String ru) {
        for (JsonNode target : prepare.path("targets")) {
            if (!ru.equals(target.path("text").asText())) {
                return target.path("id").asLong();
            }
        }
        throw new AssertionError("wrong target not found");
    }

    @Test
    void twoPlayersPlayScriptedDuel() throws Exception {
        Setup setup = setupGame();

        WsClient host = new WsClient("host");
        WsClient guest = new WsClient("guest");
        String base = "ws://localhost:" + port + "/ws?token=";
        host.connect(base + setup.hostToken());
        guest.connect(base + setup.guestToken() + "&game=" + setup.code());

        JsonNode hostLobby = host.awaitMatching("lobby:joined",
                node -> node.path("players").size() == 2, 10_000);
        JsonNode guestLobby = guest.awaitMatching("lobby:joined",
                node -> node.path("players").size() == 2, 10_000);
        assertThat(hostLobby.path("players")).hasSize(2);
        assertThat(guestLobby.path("hostId").asText()).isEqualTo(setup.hostId().toString());

        JsonNode hostStart = host.await("game:start", 10_000);
        JsonNode guestStart = guest.await("game:start", 10_000);
        assertThat(hostStart.path("settings").path("rounds").asInt()).isEqualTo(2);
        assertThat(hostStart.path("settings").path("targetCount").asInt()).isEqualTo(3);
        assertThat(hostStart.path("settings").path("penaltyEnabled").asBoolean()).isTrue();
        assertThat(guestStart.path("roundsCount").asInt()).isEqualTo(2);

        JsonNode syncReply = syncRoundtrip(host);
        assertThat(syncReply.path("t1").asLong()).isEqualTo(424242L);
        assertThat(syncReply.path("t2").asLong()).isPositive();

        playRound(host, guest, setup, 1, true);
        playRound(host, guest, setup, 2, false);

        JsonNode hostOver = host.await("game:over", 15_000);
        JsonNode guestOver = guest.await("game:over", 15_000);
        UUID winner = UUID.fromString(hostOver.path("winnerId").asText());
        assertThat(winner).isIn(setup.hostId(), setup.guestId());
        assertThat(hostOver.path("stats").path("avgReactionMs").asLong()).isPositive();
        assertThat(hostOver.path("stats").path("misses")).isEmpty();
        assertThat(hostOver.path("reviewWords")).hasSize(2);
        assertThat(guestOver.path("winnerId").asText()).isEqualTo(winner.toString());

        JsonNode ping = host.await("net:ping", 10_000);
        assertThat(ping.path("t1").asLong()).isPositive();
        host.send(Map.of("type", "net:pong", "t1", ping.path("t1").asLong()));

        host.close();
        guest.close();

        List<Round> rounds = roundRepository.findByGameIdOrderByIndex(
                gameRepository.findByCode(setup.code()).orElseThrow().getId());
        assertThat(rounds).hasSize(2);
        assertThat(rounds.get(0).getTargetsSnapshot()).contains("text");
        assertThat(rounds.get(0).getWinnerPlayerId()).isNotNull();

        List<GamePlayer> players = gamePlayerRepository.findByGameId(
                gameRepository.findByCode(setup.code()).orElseThrow().getId());
        int totalScore = players.stream().mapToInt(GamePlayer::getScore).sum();
        assertThat(totalScore).isEqualTo(2);

        List<PlayerWordStat> stats = playerWordStatRepository.findByPlayerIdIn(
                List.of(setup.hostId(), setup.guestId()));
        assertThat(stats).hasSize(4);
        int errors = stats.stream().mapToInt(PlayerWordStat::getErrors).sum();
        assertThat(errors).isEqualTo(2);
        int seen = stats.stream().mapToInt(PlayerWordStat::getTimesSeen).sum();
        assertThat(seen).isEqualTo(4);
    }

    private JsonNode syncRoundtrip(WsClient client) throws Exception {
        client.send(Map.of("type", "sync", "t1", 424242L));
        return client.await("sync", 5_000);
    }

    private void playRound(WsClient host, WsClient guest, Setup setup, int round,
                           boolean hostWins) throws Exception {
        JsonNode prepare = host.await("round:prepare", round, 20_000);
        JsonNode guestPrepare = guest.await("round:prepare", round, 20_000);

        assertThat(prepare.path("revealIn").asLong()).isEqualTo(3000L);
        assertThat(prepare.path("total").asInt()).isEqualTo(2);
        assertThat(prepare.has("word")).isFalse();
        assertThat(prepare.path("targets")).hasSize(3);
        for (JsonNode target : prepare.path("targets")) {
            assertThat(target.has("word")).isFalse();
            assertThat(target.has("is_correct")).isFalse();
            assertThat(target.path("text").asText()).isNotBlank();
        }
        for (JsonNode target : guestPrepare.path("targets")) {
            assertThat(target.has("is_correct")).isFalse();
        }

        JsonNode reveal = host.await("round:reveal", round, 20_000);
        guest.await("round:reveal", round, 20_000);
        String word = reveal.path("word").asText();
        String ru = setup.enToRu().get(word);
        assertThat(ru).isNotNull();

        long correctId = correctTarget(prepare, ru);
        long wrongId = wrongTarget(prepare, ru);

        WsClient loser = hostWins ? guest : host;
        WsClient winner = hostWins ? host : guest;
        UUID loserId = hostWins ? setup.guestId() : setup.hostId();
        UUID winnerId = hostWins ? setup.hostId() : setup.guestId();

        loser.send(Map.of("type", "shoot", "round", round, "targetId", wrongId));
        JsonNode penalty = host.await("penalty", 5_000);
        assertThat(penalty.path("playerId").asText()).isEqualTo(loserId.toString());
        assertThat(penalty.path("until").asLong()).isPositive();
        guest.await("penalty", 5_000);

        winner.send(Map.of("type", "shoot", "round", round, "targetId", correctId));
        JsonNode result = host.await("round:result", round, 5_000);
        JsonNode guestResult = guest.await("round:result", round, 5_000);

        assertThat(result.path("correctTargetId").asLong()).isEqualTo(correctId);
        assertThat(result.path("winnerId").asText()).isEqualTo(winnerId.toString());
        assertThat(result.path("reactionMs").asLong()).isNotNegative();
        assertThat(result.path("attempts")).hasSize(2);
        assertThat(result.path("attempts").get(0).path("playerId").asText())
                .isEqualTo(loserId.toString());
        assertThat(result.path("attempts").get(0).path("correct").asBoolean()).isFalse();
        assertThat(result.path("attempts").get(1).path("correct").asBoolean()).isTrue();
        assertThat(result.path("score").path(winnerId.toString()).asInt()).isEqualTo(1);
        assertThat(guestResult.path("winnerId").asText()).isEqualTo(winnerId.toString());

        loser.send(Map.of("type", "shoot", "round", round, "targetId", correctId));
        assertThat(host.snapshot()).noneMatch(
                node -> "round:result".equals(node.path("type").asText())
                        && node.path("round").asInt() == round
                        && node.path("attempts").size() > 2);
    }

    private static boolean allConnected(JsonNode lobby) {
        for (JsonNode slot : lobby.path("players")) {
            if (!slot.path("connected").asBoolean()) {
                return false;
            }
        }
        return true;
    }

    private void playSingleRound(List<WsClient> clients, WsClient shooter, WsClient victim,
                                 Setup setup, int round) throws Exception {
        JsonNode prepare = clients.get(0).await("round:prepare", round, 20_000);
        for (int i = 1; i < clients.size(); i++) {
            clients.get(i).await("round:prepare", round, 20_000);
        }
        JsonNode reveal = clients.get(0).await("round:reveal", round, 20_000);
        for (int i = 1; i < clients.size(); i++) {
            clients.get(i).await("round:reveal", round, 20_000);
        }
        String ru = setup.enToRu().get(reveal.path("word").asText());
        assertThat(ru).isNotNull();
        long correctId = correctTarget(prepare, ru);
        long wrongId = wrongTarget(prepare, ru);

        victim.send(Map.of("type", "shoot", "round", round, "targetId", wrongId));
        clients.get(0).await("penalty", 5_000);

        shooter.send(Map.of("type", "shoot", "round", round, "targetId", correctId));
        for (WsClient client : clients) {
            JsonNode result = client.await("round:result", round, 5_000);
            assertThat(result.path("correctTargetId").asLong()).isEqualTo(correctId);
            assertThat(result.path("score").size()).isEqualTo(clients.size());
        }
    }

    @Test
    void threePlayersAutoStartAndFinish() throws Exception {
        Setup setup = setupGame(3, 1);
        Account third = register("Third Player");
        HttpResponse<String> joinThird = post("/api/games/join", third.token(),
                "{\"code\":\"" + setup.code() + "\"}");
        assertThat(joinThird.statusCode()).isEqualTo(200);

        WsClient host = new WsClient("host-mp");
        WsClient guest = new WsClient("guest-mp");
        WsClient thirdClient = new WsClient("third-mp");
        String base = "ws://localhost:" + port + "/ws?token=";
        host.connect(base + setup.hostToken());
        guest.connect(base + setup.guestToken());
        thirdClient.connect(base + third.token() + "&game=" + setup.code());

        JsonNode lobby = host.awaitMatching("lobby:joined",
                m -> m.path("players").size() == 3 && allConnected(m), 10_000);
        assertThat(lobby.path("maxPlayers").asInt()).isEqualTo(3);
        for (JsonNode slot : lobby.path("players")) {
            assertThat(slot.path("role").asText()).isIn("HOST", "GUEST");
        }

        host.await("game:start", 10_000);
        guest.await("game:start", 10_000);
        thirdClient.await("game:start", 10_000);

        playSingleRound(List.of(host, guest, thirdClient), guest, thirdClient, setup, 1);

        JsonNode over = host.await("game:over", 15_000);
        assertThat(over.path("standings")).hasSize(3);
        guest.await("game:over", 15_000);
        thirdClient.await("game:over", 15_000);

        host.close();
        guest.close();
        thirdClient.close();
    }

    @Test
    void hostCanStartEarlyWhenNotAllPlayersJoined() throws Exception {
        Setup setup = setupGame(3, 1);

        WsClient host = new WsClient("host-early");
        WsClient guest = new WsClient("guest-early");
        String base = "ws://localhost:" + port + "/ws?token=";
        host.connect(base + setup.hostToken());
        guest.connect(base + setup.guestToken());

        JsonNode lobby = host.awaitMatching("lobby:joined",
                m -> m.path("players").size() == 2, 10_000);
        assertThat(lobby.path("maxPlayers").asInt()).isEqualTo(3);

        guest.send(Map.of("type", "start"));
        JsonNode forbidden = guest.await("error", 3_000);
        assertThat(forbidden.path("code").asText()).isEqualTo("forbidden");
        assertThat(host.snapshot()).noneMatch(
                m -> "game:start".equals(m.path("type").asText()));

        host.send(Map.of("type", "start"));
        host.await("game:start", 5_000);
        guest.await("game:start", 5_000);

        playSingleRound(List.of(host, guest), guest, host, setup, 1);

        JsonNode over = host.await("game:over", 15_000);
        assertThat(over.path("standings")).hasSize(2);
        guest.await("game:over", 15_000);

        host.close();
        guest.close();
    }

    @Test
    void unauthorizedSocketIsClosedWith4401() throws Exception {
        WsClient anonymous = new WsClient("anonymous");
        anonymous.connect("ws://localhost:" + port + "/ws?token=definitely-not-a-token");
        boolean closed = anonymous.closed.await(10, TimeUnit.SECONDS);
        assertThat(closed).isTrue();
        assertThat(anonymous.closeStatus.getCode()).isEqualTo(4401);
        assertThat(anonymous.closeStatus.getReason()).isEqualTo("bad_token");
    }

    @Test
    void socketWithoutActiveGameIsClosedWith4402() throws Exception {
        String token = register("No Game Player").token();
        WsClient lonely = new WsClient("lonely");
        lonely.connect("ws://localhost:" + port + "/ws?token=" + token);
        boolean closed = lonely.closed.await(10, TimeUnit.SECONDS);
        assertThat(closed).isTrue();
        assertThat(lonely.closeStatus.getCode()).isEqualTo(4402);
    }
}