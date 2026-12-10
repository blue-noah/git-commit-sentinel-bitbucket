package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.util.List;
import java.util.Map;

public record FileRuleConfig(
        Map<String, Level> configuredLevels,
        Level modifiedFilesLevel,
        List<Glob> forbiddenPatterns,
        List<Glob> allowedPatterns,
        int maxFileSizeMib) {

    public static final Level DEFAULT_MODIFIED_FILES_LEVEL = Level.WARN;
    public static final int DEFAULT_MAX_FILE_SIZE_MIB = 10;

    private static final long BYTES_PER_MIB = 1024L * 1024L;

    public FileRuleConfig {
        configuredLevels = Map.copyOf(configuredLevels);
        forbiddenPatterns = List.copyOf(forbiddenPatterns);
        allowedPatterns = List.copyOf(allowedPatterns);
    }

    public static FileRuleConfig defaults() {
        return new FileRuleConfig(
                Map.of(), DEFAULT_MODIFIED_FILES_LEVEL, List.of(), List.of(), DEFAULT_MAX_FILE_SIZE_MIB);
    }

    long maxFileSizeBytes() {
        return maxFileSizeMib * BYTES_PER_MIB;
    }
}
