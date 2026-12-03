package org.od.ing.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BulkPairParserTest {

    @Test
    void parsesEmDashSeparator() {
        BulkPairParser.Result result = BulkPairParser.parse("solemn — торжественный");
        assertThat(result.pairs()).containsExactly(new BulkPairParser.Pair("solemn", "торжественный"));
        assertThat(result.rejected()).isEmpty();
    }

    @Test
    void parsesSimpleHyphenSeparator() {
        BulkPairParser.Result result = BulkPairParser.parse("cat - кот");
        assertThat(result.pairs()).containsExactly(new BulkPairParser.Pair("cat", "кот"));
    }

    @Test
    void parsesEnDashSeparator() {
        BulkPairParser.Result result = BulkPairParser.parse("dog – собака");
        assertThat(result.pairs()).containsExactly(new BulkPairParser.Pair("dog", "собака"));
    }

    @Test
    void keepsInternalHyphenInEnglishWord() {
        BulkPairParser.Result result = BulkPairParser.parse("well-known — хорошо известный");
        assertThat(result.pairs()).containsExactly(new BulkPairParser.Pair("well-known", "хорошо известный"));
    }

    @Test
    void parsesWithoutSpaceAfterDash() {
        BulkPairParser.Result result = BulkPairParser.parse("solemn —торжественный");
        assertThat(result.pairs()).containsExactly(new BulkPairParser.Pair("solemn", "торжественный"));
    }

    @Test
    void parsesMultipleLines() {
        String text = "cat - кот\r\ndog — собака\n\nmouse\t-\tмышь\n";
        BulkPairParser.Result result = BulkPairParser.parse(text);
        assertThat(result.pairs()).containsExactly(
                new BulkPairParser.Pair("cat", "кот"),
                new BulkPairParser.Pair("dog", "собака"),
                new BulkPairParser.Pair("mouse", "мышь"));
        assertThat(result.rejected()).isEmpty();
    }

    @Test
    void rejectsLineWithoutSeparator() {
        BulkPairParser.Result result = BulkPairParser.parse("just some text");
        assertThat(result.pairs()).isEmpty();
        assertThat(result.rejected()).singleElement()
                .satisfies(r -> {
                    assertThat(r.line()).isEqualTo(1);
                    assertThat(r.reason()).isEqualTo(BulkPairParser.Rejected.NO_SEPARATOR);
                });
    }

    @Test
    void rejectsDuplicateEnglishWordIgnoringCase() {
        BulkPairParser.Result result = BulkPairParser.parse("cat - кот\nCAT - киса");
        assertThat(result.pairs()).containsExactly(new BulkPairParser.Pair("cat", "кот"));
        assertThat(result.rejected()).singleElement()
                .satisfies(r -> assertThat(r.reason()).isEqualTo(BulkPairParser.Rejected.DUPLICATE));
    }

    @Test
    void rejectsEmptySide() {
        BulkPairParser.Result result = BulkPairParser.parse("orphan -");
        assertThat(result.pairs()).isEmpty();
        assertThat(result.rejected()).singleElement()
                .satisfies(r -> assertThat(r.reason()).isEqualTo(BulkPairParser.Rejected.EMPTY));
    }

    @Test
    void blankInputGivesEmptyResult() {
        assertThat(BulkPairParser.parse(null).pairs()).isEmpty();
        assertThat(BulkPairParser.parse("  \n \n ").pairs()).isEmpty();
    }

    @Test
    void reportsLineNumbersForRejectedLines() {
        BulkPairParser.Result result = BulkPairParser.parse("good - пара\nbad line\ncat - кот\nCat - x");
        assertThat(result.pairs()).hasSize(2);
        assertThat(result.rejected()).hasSize(2);
        assertThat(result.rejected().get(0).line()).isEqualTo(2);
        assertThat(result.rejected().get(1).line()).isEqualTo(4);
    }
}