package org.od.ing.ws;

import org.od.ing.domain.Game;
import org.od.ing.domain.GamePlayer;
import org.od.ing.domain.Player;
import org.od.ing.game.GameRegistry;
import org.od.ing.game.GameRoom;
import org.od.ing.repo.GamePlayerRepository;
import org.od.ing.repo.GameRepository;
import org.od.ing.repo.PlayerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class GameSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(GameSocketHandler.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final PlayerRepository playerRepository;
    private final GameRepository gameRepository;
    private final GamePlayerRepository gamePlayerRepository;
    private final GameRegistry registry;

    public GameSocketHandler(PlayerRepository playerRepository, GameRepository gameRepository,
                             GamePlayerRepository gamePlayerRepository, GameRegistry registry) {
        this.playerRepository = playerRepository;
        this.gameRepository = gameRepository;
        this.gamePlayerRepository = gamePlayerRepository;
        this.registry = registry;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        try {
            String token = queryParam(session.getUri(), "token");
            Optional<Player> player = (token == null || token.isBlank())
                    ? Optional.empty() : playerRepository.findByToken(token);
            if (player.isEmpty()) {
                session.close(new CloseStatus(4401, "bad_token"));
                return;
            }
            Game game = resolveGame(player.get().getId(), queryParam(session.getUri(), "game"));
            if (game == null) {
                sendError(session, "not_in_game", "player is not part of an active game");
                session.close(new CloseStatus(4402, "not_in_game"));
                return;
            }
            List<GamePlayer> members = gamePlayerRepository.findByGameId(game.getId());
            if (members.stream().noneMatch(m -> m.getPlayerId().equals(player.get().getId()))) {
                sendError(session, "not_in_game", "player is not part of this game");
                session.close(new CloseStatus(4402, "not_in_game"));
                return;
            }
            List<UUID> memberIds = members.stream().map(GamePlayer::getPlayerId).toList();
            GameRoom room = registry.bind(game, memberIds, game.getHostPlayerId());
            registry.bindSession(session.getId(), room, player.get().getId());
            room.attach(player.get().getId(), session);
        } catch (Exception e) {
            log.warn("websocket handshake failed: {}", e.getMessage());
            try {
                session.close(new CloseStatus(4401, "bad_token"));
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        GameRegistry.SessionBinding binding = registry.binding(session.getId());
        if (binding == null) {
            return;
        }
        binding.room().handleText(binding.playerId(), message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        GameRegistry.SessionBinding binding = registry.binding(session.getId());
        registry.unbind(session.getId());
        if (binding != null) {
            binding.room().detach(session);
        }
    }

    private Game resolveGame(UUID playerId, String codeParam) {
        if (codeParam != null && !codeParam.isBlank()) {
            return gameRepository.findByCode(codeParam.trim().toUpperCase(java.util.Locale.ROOT))
                    .filter(game -> game.getExpiresAt().isAfter(Instant.now()))
                    .orElse(null);
        }
        return gameRepository.findActiveGamesByPlayer(playerId).stream()
                .filter(game -> game.getExpiresAt().isAfter(Instant.now()))
                .findFirst()
                .orElse(null);
    }

    private void sendError(WebSocketSession session, String code, String message) {
        try {
            String payload = JSON.writeValueAsString(Map.of(
                    "type", "error", "code", code, "message", message));
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(payload));
            }
        } catch (Exception ignored) {
        }
    }

    private static String queryParam(URI uri, String name) {
        if (uri == null || uri.getRawQuery() == null) {
            return null;
        }
        for (String pair : uri.getRawQuery().split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return java.net.URLDecoder.decode(pair.substring(eq + 1),
                        java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}