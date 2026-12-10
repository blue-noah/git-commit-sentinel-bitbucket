package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.CommitMessage;
import java.util.Set;

public record PushedCommit(
        String id, String displayId, String message, int parentCount, String refId, String branchName) {

    public String header() {
        return CommitMessage.parse(message).header();
    }

    boolean isCheckedOn(Set<String> checkedRefIds) {
        return checkedRefIds.contains(refId) && parentCount < 2;
    }
}
