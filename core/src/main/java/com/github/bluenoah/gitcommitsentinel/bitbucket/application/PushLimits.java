package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

/**
 * How much of a push the files hook checks: past any of these, the rest is left unchecked and counts as a failure.
 * {@code maxSeconds} bounds the time the check holds one of Bitbucket's git operations, whatever each read costs.
 */
public record PushLimits(int maxCommits, int maxFiles, int maxSeconds) {

    public static final int DEFAULT_MAX_COMMITS = 500;
    public static final int DEFAULT_MAX_FILES = 5000;
    public static final int DEFAULT_MAX_SECONDS = 30;
}
