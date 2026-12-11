package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenNoException;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;

import com.atlassian.bitbucket.hook.ScmHookDetails;
import com.atlassian.bitbucket.hook.repository.RepositoryPushHookRequest;
import com.atlassian.bitbucket.hook.repository.StandardRepositoryHookTrigger;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushLimits;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedCommit;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.Level;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleViolation;
import java.io.BufferedWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PusherTerminalTest {

    private static final List<RuleViolation> TYPE_ERROR =
            List.of(new RuleViolation("type", Level.ERROR, "type \"wip\" is not in the allowed list"));

    private final StringWriter terminalOutput = new StringWriter();
    private final PusherTerminal sut =
            new PusherTerminal(new PrintWriter(terminalOutput), CheckedSubject.COMMIT_MESSAGES);

    private PushedCommit commit(String branchName, String message) {
        return new PushedCommit("abc1234def", "abc1234", message, 1, "refs/heads/%s".formatted(branchName), branchName);
    }

    private RepositoryPushHookRequest pushWithTerminal(StringWriter terminalOutput) {
        var push = mock(RepositoryPushHookRequest.class);
        var scm = mock(ScmHookDetails.class);
        given(scm.out()).willReturn(new PrintWriter(terminalOutput));
        given(push.getScmHookDetails()).willReturn(Optional.of(scm));
        return push;
    }

    @Test
    void eachViolationIsPrintedUnderItsCommitWithItsLevel() {
        // given
        var violations = List.of(
                new RuleViolation("type", Level.ERROR, "bad type"),
                new RuleViolation("description-period", Level.WARN, "ends with a period"));

        // when
        sut.violations(commit("feature/x", "wip: stuff."), violations);

        // then
        then(terminalOutput.toString()).isEqualTo("""
                        git-commit-sentinel-bitbucket: abc1234 on feature/x: "wip: stuff."
                        git-commit-sentinel-bitbucket:   error: [type] bad type
                        git-commit-sentinel-bitbucket:   warning: [description-period] ends with a period
                        """.replace("\n", System.lineSeparator()));
    }

    @Test
    void onlyTheHeaderOfEachCommitIsPrinted() {
        // when
        sut.violations(commit("feature/x", "wip: stuff\n\nsecret body line"), TYPE_ERROR);

        // then
        then(terminalOutput.toString())
                .contains(": \"wip: stuff\"%n".formatted())
                .doesNotContain("secret body line");
    }

    @Test
    void windowsLineEndingsDoNotLeakIntoTheHeader() {
        // when
        sut.violations(commit("feature/x", "wip: stuff\r\n\r\nbody"), TYPE_ERROR);

        // then
        then(terminalOutput.toString()).contains(": \"wip: stuff\"%n".formatted());
    }

    @Test
    void theCommitLineShowsTheSameWholeHeaderTheRulesSee() {
        // when
        sut.violations(commit("feature/x", "wip OK\rhidden part\n\nbody"), TYPE_ERROR);

        // then
        then(terminalOutput.toString()).contains(": \"wip OK\\u{d}hidden part\"%n".formatted());
    }

    @Test
    void controlCharactersInTheHeaderNeverReachTheTerminalRaw() {
        // when
        sut.violations(commit("feature/x", "wip: \u001b[2Jcleared"), TYPE_ERROR);

        // then
        then(terminalOutput.toString()).contains(": \"wip: \\u{1b}[2Jcleared\"").doesNotContain("\u001b");
    }

    @Test
    void bidirectionalCharactersInTheBranchNameAreNeutralized() {
        // when
        sut.violations(commit("feature/\u202Egnp", "wip: stuff"), TYPE_ERROR);

        // then
        then(terminalOutput.toString()).contains(" on feature/\\u{202e}gnp: ").doesNotContain("\u202E");
    }

    @Test
    void theCountOfCommitsNotShownIsPrinted() {
        // when
        sut.commitsWithViolationsNotShown(5);

        // then
        then(terminalOutput.toString()).contains("... and 5 more commit(s) with findings, not shown");
    }

    @Test
    void anExemptPusherIsToldTheChecksWereSkipped() {
        // when
        sut.checksSkippedFor("Alice");

        // then
        then(terminalOutput.toString()).contains("commit message checks skipped for Alice (bypass)");
    }

    @Test
    void anInternalErrorFailingOpenIsAWarningThatThePushIsAccepted() {
        // when
        sut.internalError(FailureMode.OPEN);

        // then
        then(terminalOutput.toString()).isEqualTo("""
                        git-commit-sentinel-bitbucket: warning: commit messages were not checked because of an \
                        internal error; the push is accepted. Please tell your Bitbucket administrator.
                        """.replace("\n", System.lineSeparator()));
    }

    @Test
    void anInternalErrorFailingClosedIsAnErrorThatThePushIsRejected() {
        // given
        var sut = new PusherTerminal(new PrintWriter(terminalOutput), CheckedSubject.FILES);

        // when
        sut.internalError(FailureMode.CLOSED);

        // then
        then(terminalOutput.toString())
                .contains("error: files were not checked because of an internal error; the push is rejected.");
    }

    @Test
    void goingPastTheLimitsFailingOpenIsAWarningThatThePushIsAccepted() {
        // given
        var sut = new PusherTerminal(new PrintWriter(terminalOutput), CheckedSubject.FILES);

        // when
        sut.limitReached(new PushLimits(500, 5000, 30), FailureMode.OPEN);

        // then
        then(terminalOutput.toString()).contains("""
                        git-commit-sentinel-bitbucket: warning: files were not all checked: the push goes past the \
                        limits of the check (500 commits, 5000 files, 30 seconds), or a commit changes more files than \
                        Bitbucket lists; the push is accepted.""");
    }

    @Test
    void goingPastTheLimitsFailingClosedIsAnErrorThatThePushIsRejected() {
        // given
        var sut = new PusherTerminal(new PrintWriter(terminalOutput), CheckedSubject.FILES);

        // when
        sut.limitReached(new PushLimits(1, 2, 3), FailureMode.CLOSED);

        // then
        then(terminalOutput.toString()).contains("""
                        error: files were not all checked: the push goes past the limits of the check (1 commits, \
                        2 files, 3 seconds), or a commit changes more files than Bitbucket lists; the push is \
                        rejected.""");
    }

    @Test
    void everyLineIsFlushedAsSoonAsItIsPrinted() {
        // given
        var sink = new StringWriter();
        var sut = new PusherTerminal(new PrintWriter(new BufferedWriter(sink)), CheckedSubject.COMMIT_MESSAGES);

        // when
        sut.violations(commit("feature/x", "wip: stuff"), TYPE_ERROR);
        sut.commitsWithViolationsNotShown(1);

        // then
        then(sink.toString()).contains("error: [type]", "... and 1 more");
    }

    @Test
    void ofAPushWritesToItsTerminal() {
        // given
        var sut = PusherTerminal.of(pushWithTerminal(terminalOutput), CheckedSubject.FILES);

        // when
        sut.checksSkippedFor("Alice");

        // then
        then(terminalOutput.toString()).contains("file checks skipped for Alice (bypass)");
    }

    @Test
    void ofAWebEditKeepsItsLinesForTheRejectionAndWritesToNoTerminal() {
        // given
        var webEdit = pushWithTerminal(terminalOutput);
        given(webEdit.getTrigger()).willReturn(StandardRepositoryHookTrigger.FILE_EDIT);
        var sut = PusherTerminal.of(webEdit, CheckedSubject.COMMIT_MESSAGES);
        sut.violations(commit("feature/x", "wip: stuff"), TYPE_ERROR);

        // when
        var details = sut.rejectionDetails("Push again.", "Save again.");

        // then
        then(details).isEqualTo("""
                abc1234 on feature/x: "wip: stuff"
                  error: [type] type "wip" is not in the allowed list
                Save again.""");
        then(terminalOutput.toString()).isEmpty();
    }

    @Test
    void ofAGitPushTheRejectionPointsToTheLinesAlreadyPrinted() {
        // given
        var push = pushWithTerminal(terminalOutput);
        given(push.getTrigger()).willReturn(StandardRepositoryHookTrigger.REPO_PUSH);
        var sut = PusherTerminal.of(push, CheckedSubject.COMMIT_MESSAGES);
        sut.violations(commit("feature/x", "wip: stuff"), TYPE_ERROR);

        // when
        var details = sut.rejectionDetails("Push again.", "Save again.");

        // then
        then(details).isEqualTo("Push again.");
        then(terminalOutput.toString()).contains("error: [type]");
    }

    @Test
    void ofAPushWithoutATerminalWritesNowhere() {
        // given
        var push = mock(RepositoryPushHookRequest.class);
        given(push.getScmHookDetails()).willReturn(Optional.empty());
        var sut = PusherTerminal.of(push, CheckedSubject.FILES);

        // when / then
        thenNoException().isThrownBy(() -> sut.internalError(FailureMode.OPEN));
    }
}
