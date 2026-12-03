package org.od.ing.repo;

import org.od.ing.domain.Word;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WordRepository extends JpaRepository<Word, UUID> {

    List<Word> findByListId(UUID listId);

    boolean existsByListIdAndEnIgnoreCase(UUID listId, String en);

    @Query("select w from Word w where w.listId = :listId and lower(w.en) = lower(:en)")
    Optional<Word> findByListIdAndEnIgnoreCase(UUID listId, String en);

    @Query("select count(distinct w.id) from Word w, Translation t "
            + "where w.id = t.wordId and w.listId = :listId")
    long countWithTranslation(UUID listId);

    List<Word> findByIdIn(Collection<UUID> ids);
}