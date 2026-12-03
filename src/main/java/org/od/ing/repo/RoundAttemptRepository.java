package org.od.ing.repo;

import org.od.ing.domain.RoundAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RoundAttemptRepository extends JpaRepository<RoundAttempt, Long> {

    List<RoundAttempt> findByRoundId(UUID roundId);
}