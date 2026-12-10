package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import static java.util.function.Predicate.not;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public record PushScope(Pattern branchPattern, Set<String> bypassUsernames) {

    public static final Pattern DEFAULT_BRANCH_PATTERN = Pattern.compile("feature/.+");

    public PushScope {
        bypassUsernames = Set.copyOf(bypassUsernames);
    }

    Optional<Set<String>> checkedRefIds(List<PushedRef> pushedRefs, Optional<String> pusher, PushReport report) {
        var checkedRefIds = pushedRefs.stream()
                .filter(PushedRef::isBranch)
                .filter(not(PushedRef::isDeleted))
                .filter(branch -> branchPattern.matcher(branch.name()).matches())
                .map(PushedRef::id)
                .collect(Collectors.toUnmodifiableSet());
        return Optional.of(checkedRefIds)
                .filter(not(Set::isEmpty))
                .filter(refIds -> isCheckedOtherwiseToldSkipped(pusher, report));
    }

    private boolean isCheckedOtherwiseToldSkipped(Optional<String> pusher, PushReport report) {
        var exemptPusher = pusher.filter(username -> bypassUsernames.stream().anyMatch(username::equalsIgnoreCase));
        exemptPusher.ifPresent(report::checksSkippedFor);
        return exemptPusher.isEmpty();
    }
}
