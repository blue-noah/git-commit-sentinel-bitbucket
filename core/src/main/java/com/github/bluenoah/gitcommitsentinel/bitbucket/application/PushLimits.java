package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

public record PushLimits(int maxCommits, int maxFiles) {

    public static final int DEFAULT_MAX_COMMITS = 500;
    public static final int DEFAULT_MAX_FILES = 5000;
}
