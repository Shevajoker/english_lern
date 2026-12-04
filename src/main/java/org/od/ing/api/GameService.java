package org.od.ing.api;

import org.od.ing.api.dto.GameCreateResponse;
import org.od.ing.api.dto.GameView;
import org.od.ing.domain.Game;
import org.od.ing.domain.GameCodeGenerator;
import org.od.ing.domain.GamePlayer;
import org.od.ing.domain.Player;
import org.od.ing.repo.GamePlayerRepository;
import org.od.ing.repo.GameRepository;
import org.od.ing.repo.PlayerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class GameService {

    private static final Duration TTL = Duration.ofMinutes(30);
    private static final int DEFAULT_MAX_PLAYERS = 2;

    private final GameRepository gameRepository;
    private final GamePlayerRepository gamePlayerRepository;
    private final PlayerRepository playerRepository;
    private final WordListService wordListService;
    private final GameCodeGenerator codeGenerator;
    private final JoinRateLimiter rateLimiter;
    private final Clock clock;
    private final String baseUrl;

    public GameService(GameRepository gameRepository,
                       GamePlayerRepository gamePlayerRepository,
                       PlayerRepository playerRepository,
                       WordListService wordListService,
                       GameCodeGenerator codeGenerator,
                       JoinRateLimiter rateLimiter,
                       Clock clock,
                       @Value("${app.base-url}") String baseUrl) {
        this.gameRepository = gameRepository;
        this.gamePlayerRepository = gamePlayerRepository;
        this.playerRepository = playerRepository;
        this.wordListService = wordListService;
        this.codeGenerator = codeGenerator;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
        this.baseUrl = baseUrl;
    }

    @Transactional
    public GameCreateResponse create(Player player, UUID listId, int rounds, int targetCount,
                                     boolean penaltyEnabled, Integer maxPlayers) {
        wordListService.ensureOwned(player, listId);
        long available = wordListService.countWordsWithTranslation(listId);
        if (available < targetCount) {
            throw ApiException.conflict("list_too_short", HttpStatus.BAD_REQUEST,
                    "list has " + available + " words with translation, need " + targetCount);
        }
        int players = maxPlayers == null ? DEFAULT_MAX_PLAYERS : maxPlayers;
        String code = nextUniqueCode();
        Instant now = clock.instant();

        Game game = new Game();
        game.setId(UUID.randomUUID());
        game.setCode(code);
        game.setHostPlayerId(player.getId());
        game.setListId(listId);
        game.setRounds(rounds);
        game.setTargetCount(targetCount);
        game.setPenaltyEnabled(penaltyEnabled);
        game.setMaxPlayers(players);
        game.setStatus(Game.Status.WAITING);
        game.setCreatedAt(now);
        game.setExpiresAt(now.plus(TTL));
        gameRepository.save(game);

        GamePlayer host = new GamePlayer();
        host.setGameId(game.getId());
        host.setPlayerId(player.getId());
        host.setRole(GamePlayer.ROLE_HOST);
        host.setScore(0);
        gamePlayerRepository.save(host);

        return new GameCreateResponse(code, joinUrl(code), players);
    }

    @Transactional
    public GameView join(Player player, String rawCode, String clientKey) {
        if (!rateLimiter.allow(clientKey)) {
            throw new ApiException("rate_limited", HttpStatus.TOO_MANY_REQUESTS,
                    "too many join attempts, try again later");
        }
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        Game game = gameRepository.findByCode(code)
                .orElseThrow(() -> ApiException.notFound("game_not_found", "game not found"));

        if (game.getExpiresAt().isBefore(clock.instant())) {
            throw ApiException.conflict("game_expired", HttpStatus.CONFLICT, "game link expired");
        }
        if (game.getStatus() != Game.Status.WAITING) {
            throw ApiException.conflict("game_not_waiting", HttpStatus.CONFLICT, "game already started");
        }
        if (gamePlayerRepository.existsByGameIdAndPlayerId(game.getId(), player.getId())) {
            return view(game);
        }
        if (gamePlayerRepository.countByGameId(game.getId()) >= game.getMaxPlayers()) {
            throw ApiException.conflict("game_full", HttpStatus.CONFLICT, "game is full");
        }
        GamePlayer guest = new GamePlayer();
        guest.setGameId(game.getId());
        guest.setPlayerId(player.getId());
        guest.setRole(GamePlayer.ROLE_GUEST);
        guest.setScore(0);
        gamePlayerRepository.save(guest);
        return view(game);
    }

    @Transactional(readOnly = true)
    public GameView view(Game game) {
        List<GameView.PlayerSlot> players = gamePlayerRepository.findByGameId(game.getId()).stream()
                .sorted(Comparator.comparing(GamePlayer::getRole))
                .map(gp -> {
                    Player p = playerRepository.findById(gp.getPlayerId()).orElseThrow();
                    return new GameView.PlayerSlot(p.getId(), p.getNickname(), gp.getRole());
                })
                .toList();
        return new GameView(game.getCode(), game.getStatus().name(), game.getRounds(),
                game.getTargetCount(), game.isPenaltyEnabled(), game.getMaxPlayers(), players);
    }

    private String nextUniqueCode() {
        for (int i = 0; i < 100; i++) {
            String code = codeGenerator.next();
            if (!gameRepository.existsByCode(code)) {
                return code;
            }
        }
        throw new ApiException("internal_error", HttpStatus.INTERNAL_SERVER_ERROR,
                "could not generate unique game code");
    }

    private String joinUrl(String code) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + "/join/" + code;
    }
}