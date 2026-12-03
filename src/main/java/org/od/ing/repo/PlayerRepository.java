package org.od.ing.repo;

import org.od.ing.domain.Player;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PlayerRepository extends JpaRepository<Player, UUID> {

    Optional<Player> findByToken(String token);

    Optional<Player> findByDeviceId(UUID deviceId);
}