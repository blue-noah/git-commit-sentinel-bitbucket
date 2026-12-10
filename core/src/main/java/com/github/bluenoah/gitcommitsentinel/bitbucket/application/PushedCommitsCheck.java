package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleSet;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleViolation;
import java.util.Set;

public final class PushedCommitsCheck {

    private final RuleSet ruleSet;
    private final RuleConfig ruleConfig;
    private final Set<String> checkedRefIds;
    private final CappedReport report;

    private int commitsWithErrors;

    PushedCommitsCheck(RuleSet ruleSet, RuleConfig ruleConfig, Set<String> checkedRefIds, PushReport report) {
        this.ruleSet = ruleSet;
        this.ruleConfig = ruleConfig;
        this.checkedRefIds = checkedRefIds;
        this.report = new CappedReport(report);
    }

    public void check(PushedCommit commit) {
        if (!commit.isCheckedOn(checkedRefIds)) {
            return;
        }
        var violations = ruleSet.violationsOf(commit.message(), ruleConfig);
        if (violations.isEmpty()) {
            return;
        }
        if (violations.stream().anyMatch(RuleViolation::isError)) {
            commitsWithErrors++;
        }
        report.violations(commit, violations);
    }

    public PushVerdict finish() {
        report.close();
        return new PushVerdict(commitsWithErrors);
    }
}
