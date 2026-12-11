package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings;

import static org.assertj.core.api.BDDAssertions.then;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Level;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleSet;
import io.hosuaby.inject.resources.junit.jupiter.GivenTextResource;
import io.hosuaby.inject.resources.junit.jupiter.TestWithResources;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

@TestWithResources
class SoyFormTest {

    @GivenTextResource("/static/sentinel.soy")
    String soy;

    @GivenTextResource("/atlassian-plugin.xml")
    String descriptor;

    @Test
    void formHasAFieldForEverySettingAndRule() {
        // given
        var settingKeys = List.of("branchPattern", "types", "headerMaxLength", "bypassUsers");
        var selectKeys = List.of("onFailure");
        var rules = RuleSet.standard().rulesInReportingOrder();

        // then
        settingKeys.forEach(key -> then(soy).as("field %s", key).contains("{param name: '%s' /}".formatted(key)));
        selectKeys.forEach(key -> then(soy).as("field %s", key).contains("name=\"%s\"".formatted(key)));
        rules.forEach(rule ->
                then(soy).as("level of rule %s", rule.name()).contains("{param rule: '%s' /}".formatted(rule.name())));
        then(soy).contains("value=\"%s\"".formatted("default"));
        Arrays.stream(Level.values())
                .forEach(level ->
                        then(soy).contains("value=\"%s\"".formatted(level.name().toLowerCase(Locale.ROOT))));
    }

    @Test
    void theFilesFormHasAFieldForEverySettingAndRule() {
        // given
        var filesForm = soy.substring(soy.indexOf("{template .filesHookForm}"));
        var filesFormBody = filesForm.substring(0, filesForm.indexOf("{/template}"));
        var settingKeys = List.of(
                "branchPattern",
                "forbiddenPatterns",
                "allowedPatterns",
                "maxFileSize",
                "maxCommits",
                "maxFiles",
                "maxSeconds",
                "bypassUsers");

        // then
        settingKeys.forEach(
                key -> then(filesFormBody).as("field %s", key).contains("{param name: '%s' /}".formatted(key)));
        FileRuleSet.standard()
                .ruleNames()
                .forEach(rule -> then(filesFormBody)
                        .as("level of rule %s", rule)
                        .contains("{param rule: '%s' /}".formatted(rule)));
        then(filesFormBody).contains("{call .modifiedFiles}", "{call .onFailure}");
        then(soy).contains("name=\"modifiedFiles\"", "value=\"open\"", "value=\"closed\"");
    }

    @Test
    void thePluginDescriptorNamesTheFormTemplatesTheSoyFileDefines() {
        // given
        var namespace = firstMatch(soy, "\\{namespace ([\\w.]+)}");
        var publicTemplates = Pattern.compile("\\{template \\.(\\w+)}")
                .matcher(soy)
                .results()
                .map(match -> "%s.%s".formatted(namespace, match.group(1)))
                .toList();

        // then
        then(publicTemplates).hasSize(2);
        publicTemplates.forEach(template -> then(descriptor).contains("<view>%s</view>".formatted(template)));
    }

    @Test
    void thePluginDescriptorDeclaresBothHooksWithTheirPublicKeys() {
        // then
        then(descriptor)
                .contains(
                        "<repository-hook key=\"git-commit-sentinel-bitbucket-hook\" name=\"Git Commit Sentinel for Bitbucket\"",
                        "<repository-hook key=\"git-commit-sentinel-bitbucket-files-hook\" name=\"Git Commit Sentinel for Bitbucket: files\"");
    }

    @Test
    void thePluginDescriptorNamesTheFormTemplateTheSoyFileDefines() {
        // when
        var formTemplate = "%s.%s"
                .formatted(firstMatch(soy, "\\{namespace ([\\w.]+)}"), firstMatch(soy, "\\{template \\.(\\w+)}"));

        // then
        then(descriptor).contains("<view>%s</view>".formatted(formTemplate));
    }

    private String firstMatch(String text, String regex) {
        return Pattern.compile(regex)
                .matcher(text)
                .results()
                .findFirst()
                .orElseThrow()
                .group(1);
    }
}
