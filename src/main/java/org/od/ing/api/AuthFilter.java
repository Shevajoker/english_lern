package org.od.ing.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.od.ing.domain.Player;
import org.od.ing.repo.PlayerRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

@Component
public class AuthFilter extends OncePerRequestFilter {

    public static final String PLAYER_ATTR = "ing.player";
    private static final String BEARER_PREFIX = "Bearer ";

    private final PlayerRepository playerRepository;

    public AuthFilter(PlayerRepository playerRepository) {
        this.playerRepository = playerRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            Optional<Player> player = token.isEmpty() ? Optional.empty()
                    : playerRepository.findByToken(token);
            player.ifPresent(p -> request.setAttribute(PLAYER_ATTR, p));
        }
        filterChain.doFilter(request, response);
    }
}