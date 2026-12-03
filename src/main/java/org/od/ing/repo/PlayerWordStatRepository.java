package org.od.ing.repo;

import org.od.ing.domain.PlayerWordStat;
import org.od.ing.domain.PlayerWordStatKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PlayerWordStatRepository extends JpaRepository<PlayerWordStat, PlayerWordStatKey> {

    List<PlayerWordStat> findByPlayerIdIn(Collection<UUID> playerIds);
}