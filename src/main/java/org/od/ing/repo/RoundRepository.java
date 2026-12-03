package org.od.ing.repo;

import org.od.ing.domain.Round;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RoundRepository extends JpaRepository<Round, UUID> {

    List<Round> findByGameIdOrderByIndex(UUID gameId);
}