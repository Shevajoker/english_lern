package org.od.ing.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.od.ing.api.dto.GameCreateRequest;
import org.od.ing.api.dto.GameCreateResponse;
import org.od.ing.api.dto.GameJoinRequest;
import org.od.ing.api.dto.GameView;
import org.od.ing.domain.Game;
import org.od.ing.domain.Player;
import org.od.ing.repo.GameRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/games")
public class GameController {

    private final GameService gameService;
    private final GameRepository gameRepository;

    public GameController(GameService gameService, GameRepository gameRepository) {
        this.gameService = gameService;
        this.gameRepository = gameRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GameCreateResponse create(@AuthPlayer Player player,
                                     @Valid @RequestBody GameCreateRequest request) {
        return gameService.create(player, request.listId(), request.rounds(),
                request.targetCount(), request.penaltyEnabled(), request.maxPlayers());
    }

    @PostMapping("/join")
    public GameView join(@AuthPlayer Player player, @Valid @RequestBody GameJoinRequest request,
                         HttpServletRequest http) {
        String clientKey = http.getRemoteAddr() != null ? http.getRemoteAddr() : "unknown";
        return gameService.join(player, request.code(), clientKey);
    }

    @GetMapping("/{code}")
    public GameView get(@AuthPlayer Player player, @PathVariable String code) {
        Game game = gameRepository.findByCode(code.trim().toUpperCase(java.util.Locale.ROOT))
                .orElseThrow(() -> ApiException.notFound("game_not_found", "game not found"));
        return gameService.view(game);
    }
}