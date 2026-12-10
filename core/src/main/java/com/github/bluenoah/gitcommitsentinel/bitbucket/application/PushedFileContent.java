package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileContent;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileHead;
import java.util.OptionalLong;

record PushedFileContent(RepositoryFiles repositoryFiles, String commitId, String path) implements FileContent {

    @Override
    public OptionalLong size() {
        return repositoryFiles.size(commitId, path);
    }

    @Override
    public FileHead head() {
        return FileHead.of(repositoryFiles.firstBytes(commitId, path, FileHead.MAX_BYTES));
    }
}
