package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.mock;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.BDDMockito;

class PushScopeTest {

    private static final Optional<String> ALICE = Optional.of("alice");

    private final PushReport report = mock(PushReport.class);

    private PushedRef branch(String name) {
        return new PushedRef("refs/heads/%s".formatted(name), name, true, false);
    }

    private boolean isChecked(PushScope sut, String branchName) {
        return sut.checkedRefIds(List.of(branch(branchName)), ALICE, report).isPresent();
    }

    @ParameterizedTest(name = "{0} -> checked: {1}")
    @CsvSource({"feature/ABC-1, true", "main, false", "my-feature/x, false"})
    void theDefaultPatternMatchesTheWholeBranchName(String branchName, boolean checked) {
        // given
        var sut = new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of());

        // when
        var isChecked = isChecked(sut, branchName);

        // then
        then(isChecked).isEqualTo(checked);
    }

    @ParameterizedTest(name = "{0} -> checked: {1}")
    @CsvSource({
        "feature/x, true",
        "tmp/x, true",
        "mainline, true",
        "main, false",
        "develop, false",
        "release/1.0, false"
    })
    void everyBranchExceptTheProtectedOnesPatternFromAdr0001(String branchName, boolean checked) {
        // given
        var sut = new PushScope(Pattern.compile("(?!main$|develop$|release/).+"), Set.of());

        // when
        var isChecked = isChecked(sut, branchName);

        // then
        then(isChecked).isEqualTo(checked);
    }

    @ParameterizedTest(name = "{0} exempt: {1}")
    @CsvSource({"CI-Bot, true", "ci-bot, true", "alice, false"})
    void listedUsernamesAreExemptIgnoringCase(String username, boolean exempt) {
        // given
        var sut = new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of("CI-Bot"));

        // when
        var checkedRefIds = sut.checkedRefIds(List.of(branch("feature/x")), Optional.of(username), report);

        // then
        then(checkedRefIds.isEmpty()).isEqualTo(exempt);
    }

    @Test
    void theCheckedRefsAreTheMatchingBranchesThatAreNotDeleted() {
        // given
        var sut = new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of());
        var refs = List.of(
                branch("feature/a"),
                branch("main"),
                new PushedRef("refs/heads/feature/gone", "feature/gone", true, true),
                new PushedRef("refs/tags/feature/v1", "feature/v1", false, false),
                branch("feature/b"));

        // when
        var checkedRefIds = sut.checkedRefIds(refs, ALICE, report);

        // then
        then(checkedRefIds).contains(Set.of("refs/heads/feature/a", "refs/heads/feature/b"));
        BDDMockito.then(report).shouldHaveNoInteractions();
    }

    @Test
    void theBypassUsersCannotBeChangedAfterwards() {
        // given
        var bypassUsers = new HashSet<>(Set.of("ci"));
        var sut = new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, bypassUsers);

        // when
        bypassUsers.add("alice");

        // then
        then(sut.bypassUsernames()).containsExactly("ci");
    }
}
