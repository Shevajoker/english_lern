package org.od.ing.api;

import jakarta.validation.Valid;
import org.od.ing.api.dto.BulkWordsRequest;
import org.od.ing.api.dto.BulkWordsResponse;
import org.od.ing.api.dto.ListCreateRequest;
import org.od.ing.api.dto.ListDetail;
import org.od.ing.api.dto.ListSummary;
import org.od.ing.domain.Player;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/lists")
public class WordListController {

    private final WordListService wordListService;

    public WordListController(WordListService wordListService) {
        this.wordListService = wordListService;
    }

    @GetMapping
    public List<ListSummary> findAll(@AuthPlayer Player player) {
        return wordListService.findAll(player);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ListSummary create(@AuthPlayer Player player, @Valid @RequestBody ListCreateRequest request) {
        return wordListService.create(player, request.name());
    }

    @GetMapping("/{id}")
    public ListDetail get(@AuthPlayer Player player, @PathVariable UUID id) {
        return wordListService.get(player, id);
    }

    @PutMapping("/{id}")
    public ListSummary rename(@AuthPlayer Player player, @PathVariable UUID id,
                              @Valid @RequestBody ListCreateRequest request) {
        return wordListService.rename(player, id, request.name());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthPlayer Player player, @PathVariable UUID id) {
        wordListService.delete(player, id);
    }

    @PostMapping("/{id}/words/bulk")
    public BulkWordsResponse addWords(@AuthPlayer Player player, @PathVariable UUID id,
                                      @Valid @RequestBody BulkWordsRequest request) {
        return wordListService.addWords(player, id, request.text());
    }
}