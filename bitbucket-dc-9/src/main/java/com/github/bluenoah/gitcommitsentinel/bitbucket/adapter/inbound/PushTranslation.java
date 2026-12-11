package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.auth.AuthenticationContext;
import com.atlassian.bitbucket.hook.repository.CommitAddedDetails;
import com.atlassian.bitbucket.hook.repository.RepositoryHookRequest;
import com.atlassian.bitbucket.hook.repository.RepositoryHookTrigger;
import com.atlassian.bitbucket.hook.repository.StandardRepositoryHookTrigger;
import com.atlassian.bitbucket.repository.RefChange;
import com.atlassian.bitbucket.repository.RefChangeType;
import com.atlassian.bitbucket.repository.StandardRefType;
import com.atlassian.bitbucket.user.ApplicationUser;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedCommit;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushedRef;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class PushTranslation {

    private static final Set<RepositoryHookTrigger> CHECKED_TRIGGERS =
            Set.of(StandardRepositoryHookTrigger.REPO_PUSH, StandardRepositoryHookTrigger.FILE_EDIT);

    boolean isChecked(RepositoryHookRequest push) {
        return CHECKED_TRIGGERS.contains(push.getTrigger());
    }

    List<PushedRef> pushedRefs(RepositoryHookRequest push) {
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

    String repositoryName(RepositoryHookRequest push) {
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
