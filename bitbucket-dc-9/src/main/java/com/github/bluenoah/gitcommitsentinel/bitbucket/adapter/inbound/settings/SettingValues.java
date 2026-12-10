package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings;

import static java.util.function.Predicate.not;

import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.text.ControlCharacters;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushScope;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Glob;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Level;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The hook settings of one hook, read one key at a time: a blank setting is absent, an invalid one is reported with the
 * value as typed (its control characters neutralized) and is absent too, so its default applies. The keys every hook
 * has (branch regex, bypass users, failure mode, rule levels) are read here, the same way for every hook.
 */
final class SettingValues {

    private static final String BRANCH_PATTERN = "branchPattern";
    private static final String BYPASS_USERS = "bypassUsers";
    private static final String ON_FAILURE = "onFailure";
    private static final String RULE_LEVEL = "rule-%s";
    private static final String DEFAULT_CHOICE = "default";

    private final Map<String, ?> hookSettings;
    private final BiConsumer<String, String> reportInvalidSetting;
    private final ControlCharacters controlCharacters = new ControlCharacters();

    SettingValues(Map<String, ?> hookSettings, BiConsumer<String, String> reportInvalidSetting) {
        this.hookSettings = hookSettings;
        this.reportInvalidSetting = reportInvalidSetting;
    }

    PushScope scope() {
        return new PushScope(branchPattern(), Set.copyOf(commaOrLineSeparated(BYPASS_USERS)));
    }

    FailureMode onFailure() {
        return choice(ON_FAILURE, List.of(FailureMode.values())).orElse(FailureMode.OPEN);
    }

    Map<String, Level> ruleLevels(List<String> ruleNames) {
        return ruleNames.stream()
                .flatMap(ruleName -> choice(RULE_LEVEL.formatted(ruleName), List.of(Level.values()))
                        .map(level -> Map.entry(ruleName, level))
                        .stream())
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    <E extends Enum<E>> Optional<E> choice(String key, List<E> choices) {
        return nonBlank(key)
                .filter(not(raw -> raw.strip().equalsIgnoreCase(DEFAULT_CHOICE)))
                .flatMap(raw -> reportedIfEmpty(
                        choices.stream()
                                .filter(choice -> choiceName(choice).equalsIgnoreCase(raw.strip()))
                                .findFirst(),
                        key,
                        "Must be one of %s, got \"%s\"."
                                .formatted(acceptedChoices(choices), controlCharacters.neutralized(raw))));
    }

    Optional<List<String>> nonEmptyCommaOrLineSeparated(String key, String problemIfEmpty) {
        return nonBlank(key)
                .flatMap(raw -> reportedIfEmpty(
                        Optional.of(splitOnCommasAndNewlines(raw)).filter(not(List::isEmpty)), key, problemIfEmpty));
    }

    Optional<Integer> positiveInteger(String key) {
        return nonBlank(key)
                .flatMap(raw -> reportedIfEmpty(
                        positiveIntegerOf(raw),
                        key,
                        "Must be a positive integer, got \"%s\".".formatted(controlCharacters.neutralized(raw))));
    }

    List<Glob> globs(String key) {
        return nonBlank(key).stream()
                .flatMap(raw -> raw.lines())
                .filter(not(String::isBlank))
                .flatMap(line -> globOrReported(key, line).stream())
                .toList();
    }

    private Pattern branchPattern() {
        return nonBlank(BRANCH_PATTERN).flatMap(this::compiledOrReported).orElse(PushScope.DEFAULT_BRANCH_PATTERN);
    }

    private List<String> commaOrLineSeparated(String key) {
        return nonBlank(key).map(this::splitOnCommasAndNewlines).orElse(List.of());
    }

    private Optional<String> nonBlank(String key) {
        return Optional.ofNullable(Objects.toString(hookSettings.get(key), null))
                .filter(not(String::isBlank));
    }

    private Optional<Pattern> compiledOrReported(String regex) {
        try {
            return Optional.of(Pattern.compile(regex));
        } catch (PatternSyntaxException invalidRegex) {
            reportInvalidSetting.accept(
                    BRANCH_PATTERN, "Invalid regular expression: %s".formatted(invalidRegex.getDescription()));
            return Optional.empty();
        }
    }

    private Optional<Glob> globOrReported(String key, String line) {
        try {
            return Optional.of(Glob.parse(line));
        } catch (IllegalArgumentException invalidPattern) {
            reportInvalidSetting.accept(
                    key,
                    "Invalid pattern \"%s\": %s"
                            .formatted(controlCharacters.neutralized(line.strip()), invalidPattern.getMessage()));
            return Optional.empty();
        }
    }

    private <T> Optional<T> reportedIfEmpty(Optional<T> value, String key, String problem) {
        if (value.isEmpty()) {
            reportInvalidSetting.accept(key, problem);
        }
        return value;
    }

    private List<String> splitOnCommasAndNewlines(String raw) {
        return Arrays.stream(raw.split("[,\\n]"))
                .map(String::strip)
                .filter(not(String::isEmpty))
                .toList();
    }

    private <E extends Enum<E>> String acceptedChoices(List<E> choices) {
        return Stream.concat(Stream.of(DEFAULT_CHOICE), choices.stream().map(this::choiceName))
                .collect(Collectors.joining(", "));
    }

    private String choiceName(Enum<?> choice) {
        return choice.name().toLowerCase(Locale.ROOT);
    }

    private Optional<Integer> positiveIntegerOf(String raw) {
        try {
            return Optional.of(Integer.parseInt(raw.strip())).filter(number -> number > 0);
        } catch (NumberFormatException notANumber) {
            return Optional.empty();
        }
    }
}
