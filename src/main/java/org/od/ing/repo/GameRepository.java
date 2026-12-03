package org.od.ing.repo;

import org.od.ing.domain.Game;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameRepository extends JpaRepository<Game, UUID> {

    Optional<Game> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByListId(UUID listId);

    @Query("select g from Game g, GamePlayer gp "
            + "where g.id = gp.gameId and gp.playerId = :playerId "
            + "and g.status in :statuses order by g.createdAt desc")
    List<Game> findActiveGamesByPlayer(@Param("playerId") UUID playerId,
                                        @Param("statuses") Collection<Game.Status> statuses);

    default List<Game> findActiveGamesByPlayer(UUID playerId) {
        return findActiveGamesByPlayer(playerId,
                List.of(Game.Status.WAITING, Game.Status.PLAYING));
    }
}