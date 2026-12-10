package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings;

import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushPolicy;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Rule;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleSet;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Turns the settings of the commit messages hook, as saved from the settings form or through REST, into the
 * {@link PushPolicy} the push check applies. A blank setting takes its default; an invalid one is reported, with the
 * value as typed, and takes its default too, so a push is always checked. Its keys are a public contract: the form's
 * field names and the REST API's JSON keys.
 */
public final class SettingsParser {

    private static final String TYPES = "types";
    private static final String HEADER_MAX_LENGTH = "headerMaxLength";

    private final RuleSet ruleSet;

    public SettingsParser(RuleSet ruleSet) {
        this.ruleSet = ruleSet;
    }

    public PushPolicy pushPolicy(Map<String, ?> hookSettings, BiConsumer<String, String> reportInvalidSetting) {
        var values = new SettingValues(hookSettings, reportInvalidSetting);
        return new PushPolicy(
                values.scope(),
                new RuleConfig(
                        values.nonEmptyCommaOrLineSeparated(
                                        TYPES, "List at least one type, or leave blank for the defaults.")
                                .orElse(RuleConfig.DEFAULT_ALLOWED_TYPES),
                        values.positiveInteger(HEADER_MAX_LENGTH).orElse(RuleConfig.DEFAULT_HEADER_MAX_LENGTH),
                        values.ruleLevels(ruleSet.rulesInReportingOrder().stream()
                                .map(Rule::name)
                                .toList())),
                values.onFailure());
    }
}
