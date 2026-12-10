package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PushedCommitTest {

    @ParameterizedTest
    @ValueSource(strings = {"feat: add login", "feat: add login\n\nbody", "feat: add login\r\n\r\nbody"})
    void theHeaderIsTheFirstLineOfTheMessage(String message) {
        // given
        var sut = new PushedCommit("abc1234def", "abc1234", message, 1, "refs/heads/feature/x", "feature/x");

        // when
        var header = sut.header();

        // then
        then(header).isEqualTo("feat: add login");
    }

    @ParameterizedTest(name = "{1} parent(s) on {0} -> checked: {2}")
    @CsvSource({
        "refs/heads/feature/x, 1, true",
        "refs/heads/feature/x, 0, true",
        "refs/heads/feature/x, 2, false",
        "refs/heads/main, 1, false"
    })
    void onlyCommitsOfACheckedRefThatAreNotMergesAreChecked(String refId, int parentCount, boolean checked) {
        // given
        var sut = new PushedCommit("abc1234def", "abc1234", "feat: x", parentCount, refId, "x");

        // when
        var isChecked = sut.isCheckedOn(Set.of("refs/heads/feature/x"));

        // then
        then(isChecked).isEqualTo(checked);
    }
}
