package org.od.ing.repo;

import org.od.ing.domain.WordList;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WordListRepository extends JpaRepository<WordList, UUID> {

    List<WordList> findByOwnerPlayerIdOrderByCreatedAtDesc(UUID ownerPlayerId);

    Optional<WordList> findByIdAndOwnerPlayerId(UUID id, UUID ownerPlayerId);

    @Query("select count(w) from Word w where w.listId = :listId")
    long countWords(UUID listId);
}