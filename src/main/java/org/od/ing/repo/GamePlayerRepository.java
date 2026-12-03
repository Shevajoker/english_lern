package org.od.ing.repo;

import org.od.ing.domain.GamePlayer;
import org.od.ing.domain.GamePlayerKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GamePlayerRepository extends JpaRepository<GamePlayer, GamePlayerKey> {

    List<GamePlayer> findByGameId(UUID gameId);

    Optional<GamePlayer> findByGameIdAndPlayerId(UUID gameId, UUID playerId);

    boolean existsByGameIdAndPlayerId(UUID gameId, UUID playerId);

    long countByGameId(UUID gameId);
}