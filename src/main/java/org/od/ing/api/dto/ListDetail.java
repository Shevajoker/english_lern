package org.od.ing.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ListDetail(UUID id, String name, Instant createdAt, List<WordView> words) {

    public record WordView(UUID id, String en, String ru) {
    }
}