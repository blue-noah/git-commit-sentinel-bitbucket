package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleViolation;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class PushedFilesCheck {

    private final FileRuleSet fileRuleSet;
    private final FilesPolicy policy;
    private final Set<String> checkedRefIds;
    private final CappedReport report;
    private final RepositoryFiles repositoryFiles;

    private int commitsChecked;
    private int filesChecked;
    private int commitsWithErrors;
    private boolean limitReached;

    PushedFilesCheck(
            FileRuleSet fileRuleSet,
            FilesPolicy policy,
            Set<String> checkedRefIds,
            PushReport report,
            RepositoryFiles repositoryFiles) {
        this.fileRuleSet = fileRuleSet;
        this.policy = policy;
        this.checkedRefIds = checkedRefIds;
        this.report = new CappedReport(report);
        this.repositoryFiles = repositoryFiles;
    }

    public boolean check(PushedCommit commit) {
        if (!limitReached && commit.isCheckedOn(checkedRefIds)) {
            checkWithinTheLimits(commit);
        }
        return !limitReached;
    }

    public PushedFilesVerdict finish() {
        report.close();
        return new PushedFilesVerdict(commitsWithErrors, limitReached);
    }

    private void checkWithinTheLimits(PushedCommit commit) {
        if (commitsChecked == policy.limits().maxCommits()) {
            limitReached = true;
            return;
        }
        commitsChecked++;
        var violations = new ArrayList<RuleViolation>();
        var everyFileOffered = repositoryFiles.streamChangedFiles(
                commit.id(), file -> checkedWithinTheLimits(commit, file, violations));
        if (!everyFileOffered) {
            limitReached = true;
        }
        if (violations.isEmpty()) {
            return;
        }
        if (violations.stream().anyMatch(RuleViolation::isError)) {
            commitsWithErrors++;
        }
        report.violations(commit, violations);
    }

    private boolean checkedWithinTheLimits(PushedCommit commit, ChangedFile file, List<RuleViolation> violations) {
        if (filesChecked == policy.limits().maxFiles()) {
            limitReached = true;
            return false;
        }
        filesChecked++;
        fileRuleSet
                .violationOf(
                        file.path(),
                        file.isAddition(),
                        policy.fileRuleConfig(),
                        new PushedFileContent(repositoryFiles, commit.id(), file.path()))
                .ifPresent(violations::add);
        return true;
    }
}
