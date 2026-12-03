package org.od.ing.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ListSummary(UUID id, String name, int wordCount, Instant createdAt) {
}