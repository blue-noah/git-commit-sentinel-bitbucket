package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import com.atlassian.bitbucket.hook.ScmHookDetails;
import com.atlassian.bitbucket.hook.repository.RepositoryHookRequest;
import com.atlassian.bitbucket.hook.repository.StandardRepositoryHookTrigger;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.text.ControlCharacters;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushLimits;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushReport;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedCommit;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleViolation;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.util.List;
import java.util.Optional;

/**
 * The {@link PushReport} that writes to the terminal of the developer who is pushing: git shows each line with a
 * {@code remote:} prefix. Every line goes through {@link ControlCharacters} and is flushed at once, so it is shown
 * while the push is still being checked. A push without a terminal behind it gets one that writes nowhere. A commit
 * made in Bitbucket's web editor has no terminal either: its lines are kept, and shown in the rejection instead.
 */
public final class PusherTerminal implements PushReport {

    private static final String LINE_PREFIX = "git-commit-sentinel-bitbucket: ";

    private final PrintWriter writer;
    private final CheckedSubject subject;
    private final Optional<StringWriter> webEditLines;
    private final ControlCharacters controlCharacters = new ControlCharacters();

    PusherTerminal(PrintWriter writer, CheckedSubject subject) {
        this(writer, subject, Optional.empty());
    }

    private PusherTerminal(PrintWriter writer, CheckedSubject subject, Optional<StringWriter> webEditLines) {
        this.writer = writer;
        this.subject = subject;
        this.webEditLines = webEditLines;
    }

    public static PusherTerminal of(RepositoryHookRequest push, CheckedSubject subject) {
        if (push.getTrigger() == StandardRepositoryHookTrigger.FILE_EDIT) {
            var lines = new StringWriter();
            return new PusherTerminal(new PrintWriter(lines), subject, Optional.of(lines));
        }
        return new PusherTerminal(
                push.getScmHookDetails().map(ScmHookDetails::out).orElseGet(() -> new PrintWriter(Writer.nullWriter())),
                subject);
    }

    /**
     * The details of a rejection: for a git push, those given, the findings being already in the terminal; for a commit
     * made in the web editor, its findings, then the advice given for it.
     */
    public String rejectionDetails(String forAGitPush, String forAWebEdit) {
        return webEditLines
                .map(lines -> "%s%n%s".formatted(lines.toString().strip(), forAWebEdit))
                .orElse(forAGitPush);
    }

    @Override
    public void violations(PushedCommit commit, List<RuleViolation> violations) {
        line("%s on %s: \"%s\"".formatted(commit.displayId(), commit.branchName(), commit.header()));
        violations.forEach(violation -> line("  %s: [%s] %s"
                .formatted(violation.isError() ? "error" : "warning", violation.ruleName(), violation.message())));
    }

    @Override
    public void commitsWithViolationsNotShown(int count) {
        line("... and %s more commit(s) with findings, not shown".formatted(count));
    }

    @Override
    public void checksSkippedFor(String exemptPusher) {
        line("%s skipped for %s (bypass)".formatted(subject.checks(), exemptPusher));
    }

    public void internalError(FailureMode onFailure) {
        line("""
                %s: %s were not checked because of an internal error; the push is %s. \
                Please tell your Bitbucket administrator.""".formatted(severity(onFailure), subject.checked(), outcome(onFailure)));
    }

    public void limitReached(PushLimits limits, FailureMode onFailure) {
        line("""
                %s: %s were not all checked: the push goes past the limits of the check (%s commits, %s files, \
                %s seconds), or a commit changes more files than Bitbucket lists; the push is %s.""".formatted(
                        severity(onFailure),
                        subject.checked(),
                        limits.maxCommits(),
                        limits.maxFiles(),
                        limits.maxSeconds(),
                        outcome(onFailure)));
    }

    private String severity(FailureMode onFailure) {
        return onFailure == FailureMode.OPEN ? "warning" : "error";
    }

    private String outcome(FailureMode onFailure) {
        return onFailure == FailureMode.OPEN ? "accepted" : "rejected";
    }

    private void line(String line) {
        var prefix = webEditLines.isPresent() ? "" : LINE_PREFIX;
        writer.println(controlCharacters.neutralized("%s%s".formatted(prefix, line)));
        writer.flush();
    }
}
