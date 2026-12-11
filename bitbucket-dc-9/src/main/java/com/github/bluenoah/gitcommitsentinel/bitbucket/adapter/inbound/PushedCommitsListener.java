package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.hook.repository.CommitAddedDetails;
import com.atlassian.bitbucket.hook.repository.PreRepositoryHookCommitCallback;
import com.atlassian.bitbucket.hook.repository.RepositoryHookResult;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.PusherTerminal;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedCommitsCheck;
import javax.annotation.Nonnull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lives for a single push: Bitbucket streams it the commits the push adds, one at a time, then asks for the result. It
 * hands each commit to {@link PushedCommitsCheck} and turns its verdict into accepting or rejecting the push; an
 * internal failure accepts or rejects it, as the hook settings say.
 */
final class PushedCommitsListener implements PreRepositoryHookCommitCallback {

    private static final Logger log = LoggerFactory.getLogger(PushedCommitsListener.class);

    private static final boolean KEEP_STREAMING = true;
    private static final boolean STOP_STREAMING = false;

    private final PushedCommitsCheck pushedCommitsCheck;
    private final PusherTerminal pusherTerminal;
    private final FailureMode onFailure;
    private final PushTranslation pushTranslation = new PushTranslation();
    private final HookResults hookResults = new HookResults();

    private boolean checkingFailed;

    PushedCommitsListener(PushedCommitsCheck pushedCommitsCheck, PusherTerminal pusherTerminal, FailureMode onFailure) {
        this.pushedCommitsCheck = pushedCommitsCheck;
        this.pusherTerminal = pusherTerminal;
        this.onFailure = onFailure;
    }

    @Override
    public boolean onCommitAdded(@Nonnull CommitAddedDetails added) {
        try {
            pushedCommitsCheck.check(pushTranslation.pushedCommit(added));
            return KEEP_STREAMING;
        } catch (RuntimeException e) {
            log.error(
                    "git-commit-sentinel-bitbucket failed while checking a pushed commit (onFailure: {})",
                    onFailure,
                    e);
            checkingFailed = true;
            return STOP_STREAMING;
        }
    }

    @Nonnull
    @Override
    public RepositoryHookResult getResult() {
        if (checkingFailed) {
            return hookResults.afterInternalError(onFailure, pusherTerminal);
        }
        var verdict = pushedCommitsCheck.finish();
        if (!verdict.rejectsThePush()) {
            return RepositoryHookResult.accepted();
        }
        return RepositoryHookResult.rejected(
                "Commit messages are not Conventional Commits",
                pusherTerminal.rejectionDetails("""
                        %s commit(s) on feature branches have errors (see above). \
                        Reword them (git commit --amend, or git rebase -i) and push again.""".formatted(verdict.commitsWithErrors()), """
                        Write the commit message as <type>(<scope>): <description>, for example "fix: wrong total", \
                        and commit again."""));
    }
}
