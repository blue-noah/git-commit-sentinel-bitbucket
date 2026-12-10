package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.auth.AuthenticationContext;
import com.atlassian.bitbucket.hook.repository.CommitAddedDetails;
import com.atlassian.bitbucket.hook.repository.RepositoryPushHookRequest;
import com.atlassian.bitbucket.hook.repository.StandardRepositoryHookTrigger;
import com.atlassian.bitbucket.repository.RefChange;
import com.atlassian.bitbucket.repository.RefChangeType;
import com.atlassian.bitbucket.repository.StandardRefType;
import com.atlassian.bitbucket.user.ApplicationUser;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedCommit;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedRef;
import java.util.List;
import java.util.Optional;

final class PushTranslation {

    boolean isGitPush(RepositoryPushHookRequest push) {
        return push.getTrigger() == StandardRepositoryHookTrigger.REPO_PUSH;
    }

    List<PushedRef> pushedRefs(RepositoryPushHookRequest push) {
        return push.getRefChanges().stream().map(this::pushedRef).toList();
    }

    Optional<String> pusherName(AuthenticationContext authenticationContext) {
        return Optional.ofNullable(authenticationContext.getCurrentUser()).map(ApplicationUser::getName);
    }

    PushedCommit pushedCommit(CommitAddedDetails added) {
        var commit = added.getCommit();
        var ref = added.getRef();
        return new PushedCommit(
                commit.getId(),
                commit.getDisplayId(),
                commit.getMessage(),
                commit.getParents().size(),
                ref.getId(),
                ref.getDisplayId());
    }

    String repositoryName(RepositoryPushHookRequest push) {
        return "%s/%s"
                .formatted(
                        push.getRepository().getProject().getKey(),
                        push.getRepository().getSlug());
    }

    private PushedRef pushedRef(RefChange change) {
        var ref = change.getRef();
        return new PushedRef(
                ref.getId(),
                ref.getDisplayId(),
                ref.getType() == StandardRefType.BRANCH,
                change.getType() == RefChangeType.DELETE);
    }
}
