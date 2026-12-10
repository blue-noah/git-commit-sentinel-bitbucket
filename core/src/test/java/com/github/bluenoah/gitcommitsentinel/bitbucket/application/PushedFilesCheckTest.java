package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.mock;
import static org.mockito.BDDMockito.times;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Level;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleViolation;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.BDDMockito;

class PushedFilesCheckTest {

    private static final String FEATURE = "refs/heads/feature/x";
    private static final byte[] ZIP = HexFormat.of().parseHex("504b030400");

    private final PushReport report = mock(PushReport.class);
    private final InMemoryRepositoryFiles repositoryFiles = new InMemoryRepositoryFiles();

    private PushedFilesCheck check(PushLimits limits) {
        var policy = new FilesPolicy(
                new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of()),
                FileRuleConfig.defaults(),
                limits,
                FailureMode.OPEN);
        return new PushedFilesCheck(FileRuleSet.standard(), policy, Set.of(FEATURE), report, repositoryFiles);
    }

    private PushedFilesCheck sut() {
        return check(new PushLimits(PushLimits.DEFAULT_MAX_COMMITS, PushLimits.DEFAULT_MAX_FILES));
    }

    static PushedCommit commit(String id, String refId, int parentCount) {
        return new PushedCommit(id, "short-%s".formatted(id), "feat: x", parentCount, refId, "feature/x");
    }

    private ChangedFile added(String path) {
        return new ChangedFile(path, true);
    }

    @Test
    void aCommitWithoutForbiddenFilesPassesSilently() {
        // given
        repositoryFiles.commit("c1", added("src/App.java"));
        var sut = sut();

        // when
        var keepStreaming = sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isTrue();
        then(verdict).isEqualTo(new PushedFilesVerdict(0, false));
        BDDMockito.then(report).shouldHaveNoInteractions();
    }

    @Test
    void everyFileOfACommitIsReportedTogetherAndOneErrorRejects() {
        // given
        var c1 = commit("c1", FEATURE, 1);
        repositoryFiles.commit("c1", added(".env"), added("src/App.java"), added(".DS_Store"));
        var sut = sut();

        // when
        sut.check(c1);
        var verdict = sut.finish();

        // then
        then(verdict.rejectsThePush()).isTrue();
        then(verdict.commitsWithErrors()).isOne();
        BDDMockito.then(report)
                .should()
                .violations(
                        c1,
                        List.of(
                                new RuleViolation("secrets", Level.ERROR, ".env matches \".env\""),
                                new RuleViolation("local-files", Level.WARN, ".DS_Store matches \".DS_Store\"")));
    }

    @Test
    void warningsAreReportedButDoNotReject() {
        // given
        repositoryFiles.commit("c1", added(".DS_Store"));
        var sut = sut();

        // when
        sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(verdict.rejectsThePush()).isFalse();
        BDDMockito.then(report).should().violations(any(), any());
    }

    @Test
    void theFileIsReadAtTheCommitThatChangesIt() {
        // given
        repositoryFiles.commit("c1", added("tool.bin")).file("c1", "tool.bin", 5, ZIP);
        var sut = sut();

        // when
        sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(verdict.rejectsThePush()).isTrue();
        then(repositoryFiles.reads()).containsExactly("changes c1", "size c1:tool.bin", "first 8000 bytes c1:tool.bin");
    }

    @Test
    void aModificationIsAtMostAWarning() {
        // given
        repositoryFiles.commit("c1", new ChangedFile(".env", false));
        var sut = sut();

        // when
        sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(verdict.rejectsThePush()).isFalse();
        BDDMockito.then(report)
                .should()
                .violations(any(), eq(List.of(new RuleViolation("secrets", Level.WARN, ".env matches \".env\""))));
    }

    @Test
    void mergeCommitsAndCommitsOfOtherBranchesAreNotRead() {
        // given
        repositoryFiles.commit("c1", added(".env")).commit("c2", added(".env"));
        var sut = sut();

        // when
        sut.check(commit("c1", FEATURE, 2));
        sut.check(commit("c2", "refs/heads/main", 1));
        var verdict = sut.finish();

        // then
        then(verdict).isEqualTo(new PushedFilesVerdict(0, false));
        then(repositoryFiles.reads()).isEmpty();
    }

    @Test
    void pastTheCommitLimitTheRestIsLeftUncheckedAndStreamingStops() {
        // given
        repositoryFiles.commit("c1", added(".env")).commit("c2", added(".env")).commit("c3", added(".env"));
        var sut = check(new PushLimits(2, 100));

        // when
        var first = sut.check(commit("c1", FEATURE, 1));
        var second = sut.check(commit("c2", FEATURE, 1));
        var third = sut.check(commit("c3", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(List.of(first, second, third)).containsExactly(true, true, false);
        then(verdict).isEqualTo(new PushedFilesVerdict(2, true));
        then(repositoryFiles.reads()).containsExactly("changes c1", "changes c2");
    }

    @Test
    void commitsNotCheckedDoNotCountTowardsTheLimit() {
        // given
        repositoryFiles.commit("c2", added(".env"));
        var sut = check(new PushLimits(1, 100));

        // when
        sut.check(commit("c1", FEATURE, 2));
        var keepStreaming = sut.check(commit("c2", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isTrue();
        then(verdict).isEqualTo(new PushedFilesVerdict(1, false));
    }

    @Test
    void pastTheFileLimitTheRestIsLeftUncheckedAndStreamingStops() {
        // given
        repositoryFiles.commit("c1", added("a.txt"), added(".env")).commit("c2", added("b.pem"), added("c.pem"));
        var sut = check(new PushLimits(100, 3));

        // when
        var first = sut.check(commit("c1", FEATURE, 1));
        var second = sut.check(commit("c2", FEATURE, 1));
        var afterTheLimit = sut.check(commit("c3", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(List.of(first, second, afterTheLimit)).containsExactly(true, false, false);
        then(verdict).isEqualTo(new PushedFilesVerdict(2, true));
        then(repositoryFiles.reads())
                .containsExactly("changes c1", "size c1:a.txt", "first 8000 bytes c1:a.txt", "changes c2");
    }

    @Test
    void theFilesOfACommitStopBeingStreamedAtTheFileLimit() {
        // given
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"), added("c.txt"));
        var sut = check(new PushLimits(100, 1));

        // when
        sut.check(commit("c1", FEATURE, 1));

        // then
        then(repositoryFiles.offeredFiles()).containsExactly("a.txt", "b.txt");
    }

    @Test
    void aCommitWhoseChangesTheRepositoryTruncatesGoesPastTheLimitsAndItsErrorsStillCount() {
        // given
        repositoryFiles.commit("c1", added(".env")).truncated("c1");
        var sut = check(new PushLimits(100, 5000));

        // when
        var keepStreaming = sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isFalse();
        then(verdict.limitReached()).isTrue();
        then(verdict.commitsWithErrors()).isEqualTo(1);
    }

    @Test
    void exactlyReachingTheLimitsIsNotGoingPastThem() {
        // given
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"));
        var sut = check(new PushLimits(1, 2));

        // when
        var keepStreaming = sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isTrue();
        then(verdict.limitReached()).isFalse();
    }

    @Test
    void theReportIsCappedButEveryErrorStillCounts() {
        // given
        var commits = 25;
        IntStream.range(0, commits).forEach(i -> repositoryFiles.commit("c%s".formatted(i), added(".env")));
        var sut = sut();

        // when
        IntStream.range(0, commits).forEach(i -> sut.check(commit("c%s".formatted(i), FEATURE, 1)));
        var verdict = sut.finish();

        // then
        then(verdict.commitsWithErrors()).isEqualTo(commits);
        BDDMockito.then(report).should(times(20)).violations(any(), any());
        BDDMockito.then(report).should().commitsWithViolationsNotShown(5);
    }
}
