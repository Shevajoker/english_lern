package org.od.ing.repo;

import org.od.ing.domain.Game;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GameRepository extends JpaRepository<Game, UUID> {

    Optional<Game> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByListId(UUID listId);
}