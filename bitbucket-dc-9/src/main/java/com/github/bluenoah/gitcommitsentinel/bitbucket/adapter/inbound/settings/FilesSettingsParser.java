package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings;

import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FilesPolicy;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushLimits;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Level;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Turns the settings of the files hook, as saved from the settings form or through REST, into the {@link FilesPolicy}
 * the push check applies. A blank setting takes its default; an invalid one is reported, with the value as typed, and
 * takes its default too, so a push is always checked; an invalid pattern is reported and left out. Its keys are a
 * public contract: the form's field names and the REST API's JSON keys.
 */
public final class FilesSettingsParser {

    private static final String MODIFIED_FILES = "modifiedFiles";
    private static final String FORBIDDEN_PATTERNS = "forbiddenPatterns";
    private static final String ALLOWED_PATTERNS = "allowedPatterns";
    private static final String MAX_FILE_SIZE = "maxFileSize";
    private static final String MAX_COMMITS = "maxCommits";
    private static final String MAX_FILES = "maxFiles";
    private static final String MAX_SECONDS = "maxSeconds";

    private final FileRuleSet fileRuleSet;

    public FilesSettingsParser(FileRuleSet fileRuleSet) {
        this.fileRuleSet = fileRuleSet;
    }

    public FilesPolicy filesPolicy(Map<String, ?> hookSettings, BiConsumer<String, String> reportInvalidSetting) {
        var values = new SettingValues(hookSettings, reportInvalidSetting);
        return new FilesPolicy(
                values.scope(),
                new FileRuleConfig(
                        values.ruleLevels(fileRuleSet.ruleNames()),
                        values.choice(MODIFIED_FILES, List.of(Level.OFF, Level.WARN))
                                .orElse(FileRuleConfig.DEFAULT_MODIFIED_FILES_LEVEL),
                        values.globs(FORBIDDEN_PATTERNS),
                        values.globs(ALLOWED_PATTERNS),
                        values.positiveInteger(MAX_FILE_SIZE).orElse(FileRuleConfig.DEFAULT_MAX_FILE_SIZE_MIB)),
                new PushLimits(
                        values.positiveInteger(MAX_COMMITS).orElse(PushLimits.DEFAULT_MAX_COMMITS),
                        values.positiveInteger(MAX_FILES).orElse(PushLimits.DEFAULT_MAX_FILES),
                        values.positiveInteger(MAX_SECONDS).orElse(PushLimits.DEFAULT_MAX_SECONDS)),
                values.onFailure());
    }
}
