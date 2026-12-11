package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings;

import static org.assertj.core.api.BDDAssertions.then;

import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FilesPolicy;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushLimits;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushScope;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Glob;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Level;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FilesSettingsParserTest {

    private final Map<String, String> reportedProblems = new HashMap<>();

    private FilesPolicy parse(Map<String, ?> hookSettings) {
        return new FilesSettingsParser(FileRuleSet.standard()).filesPolicy(hookSettings, reportedProblems::put);
    }

    @Test
    void emptySettingsGiveTheBuiltInDefaults() {
        // when
        var policy = parse(Map.of());

        // then
        then(policy.scope().branchPattern()).isEqualTo(PushScope.DEFAULT_BRANCH_PATTERN);
        then(policy.scope().bypassUsernames()).isEmpty();
        then(policy.fileRuleConfig()).isEqualTo(FileRuleConfig.defaults());
        then(policy.limits()).isEqualTo(new PushLimits(500, 5000, 30));
        then(policy.onFailure()).isEqualTo(FailureMode.OPEN);
        then(reportedProblems).isEmpty();
    }

    @Test
    void configuredValuesReplaceTheDefaults() {
        // given
        var hookSettings = new HashMap<String, Object>();
        hookSettings.put("branchPattern", ".+");
        hookSettings.put("bypassUsers", "ci\nrelease");
        hookSettings.put("rule-secrets", "warn");
        hookSettings.put("rule-binary", "OFF");
        hookSettings.put("rule-local-files", "default");
        hookSettings.put("modifiedFiles", "off");
        hookSettings.put("maxFileSize", 50);
        hookSettings.put("maxCommits", "10");
        hookSettings.put("maxFiles", " 20 ");
        hookSettings.put("maxSeconds", "5");
        hookSettings.put("onFailure", "closed");

        // when
        var policy = parse(hookSettings);

        // then
        then(policy.scope().branchPattern().pattern()).isEqualTo(".+");
        then(policy.scope().bypassUsernames()).containsExactlyInAnyOrder("ci", "release");
        then(policy.fileRuleConfig().configuredLevels())
                .containsOnly(Map.entry("secrets", Level.WARN), Map.entry("binary", Level.OFF));
        then(policy.fileRuleConfig().modifiedFilesLevel()).isEqualTo(Level.OFF);
        then(policy.fileRuleConfig().maxFileSizeMib()).isEqualTo(50);
        then(policy.limits()).isEqualTo(new PushLimits(10, 20, 5));
        then(policy.onFailure()).isEqualTo(FailureMode.CLOSED);
        then(reportedProblems).isEmpty();
    }

    @Test
    void everyRuleHasALevelSetting() {
        // given
        var hookSettings = new HashMap<String, Object>();
        FileRuleSet.standard().ruleNames().forEach(rule -> hookSettings.put("rule-%s".formatted(rule), "warn"));

        // when
        var policy = parse(hookSettings);

        // then
        then(policy.fileRuleConfig().configuredLevels())
                .containsOnlyKeys(
                        "secrets",
                        "dumps",
                        "build-output",
                        "artifacts",
                        "os-files",
                        "local-files",
                        "custom",
                        "file-size",
                        "binary");
    }

    @Test
    void patternsAreOnePerLineAndBlankLinesAreIgnored() {
        // when
        var policy = parse(Map.of("forbiddenPatterns", "*.sql\n\n  db/dumps/  \r\n", "allowedPatterns", "*.pem"));

        // then
        then(policy.fileRuleConfig().forbiddenPatterns())
                .extracting(Glob::pattern)
                .containsExactly("*.sql", "db/dumps/");
        then(policy.fileRuleConfig().allowedPatterns())
                .extracting(Glob::pattern)
                .containsExactly("*.pem");
        then(reportedProblems).isEmpty();
    }

    @Test
    void anInvalidPatternIsReportedAndLeftOutTheOthersKept() {
        // when
        var policy = parse(Map.of("forbiddenPatterns", "*.sql\ncore.[0-9\n*.csv"));

        // then
        then(policy.fileRuleConfig().forbiddenPatterns())
                .extracting(Glob::pattern)
                .containsExactly("*.sql", "*.csv");
        then(reportedProblems)
                .containsEntry("forbiddenPatterns", "Invalid pattern \"core.[0-9\": \"[\" is never closed by \"]\"");
    }

    @Test
    void theInvalidPatternEchoedHasItsControlCharactersNeutralized() {
        // when
        parse(Map.of("allowedPatterns", "\u202E[x"));

        // then
        then(reportedProblems)
                .containsEntry("allowedPatterns", "Invalid pattern \"\\u{202e}[x\": \"[\" is never closed by \"]\"");
    }

    @Test
    void modifiedFilesCanNeverBeAnError() {
        // when
        var policy = parse(Map.of("modifiedFiles", "error"));

        // then
        then(policy.fileRuleConfig().modifiedFilesLevel()).isEqualTo(Level.WARN);
        then(reportedProblems).containsEntry("modifiedFiles", "Must be one of default, off, warn, got \"error\".");
    }

    @Test
    void invalidNumbersAreReportedAndFallBackToTheDefaults() {
        // when
        var policy = parse(Map.of(
                "maxFileSize", "big", "maxCommits", "0", "maxFiles", "-1", "rule-dumps", "fatal", "maxSeconds", "0"));

        // then
        then(policy.fileRuleConfig().maxFileSizeMib()).isEqualTo(10);
        then(policy.limits()).isEqualTo(new PushLimits(500, 5000, 30));
        then(policy.fileRuleConfig().configuredLevels()).isEmpty();
        then(reportedProblems)
                .containsOnlyKeys("maxFileSize", "maxCommits", "maxFiles", "maxSeconds", "rule-dumps")
                .containsEntry("maxFileSize", "Must be a positive integer, got \"big\".");
    }
}
