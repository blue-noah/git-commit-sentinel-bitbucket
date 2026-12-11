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
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.BDDMockito;

class PushedFilesCheckTest {

    private static final String FEATURE = "refs/heads/feature/x";
    private static final byte[] ZIP = HexFormat.of().parseHex("504b030400");
    private static final long TEN_SECONDS = Duration.ofSeconds(10).toNanos();

    private final PushReport report = mock(PushReport.class);
    private final InMemoryRepositoryFiles repositoryFiles = new InMemoryRepositoryFiles();
    private final LongSupplier tenSecondsPerRead = () -> repositoryFiles.reads().size() * TEN_SECONDS;

    private PushedFilesCheck check(PushLimits limits) {
        var policy = new FilesPolicy(
                new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of()),
                FileRuleConfig.defaults(),
                limits,
                FailureMode.OPEN);
        return new PushedFilesCheck(
                FileRuleSet.standard(), policy, Set.of(FEATURE), report, repositoryFiles, tenSecondsPerRead);
    }

    private PushedFilesCheck sut() {
        return check(new PushLimits(100, 100, 3600));
    }

    static PushedCommit commit(String id, String refId, int parentCount) {
        return new PushedCommit(id, "short-%s".formatted(id), "feat: x", parentCount, refId, "feature/x");
    }

    private ChangedFile added(String path) {
        return new ChangedFile(path, true, Optional.empty());
    }

    private ChangedFile added(String path, String contentId) {
        return new ChangedFile(path, true, Optional.of(contentId));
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
        repositoryFiles.commit("c1", added(".env"), added("src/App.java"), added("app.log"));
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
                                new RuleViolation("local-files", Level.WARN, "app.log matches \"*.log\"")));
    }

    @Test
    void warningsAreReportedButDoNotReject() {
        // given
        repositoryFiles.commit("c1", added("app.log"));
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
        then(repositoryFiles.reads()).containsExactly("changes c1", "first 8000 bytes c1:tool.bin");
    }

    @Test
    void anIdenticalContentIsReadOncePerPush() {
        // given
        repositoryFiles
                .commit("c1", added("a.txt", "blob1"), added("copy/a.txt", "blob1"), added("b.txt", "blob2"))
                .commit("c2", added("again/a.txt", "blob1"));
        var sut = sut();

        // when
        sut.check(commit("c1", FEATURE, 1));
        sut.check(commit("c2", FEATURE, 1));

        // then
        then(repositoryFiles.reads())
                .containsExactly("changes c1", "first 8000 bytes c1:a.txt", "first 8000 bytes c1:b.txt", "changes c2");
    }

    @Test
    void anIdenticalContentIsReportedUnderEachOfItsPaths() {
        // given
        repositoryFiles
                .commit("c1", added("lib/a.bin", "blob1"), added("lib/b.bin", "blob1"))
                .file("c1", "lib/a.bin", 5, ZIP);
        var c1 = commit("c1", FEATURE, 1);
        var sut = sut();

        // when
        sut.check(c1);
        var verdict = sut.finish();

        // then
        then(verdict.rejectsThePush()).isTrue();
        BDDMockito.then(report)
                .should()
                .violations(
                        c1,
                        List.of(
                                new RuleViolation("binary", Level.ERROR, "lib/a.bin is a binary file, not an image"),
                                new RuleViolation("binary", Level.ERROR, "lib/b.bin is a binary file, not an image")));
        then(repositoryFiles.reads()).containsExactly("changes c1", "first 8000 bytes c1:lib/a.bin");
    }

    @Test
    void aLargeIdenticalContentIsMeasuredOnce() {
        // given
        repositoryFiles
                .commit("c1", added("a.txt", "blob1"), added("b.txt", "blob1"))
                .file("c1", "a.txt", 1_000_000, new byte[8000]);

        // when
        sut().check(commit("c1", FEATURE, 1));

        // then
        then(repositoryFiles.reads()).containsExactly("changes c1", "first 8000 bytes c1:a.txt", "size c1:a.txt");
    }

    @Test
    void filesWithoutAContentIdAreEachRead() {
        // given
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"));

        // when
        sut().check(commit("c1", FEATURE, 1));

        // then
        then(repositoryFiles.reads())
                .containsExactly("changes c1", "first 8000 bytes c1:a.txt", "first 8000 bytes c1:b.txt");
    }

    @Test
    void aModificationIsAtMostAWarning() {
        // given
        repositoryFiles.commit("c1", new ChangedFile(".env", false, Optional.empty()));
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
        var sut = check(new PushLimits(2, 100, 3600));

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
        var sut = check(new PushLimits(1, 100, 3600));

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
        var sut = check(new PushLimits(100, 3, 3600));

        // when
        var first = sut.check(commit("c1", FEATURE, 1));
        var second = sut.check(commit("c2", FEATURE, 1));
        var afterTheLimit = sut.check(commit("c3", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(List.of(first, second, afterTheLimit)).containsExactly(true, false, false);
        then(verdict).isEqualTo(new PushedFilesVerdict(2, true));
        then(repositoryFiles.reads()).containsExactly("changes c1", "first 8000 bytes c1:a.txt", "changes c2");
    }

    @Test
    void theFilesOfACommitStopBeingStreamedAtTheFileLimit() {
        // given
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"), added("c.txt"));
        var sut = check(new PushLimits(100, 1, 3600));

        // when
        sut.check(commit("c1", FEATURE, 1));

        // then
        then(repositoryFiles.offeredFiles()).containsExactly("a.txt", "b.txt");
    }

    @Test
    void aCommitWhoseChangesTheRepositoryTruncatesGoesPastTheLimitsAndItsErrorsStillCount() {
        // given
        repositoryFiles.commit("c1", added(".env")).truncated("c1");
        var sut = check(new PushLimits(100, 5000, 3600));

        // when
        var keepStreaming = sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isFalse();
        then(verdict.limitReached()).isTrue();
        then(verdict.commitsWithErrors()).isEqualTo(1);
    }

    @Test
    void pastTheTimeLimitTheNextCommitIsNotEvenListedAndStreamingStops() {
        // given every read from the repository takes ten seconds
        repositoryFiles
                .commit("c1", added("a.txt"))
                .commit("c2", added("b.txt"))
                .commit("c3", added("c.txt"));
        var sut = check(new PushLimits(100, 100, 20));

        // when
        var first = sut.check(commit("c1", FEATURE, 1));
        var second = sut.check(commit("c2", FEATURE, 1));
        var third = sut.check(commit("c3", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(List.of(first, second, third)).containsExactly(true, false, false);
        then(verdict).isEqualTo(new PushedFilesVerdict(0, true));
        then(repositoryFiles.reads()).containsExactly("changes c1", "first 8000 bytes c1:a.txt");
    }

    @Test
    void errorsFoundBeforeTheTimeLimitStillCount() {
        // given every read from the repository takes ten seconds
        repositoryFiles.commit("c1", added(".env"), added("a.txt"), added("b.txt"));
        var sut = check(new PushLimits(100, 100, 20));

        // when
        sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(verdict).isEqualTo(new PushedFilesVerdict(1, true));
    }

    @Test
    void theFilesOfACommitStopBeingStreamedAtTheTimeLimit() {
        // given every read from the repository takes ten seconds
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"), added("c.txt"), added("d.txt"));
        var sut = check(new PushLimits(100, 100, 30));

        // when
        var keepStreaming = sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isFalse();
        then(verdict.limitReached()).isTrue();
        then(repositoryFiles.offeredFiles()).containsExactly("a.txt", "b.txt", "c.txt");
        then(repositoryFiles.reads())
                .containsExactly("changes c1", "first 8000 bytes c1:a.txt", "first 8000 bytes c1:b.txt");
    }

    @Test
    void justBeforeTheTimeLimitTheCheckGoesOn() {
        // given every read from the repository takes ten seconds
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"));
        var sut = check(new PushLimits(100, 100, 31));

        // when
        var keepStreaming = sut.check(commit("c1", FEATURE, 1));
        var verdict = sut.finish();

        // then
        then(keepStreaming).isTrue();
        then(verdict.limitReached()).isFalse();
    }

    @Test
    void exactlyReachingTheLimitsIsNotGoingPastThem() {
        // given
        repositoryFiles.commit("c1", added("a.txt"), added("b.txt"));
        var sut = check(new PushLimits(1, 2, 3600));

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
