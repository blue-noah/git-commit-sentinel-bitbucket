package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleSet;
import java.util.List;
import java.util.Optional;

public final class CheckPush {

    private final RuleSet ruleSet;

    public CheckPush(RuleSet ruleSet) {
        this.ruleSet = ruleSet;
    }

    public Optional<PushedCommitsCheck> start(
            List<PushedRef> pushedRefs, Optional<String> pusher, PushPolicy policy, PushReport report) {
        return policy.scope()
                .checkedRefIds(pushedRefs, pusher, report)
                .map(refIds -> new PushedCommitsCheck(ruleSet, policy.ruleConfig(), refIds, report));
    }
}
