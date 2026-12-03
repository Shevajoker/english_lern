package org.od.ing.repo;

import org.od.ing.domain.Translation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TranslationRepository extends JpaRepository<Translation, UUID> {

    List<Translation> findByWordId(UUID wordId);

    List<Translation> findByWordIdIn(Collection<UUID> wordIds);

    Optional<Translation> findFirstByWordId(UUID wordId);

    long countByWordIdIn(Collection<UUID> wordIds);
}