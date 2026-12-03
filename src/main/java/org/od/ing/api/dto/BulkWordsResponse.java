package org.od.ing.api.dto;

import java.util.List;

public record BulkWordsResponse(int added, int total, List<SkippedLine> skipped) {

    public record SkippedLine(int line, String text, String reason) {
    }
}