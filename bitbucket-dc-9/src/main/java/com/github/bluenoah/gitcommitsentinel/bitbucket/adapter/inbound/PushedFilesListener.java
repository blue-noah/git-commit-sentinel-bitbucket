package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.hook.repository.CommitAddedDetails;
import com.atlassian.bitbucket.hook.repository.PreRepositoryHookCommitCallback;
import com.atlassian.bitbucket.hook.repository.RepositoryHookResult;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.PusherTerminal;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FilesPolicy;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedFilesCheck;
import javax.annotation.Nonnull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lives for a single push: Bitbucket streams it the commits the push adds, one at a time, then asks for the result. It
 * hands each commit to {@link PushedFilesCheck}, which reads the files the commit changes, and turns its verdict into
 * accepting or rejecting the push. Going past the limits, or an internal failure, accepts or rejects it, as the hook
 * settings say.
 */
final class PushedFilesListener implements PreRepositoryHookCommitCallback {

    private static final Logger log = LoggerFactory.getLogger(PushedFilesListener.class);

    private static final boolean STOP_STREAMING = false;

    private final PushedFilesCheck pushedFilesCheck;
    private final PusherTerminal pusherTerminal;
    private final FilesPolicy policy;
    private final PushTranslation pushTranslation = new PushTranslation();
    private final HookResults hookResults = new HookResults();

    private boolean checkingFailed;

    PushedFilesListener(PushedFilesCheck pushedFilesCheck, PusherTerminal pusherTerminal, FilesPolicy policy) {
        this.pushedFilesCheck = pushedFilesCheck;
        this.pusherTerminal = pusherTerminal;
        this.policy = policy;
    }

    @Override
    public boolean onCommitAdded(@Nonnull CommitAddedDetails added) {
        try {
            return pushedFilesCheck.check(pushTranslation.pushedCommit(added));
        } catch (RuntimeException e) {
            log.error(
                    "git-commit-sentinel-bitbucket failed while checking the files of a pushed commit (onFailure: {})",
                    policy.onFailure(),
                    e);
            checkingFailed = true;
            return STOP_STREAMING;
        }
    }

    @Nonnull
    @Override
    public RepositoryHookResult getResult() {
        if (checkingFailed) {
            return hookResults.afterInternalError(policy.onFailure(), pusherTerminal);
        }
        var verdict = pushedFilesCheck.finish();
        var afterTheLimits = verdict.limitReached()
                ? hookResults.afterLimitReached(policy.limits(), policy.onFailure(), pusherTerminal)
                : RepositoryHookResult.accepted();
        if (!verdict.rejectsThePush()) {
            return afterTheLimits;
        }
        return RepositoryHookResult.rejected(
                "Files that must not reach the repository",
                pusherTerminal.rejectionDetails("""
                        %s commit(s) on checked branches add files that are not allowed (see above). Remove them from \
                        the history, not just from the last commit: for example squash the commit that deletes a file \
                        into the one that adds it (git rebase -i), then push again. Large and binary files belong in \
                        Git LFS.""".formatted(verdict.commitsWithErrors()), """
                        The file was not saved. Secrets belong in a secrets manager, packages and images in an \
                        artifact repository, large files in Git LFS."""));
    }
}
