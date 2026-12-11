package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import java.util.HashMap;
import java.util.Map;

/**
 * The contents of one push, by content id: a content that several files share (a copy, the same file in several
 * commits) is read once. A file without a content id is read on its own. Lives as long as the push's check.
 */
final class PushedContents {

    private final RepositoryFiles repositoryFiles;
    private final Map<String, PushedFileContent> byContentId = new HashMap<>();

    PushedContents(RepositoryFiles repositoryFiles) {
        this.repositoryFiles = repositoryFiles;
    }

    PushedFileContent of(String commitId, ChangedFile file) {
        return file.contentId()
                .map(contentId -> byContentId.computeIfAbsent(
                        contentId, unread -> new PushedFileContent(repositoryFiles, commitId, file.path())))
                .orElseGet(() -> new PushedFileContent(repositoryFiles, commitId, file.path()));
    }
}
