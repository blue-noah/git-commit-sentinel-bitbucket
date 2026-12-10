package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FileRuleConfigTest {

    @Test
    void theDefaultsAreTheBuiltInLevelsAWarningOnEditsAndTenMib() {
        // when
        var sut = FileRuleConfig.defaults();

        // then
        then(sut.configuredLevels()).isEmpty();
        then(sut.modifiedFilesLevel()).isEqualTo(Level.WARN);
        then(sut.forbiddenPatterns()).isEmpty();
        then(sut.allowedPatterns()).isEmpty();
        then(sut.maxFileSizeMib()).isEqualTo(10);
        then(sut.maxFileSizeBytes()).isEqualTo(10L * 1024 * 1024);
    }

    @Test
    void theMaxSizeInBytesDoesNotOverflow() {
        // when
        var sut = new FileRuleConfig(Map.of(), Level.WARN, List.of(), List.of(), 4096);

        // then
        then(sut.maxFileSizeBytes()).isEqualTo(4096L * 1024 * 1024);
    }

    @Test
    void theCollectionsCannotBeChangedAfterwards() {
        // given
        var levels = new HashMap<>(Map.of("secrets", Level.OFF));
        var forbidden = new ArrayList<>(List.of(Glob.parse("*.sql")));
        var allowed = new ArrayList<>(List.of(Glob.parse("*.pem")));
        var sut = new FileRuleConfig(levels, Level.WARN, forbidden, allowed, 10);

        // when
        levels.clear();
        forbidden.clear();
        allowed.clear();

        // then
        then(sut.configuredLevels()).hasSize(1);
        then(sut.forbiddenPatterns()).hasSize(1);
        then(sut.allowedPatterns()).hasSize(1);
    }
}
