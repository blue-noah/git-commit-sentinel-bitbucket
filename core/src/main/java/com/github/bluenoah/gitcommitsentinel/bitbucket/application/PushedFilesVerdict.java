package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

public record PushedFilesVerdict(int commitsWithErrors, boolean limitReached) {

    public boolean rejectsThePush() {
        return commitsWithErrors > 0;
    }
}
