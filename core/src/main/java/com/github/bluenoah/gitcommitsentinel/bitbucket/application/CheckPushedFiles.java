package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import java.util.List;
import java.util.Optional;

public final class CheckPushedFiles {

    private final FileRuleSet fileRuleSet;

    public CheckPushedFiles(FileRuleSet fileRuleSet) {
        this.fileRuleSet = fileRuleSet;
    }

    public Optional<PushedFilesCheck> start(
            List<PushedRef> pushedRefs,
            Optional<String> pusher,
            FilesPolicy policy,
            PushReport report,
            RepositoryFiles repositoryFiles) {
        return policy.scope()
                .checkedRefIds(pushedRefs, pusher, report)
                .map(refIds ->
                        new PushedFilesCheck(fileRuleSet, policy, refIds, report, repositoryFiles, System::nanoTime));
    }
}
