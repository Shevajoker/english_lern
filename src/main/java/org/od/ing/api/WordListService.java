package org.od.ing.api;

import org.od.ing.api.dto.BulkWordsResponse;
import org.od.ing.api.dto.ListDetail;
import org.od.ing.api.dto.ListSummary;
import org.od.ing.domain.BulkPairParser;
import org.od.ing.domain.Player;
import org.od.ing.domain.Translation;
import org.od.ing.domain.Word;
import org.od.ing.domain.WordList;
import org.od.ing.repo.GameRepository;
import org.od.ing.repo.TranslationRepository;
import org.od.ing.repo.WordListRepository;
import org.od.ing.repo.WordRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class WordListService {

    private final WordListRepository listRepository;
    private final WordRepository wordRepository;
    private final TranslationRepository translationRepository;
    private final GameRepository gameRepository;

    public WordListService(WordListRepository listRepository, WordRepository wordRepository,
                           TranslationRepository translationRepository, GameRepository gameRepository) {
        this.listRepository = listRepository;
        this.wordRepository = wordRepository;
        this.translationRepository = translationRepository;
        this.gameRepository = gameRepository;
    }

    @Transactional(readOnly = true)
    public List<ListSummary> findAll(Player player) {
        return listRepository.findByOwnerPlayerIdOrderByCreatedAtDesc(player.getId()).stream()
                .map(l -> new ListSummary(l.getId(), l.getName(),
                        (int) listRepository.countWords(l.getId()), l.getCreatedAt()))
                .toList();
    }

    @Transactional
    public ListSummary create(Player player, String name) {
        WordList list = new WordList();
        list.setId(UUID.randomUUID());
        list.setOwnerPlayerId(player.getId());
        list.setName(name.trim());
        list.setCreatedAt(Instant.now());
        listRepository.save(list);
        return new ListSummary(list.getId(), list.getName(), 0, list.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public ListDetail get(Player player, UUID id) {
        WordList list = requireOwned(player, id);
        List<Word> words = wordRepository.findByListId(id);
        List<ListDetail.WordView> views = new ArrayList<>();
        for (Word word : words) {
            String ru = translationRepository.findFirstByWordId(word.getId())
                    .map(Translation::getRu).orElse("");
            views.add(new ListDetail.WordView(word.getId(), word.getEn(), ru));
        }
        return new ListDetail(list.getId(), list.getName(), list.getCreatedAt(), views);
    }

    @Transactional
    public ListSummary rename(Player player, UUID id, String name) {
        WordList list = requireOwned(player, id);
        list.setName(name.trim());
        listRepository.save(list);
        return new ListSummary(list.getId(), list.getName(),
                (int) listRepository.countWords(list.getId()), list.getCreatedAt());
    }

    @Transactional
    public void delete(Player player, UUID id) {
        WordList list = requireOwned(player, id);
        if (gameRepository.existsByListId(id)) {
            throw ApiException.conflict("list_in_use", HttpStatus.CONFLICT,
                    "list is used by an existing game");
        }
        listRepository.delete(list);
    }

    @Transactional
    public BulkWordsResponse addWords(Player player, UUID id, String text) {
        requireOwned(player, id);
        BulkPairParser.Result parsed = BulkPairParser.parse(text);
        List<BulkWordsResponse.SkippedLine> skipped = new ArrayList<>();
        int added = 0;
        for (BulkPairParser.Rejected rejected : parsed.rejected()) {
            skipped.add(new BulkWordsResponse.SkippedLine(rejected.line(), rejected.text(), rejected.reason()));
        }
        for (BulkPairParser.Pair pair : parsed.pairs()) {
            if (wordRepository.existsByListIdAndEnIgnoreCase(id, pair.en())) {
                skipped.add(new BulkWordsResponse.SkippedLine(0, pair.en() + " — " + pair.ru(),
                        BulkPairParser.Rejected.DUPLICATE));
                continue;
            }
            Word word = new Word();
            word.setId(UUID.randomUUID());
            word.setListId(id);
            word.setEn(pair.en());
            word.setHotWeight(0);
            wordRepository.save(word);

            Translation translation = new Translation();
            translation.setId(UUID.randomUUID());
            translation.setWordId(word.getId());
            translation.setRu(pair.ru());
            translationRepository.save(translation);
            added++;
        }
        long total = wordRepository.findByListId(id).size();
        return new BulkWordsResponse(added, (int) total, skipped);
    }

    @Transactional(readOnly = true)
    public long countWordsWithTranslation(UUID listId) {
        return wordRepository.countWithTranslation(listId);
    }

    public void ensureOwned(Player player, UUID id) {
        requireOwned(player, id);
    }

    private WordList requireOwned(Player player, UUID id) {
        return listRepository.findByIdAndOwnerPlayerId(id, player.getId())
                .orElseThrow(() -> ApiException.notFound("list_not_found", "word list not found"));
    }
}