package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import static com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.PushedCommitsListenerTest.commit;
import static com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.PushedCommitsListenerTest.pushWithTerminal;
import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;
import static org.mockito.BDDMockito.willAnswer;

import com.atlassian.bitbucket.hook.repository.CommitAddedDetails;
import com.atlassian.bitbucket.hook.repository.RepositoryHookResult;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.CheckedSubject;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.PusherTerminal;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.ChangedFile;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.CheckPushedFiles;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FilesPolicy;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushLimits;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushScope;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedRef;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.RepositoryFiles;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import java.io.StringWriter;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class PushedFilesListenerTest {

    private static final String FEATURE = "refs/heads/feature/x";

    private final StringWriter terminalOutput = new StringWriter();
    private final RepositoryFiles repositoryFiles = mock(RepositoryFiles.class);

    private PushedFilesListener listener(PushLimits limits, FailureMode onFailure) {
        var pusherTerminal = PusherTerminal.of(pushWithTerminal(terminalOutput), CheckedSubject.FILES);
        var policy = new FilesPolicy(
                new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of()),
                FileRuleConfig.defaults(),
                limits,
                onFailure);
        var pushedFilesCheck = new CheckPushedFiles(FileRuleSet.standard())
                .start(
                        List.of(new PushedRef(FEATURE, "feature/x", true, false)),
                        Optional.empty(),
                        policy,
                        pusherTerminal,
                        repositoryFiles)
                .orElseThrow();
        return new PushedFilesListener(pushedFilesCheck, pusherTerminal, policy);
    }

    private PushedFilesListener listener() {
        return listener(new PushLimits(500, 5000, 30), FailureMode.OPEN);
    }

    private void givenEveryCommitAdds(String... paths) {
        given(repositoryFiles.size(any(), any())).willReturn(OptionalLong.of(1));
        given(repositoryFiles.firstBytes(any(), any(), anyInt())).willReturn(new byte[] {'a'});
        willAnswer(invocation -> {
                    Predicate<ChangedFile> keepStreaming = invocation.getArgument(1);
                    for (var path : paths) {
                        if (!keepStreaming.test(new ChangedFile(path, true, Optional.empty()))) {
                            return true;
                        }
                    }
                    return true;
                })
                .given(repositoryFiles)
                .streamChangedFiles(any(), any());
    }

    private CommitAddedDetails broken() {
        var broken = mock(CommitAddedDetails.class);
        given(broken.getCommit()).willThrow(new IllegalStateException("boom"));
        return broken;
    }

    @Test
    void aCommitWithAllowedFilesIsAccepted() {
        // given
        givenEveryCommitAdds("src/App.java");
        var sut = listener();

        // when
        var keepStreaming = sut.onCommitAdded(commit(FEATURE, "feat: x", 1));
        var result = sut.getResult();

        // then
        then(keepStreaming).isTrue();
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        then(terminalOutput.toString()).isEmpty();
    }

    @Test
    void aForbiddenFileRejectsThePushAndTellsHowToRemoveItFromTheHistory() {
        // given
        givenEveryCommitAdds(".env");
        var sut = listener();

        // when
        sut.onCommitAdded(commit(FEATURE, "feat: x", 1));
        var result = sut.getResult();

        // then
        then(result).matches(RepositoryHookResult::isRejected, "rejected");
        then(result.getVetoes().get(0).getSummaryMessage()).isEqualTo("Files that must not reach the repository");
        then(result.getVetoes().get(0).getDetailedMessage()).isEqualTo("""
                1 commit(s) on checked branches add files that are not allowed (see above). Remove them from the \
                history, not just from the last commit: for example squash the commit that deletes a file into the \
                one that adds it (git rebase -i), then push again. Large and binary files belong in Git LFS.""");
        then(terminalOutput.toString())
                .contains("abc1234 on feature/x: \"feat: x\"", "error: [secrets] .env matches \".env\"");
    }

    @Test
    void goingPastTheLimitsAcceptsThePushWithAWarningWhenTheHookFailsOpen() {
        // given
        givenEveryCommitAdds("src/App.java");
        var sut = listener(new PushLimits(1, 5000, 30), FailureMode.OPEN);
        sut.onCommitAdded(commit(FEATURE, "feat: x", 1));

        // when
        var keepStreaming = sut.onCommitAdded(commit(FEATURE, "feat: y", 1));
        var result = sut.getResult();

        // then
        then(keepStreaming).isFalse();
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        then(terminalOutput.toString()).contains("warning: files were not all checked", "the push is accepted");
    }

    @Test
    void goingPastTheLimitsRejectsThePushWhenTheHookFailsClosed() {
        // given
        givenEveryCommitAdds("src/App.java");
        var sut = listener(new PushLimits(1, 5000, 30), FailureMode.CLOSED);
        sut.onCommitAdded(commit(FEATURE, "feat: x", 1));
        sut.onCommitAdded(commit(FEATURE, "feat: y", 1));

        // when
        var result = sut.getResult();

        // then
        then(result).matches(RepositoryHookResult::isRejected, "rejected");
        then(result.getVetoes().get(0).getSummaryMessage()).isEqualTo("Push too large to check");
        then(result.getVetoes().get(0).getDetailedMessage()).isEqualTo("""
                The push goes past what git-commit-sentinel-bitbucket checks (1 commits, 5000 files, \
                30 seconds), or a commit changes more files than Bitbucket lists. Push it in smaller parts, or \
                ask your Bitbucket administrator.""");
    }

    @Test
    void errorsFoundBeforeTheLimitsStillRejectAndTheLimitIsShownToo() {
        // given
        givenEveryCommitAdds(".env");
        var sut = listener(new PushLimits(1, 5000, 30), FailureMode.OPEN);
        sut.onCommitAdded(commit(FEATURE, "feat: x", 1));
        sut.onCommitAdded(commit(FEATURE, "feat: y", 1));

        // when
        var result = sut.getResult();

        // then
        then(result.getVetoes().get(0).getSummaryMessage()).isEqualTo("Files that must not reach the repository");
        then(terminalOutput.toString()).contains("files were not all checked");
    }

    @Test
    void anUnexpectedFailureStopsStreamingAndAcceptsThePushWhenTheHookFailsOpen() {
        // given
        var sut = listener();

        // when
        var keepStreaming = sut.onCommitAdded(broken());
        var result = sut.getResult();

        // then
        then(keepStreaming).isFalse();
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        then(terminalOutput.toString()).contains("warning: files were not checked because of an internal error");
    }

    @Test
    void anUnexpectedFailureRejectsThePushWhenTheHookFailsClosed() {
        // given
        var sut = listener(new PushLimits(500, 5000, 30), FailureMode.CLOSED);

        // when
        sut.onCommitAdded(broken());
        var result = sut.getResult();

        // then
        then(result).matches(RepositoryHookResult::isRejected, "rejected");
        then(result.getVetoes().get(0).getSummaryMessage()).isEqualTo("Push not checked");
    }
}
