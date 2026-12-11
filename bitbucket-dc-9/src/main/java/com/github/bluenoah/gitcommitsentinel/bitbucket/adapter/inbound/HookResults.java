package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.hook.repository.RepositoryHookResult;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.PusherTerminal;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushLimits;

final class HookResults {

    RepositoryHookResult afterInternalError(FailureMode onFailure, PusherTerminal pusherTerminal) {
        pusherTerminal.internalError(onFailure);
        return onFailure == FailureMode.OPEN
                ? RepositoryHookResult.accepted()
                : RepositoryHookResult.rejected("Push not checked", """
                        git-commit-sentinel-bitbucket could not check this push because of an internal error. \
                        Please tell your Bitbucket administrator.""");
    }

    RepositoryHookResult afterLimitReached(PushLimits limits, FailureMode onFailure, PusherTerminal pusherTerminal) {
        pusherTerminal.limitReached(limits, onFailure);
        return onFailure == FailureMode.OPEN
                ? RepositoryHookResult.accepted()
                : RepositoryHookResult.rejected("Push too large to check", """
                        The push goes past what git-commit-sentinel-bitbucket checks (%s commits, %s files, \
                        %s seconds), or a commit changes more files than Bitbucket lists. Push it in smaller parts, or \
                        ask your Bitbucket administrator.""".formatted(
                                limits.maxCommits(), limits.maxFiles(), limits.maxSeconds()));
    }
}
