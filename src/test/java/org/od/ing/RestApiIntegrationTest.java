package org.od.ing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RestApiIntegrationTest extends PostgresBackedTest {

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    record PlayerView(UUID id, String nickname, String token) {
    }

    record DeviceResponse(UUID deviceId, PlayerView player) {
    }

    record ListSummary(UUID id, String name, int wordCount) {
    }

    record ListDetail(UUID id, String name, List<WordView> words) {
    }

    record WordView(UUID id, String en, String ru) {
    }

    record BulkResponse(int added, int total, List<Skipped> skipped) {
    }

    record Skipped(int line, String text, String reason) {
    }

    record GameCreateResponse(String code, String joinUrl, int maxPlayers) {
    }

    record GameView(String code, String status, int rounds, int targetCount,
                    boolean penaltyEnabled, int maxPlayers, List<PlayerSlot> players) {
    }

    record PlayerSlot(UUID id, String nickname, String role) {
    }

    record ApiError(String code, String message) {
    }

    private record Resp(int status, String body) {
    }

    @Test
    void deviceRegistrationCreatesAndReusesPlayer() {
        Resp first = post("/api/device", null, "{\"nickname\":\"Cowboy One\"}");
        assertThat(first.status()).isEqualTo(200);
        DeviceResponse created = read(first.body(), DeviceResponse.class);
        assertThat(created.deviceId()).isNotNull();
        assertThat(created.player().token()).isNotBlank();

        Resp second = post("/api/device", null,
                "{\"deviceId\":\"" + created.deviceId() + "\",\"nickname\":\"Renamed\"}");
        assertThat(second.status()).isEqualTo(200);
        DeviceResponse existing = read(second.body(), DeviceResponse.class);
        assertThat(existing.player().id()).isEqualTo(created.player().id());
        assertThat(existing.player().token()).isEqualTo(created.player().token());
        assertThat(existing.player().nickname()).isEqualTo("Cowboy One");
    }

    @Test
    void listsRequireToken() {
        Resp anonymous = get("/api/lists", null);
        assertThat(anonymous.status()).isEqualTo(401);
        assertThat(read(anonymous.body(), ApiError.class).code()).isEqualTo("bad_token");

        Resp badToken = get("/api/lists", "not-a-real-token");
        assertThat(badToken.status()).isEqualTo(401);
    }

    @Test
    void listCrudAndBulkImport() {
        String token = register("List Owner");

        Resp create = post("/api/lists", token, "{\"name\":\"My words\"}");
        assertThat(create.status()).isEqualTo(201);
        ListSummary list = read(create.body(), ListSummary.class);

        Resp empty = get("/api/lists/" + list.id(), token);
        assertThat(empty.status()).isEqualTo(200);
        assertThat(read(empty.body(), ListDetail.class).words()).isEmpty();

        String bulkText = """
                solemn — торжественный
                well-known - хорошо известный
                cat - кот
                CAT - киса
                no separator here
                """;
        Resp bulk = post("/api/lists/" + list.id() + "/words/bulk", token,
                json.writeValueAsString(new BulkRequestBody(bulkText)));
        assertThat(bulk.status()).isEqualTo(200);
        BulkResponse result = read(bulk.body(), BulkResponse.class);
        assertThat(result.added()).isEqualTo(3);
        assertThat(result.total()).isEqualTo(3);
        assertThat(result.skipped()).hasSize(2);
        assertThat(result.skipped()).extracting(Skipped::reason)
                .containsExactlyInAnyOrder("duplicate", "no_separator");

        Resp detail = get("/api/lists/" + list.id(), token);
        ListDetail words = read(detail.body(), ListDetail.class);
        assertThat(words.words()).extracting(WordView::en)
                .containsExactlyInAnyOrder("solemn", "well-known", "cat");

        Resp renamed = put("/api/lists/" + list.id(), token, "{\"name\":\"Renamed list\"}");
        assertThat(renamed.status()).isEqualTo(200);
        assertThat(read(renamed.body(), ListSummary.class).name()).isEqualTo("Renamed list");

        Resp otherToken = get("/api/lists/" + list.id(), register("Stranger"));
        assertThat(otherToken.status()).isEqualTo(404);

        Resp delete = delete("/api/lists/" + list.id(), token);
        assertThat(delete.status()).isEqualTo(204);
    }

    @Test
    void gameCreationValidationAndJoinFlow() {
        String host = register("Host Player");
        String guest = register("Guest Player");
        String stranger = register("Third Wheel");

        UUID shortListId = createList(host, "Small");
        bulkAdd(host, shortListId, """
                cat - кот
                dog - собака
                mouse - мышь
                fox - лиса
                """);

        Resp tooShort = post("/api/games", host,
                "{\"listId\":\"" + shortListId + "\",\"rounds\":10,\"targetCount\":5,\"penaltyEnabled\":true}");
        assertThat(tooShort.status()).isEqualTo(400);
        assertThat(read(tooShort.body(), ApiError.class).code()).isEqualTo("list_too_short");

        Resp valid = post("/api/games", host,
                "{\"listId\":\"" + shortListId + "\",\"rounds\":10,\"targetCount\":4,\"penaltyEnabled\":true}");
        assertThat(valid.status()).isEqualTo(201);
        GameCreateResponse created = read(valid.body(), GameCreateResponse.class);
        assertThat(created.code()).hasSize(6);
        assertThat(created.joinUrl()).contains(created.code());

        Resp unknownCode = post("/api/games/join", guest, "{\"code\":\"ZZZZZZ\"}");
        assertThat(unknownCode.status()).isEqualTo(404);
        assertThat(read(unknownCode.body(), ApiError.class).code()).isEqualTo("game_not_found");

        Resp join = post("/api/games/join", guest, "{\"code\":\"" + created.code() + "\"}");
        assertThat(join.status()).isEqualTo(200);
        GameView joined = read(join.body(), GameView.class);
        assertThat(joined.players()).hasSize(2);
        assertThat(joined.players()).extracting(PlayerSlot::role)
                .containsExactlyInAnyOrder("HOST", "GUEST");

        Resp alreadyMember = post("/api/games/join", host, "{\"code\":\"" + created.code() + "\"}");
        assertThat(alreadyMember.status()).isEqualTo(200);
        assertThat(read(alreadyMember.body(), GameView.class).players()).hasSize(2);

        Resp full = post("/api/games/join", stranger, "{\"code\":\"" + created.code() + "\"}");
        assertThat(full.status()).isEqualTo(409);
        assertThat(read(full.body(), ApiError.class).code()).isEqualTo("game_full");

        Resp createOnForeignList = post("/api/games", stranger,
                "{\"listId\":\"" + shortListId + "\",\"rounds\":5,\"targetCount\":4,\"penaltyEnabled\":false}");
        assertThat(createOnForeignList.status()).isEqualTo(404);

        Resp deleteInUse = delete("/api/lists/" + shortListId, host);
        assertThat(deleteInUse.status()).isEqualTo(409);
        assertThat(read(deleteInUse.body(), ApiError.class).code()).isEqualTo("list_in_use");
    }

    @Test
    void targetCountSixIsAllowedAndSevenRejected() {
        String token = register("Six Shooter");
        UUID listId = createList(token, "Six words");
        bulkAdd(token, listId, """
                one - один
                two - два
                three - три
                four - четыре
                five - пять
                six - шесть
                """);

        Resp seven = post("/api/games", token,
                "{\"listId\":\"" + listId + "\",\"rounds\":5,\"targetCount\":7,\"penaltyEnabled\":false}");
        assertThat(seven.status()).isEqualTo(400);
        assertThat(read(seven.body(), ApiError.class).code()).isEqualTo("invalid_input");

        Resp six = post("/api/games", token,
                "{\"listId\":\"" + listId + "\",\"rounds\":5,\"targetCount\":6,\"penaltyEnabled\":false}");
        assertThat(six.status()).isEqualTo(201);
        assertThat(read(six.body(), GameCreateResponse.class).code()).hasSize(6);
    }

    @Test
    void multiplayerJoinLimit() {
        String host = register("Host Three");
        String guest1 = register("Guest One");
        String guest2 = register("Guest Two");
        String guest3 = register("Guest Three");

        UUID listId = createList(host, "Three players");
        bulkAdd(host, listId, """
                one - один
                two - два
                three - три
                """);

        Resp tooMany = post("/api/games", host,
                "{\"listId\":\"" + listId + "\",\"rounds\":5,\"targetCount\":3,\"penaltyEnabled\":false,\"maxPlayers\":7}");
        assertThat(tooMany.status()).isEqualTo(400);
        assertThat(read(tooMany.body(), ApiError.class).code()).isEqualTo("invalid_input");

        Resp create = post("/api/games", host,
                "{\"listId\":\"" + listId + "\",\"rounds\":5,\"targetCount\":3,\"penaltyEnabled\":false,\"maxPlayers\":3}");
        assertThat(create.status()).isEqualTo(201);
        String code = read(create.body(), GameCreateResponse.class).code();
        assertThat(read(create.body(), GameCreateResponse.class).maxPlayers()).isEqualTo(3);

        Resp join1 = post("/api/games/join", guest1, "{\"code\":\"" + code + "\"}");
        assertThat(join1.status()).isEqualTo(200);
        assertThat(read(join1.body(), GameView.class).maxPlayers()).isEqualTo(3);

        Resp join2 = post("/api/games/join", guest2, "{\"code\":\"" + code + "\"}");
        assertThat(join2.status()).isEqualTo(200);
        assertThat(read(join2.body(), GameView.class).players()).hasSize(3);

        Resp join3 = post("/api/games/join", guest3, "{\"code\":\"" + code + "\"}");
        assertThat(join3.status()).isEqualTo(409);
        assertThat(read(join3.body(), ApiError.class).code()).isEqualTo("game_full");
    }

    private String register(String nickname) {
        Resp resp = post("/api/device", null, "{\"nickname\":\"" + nickname + "\"}");
        assertThat(resp.status()).isEqualTo(200);
        return read(resp.body(), DeviceResponse.class).player().token();
    }

    private UUID createList(String token, String name) {
        Resp resp = post("/api/lists", token, "{\"name\":\"" + name + "\"}");
        assertThat(resp.status()).isEqualTo(201);
        return read(resp.body(), ListSummary.class).id();
    }

    private void bulkAdd(String token, UUID listId, String text) {
        Resp resp = post("/api/lists/" + listId + "/words/bulk", token,
                json.writeValueAsString(new BulkRequestBody(text)));
        assertThat(resp.status()).isEqualTo(200);
    }

    private record BulkRequestBody(String text) {
    }

    private Resp post(String path, String token, String body) {
        HttpRequest.Builder builder = base(path, token)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        return send(builder);
    }

    private Resp put(String path, String token, String body) {
        HttpRequest.Builder builder = base(path, token)
                .PUT(HttpRequest.BodyPublishers.ofString(body));
        return send(builder);
    }

    private Resp delete(String path, String token) {
        HttpRequest.Builder builder = base(path, token).DELETE();
        return send(builder);
    }

    private Resp get(String path, String token) {
        HttpRequest.Builder builder = base(path, token).GET();
        return send(builder);
    }

    private HttpRequest.Builder base(String path, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    private Resp send(HttpRequest.Builder builder) {
        try {
            HttpResponse<String> response = http.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString());
            return new Resp(response.statusCode(), response.body());
        } catch (Exception e) {
            throw new IllegalStateException("request failed", e);
        }
    }

    private <T> T read(String body, Class<T> type) {
        return json.readValue(body, type);
    }
}