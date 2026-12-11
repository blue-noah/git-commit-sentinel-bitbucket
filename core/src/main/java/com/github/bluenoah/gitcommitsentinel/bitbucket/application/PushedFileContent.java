package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileContent;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileHead;
import java.util.OptionalLong;

/**
 * A pushed file, read lazily and at most once per read kind. The first bytes are read before the size: a file shorter
 * than {@link FileHead#MAX_BYTES} is whole in them, so its size needs no second read, and most files are that short.
 */
final class PushedFileContent implements FileContent {

    private final RepositoryFiles repositoryFiles;
    private final String commitId;
    private final String path;

    private byte[] firstBytes;

    PushedFileContent(RepositoryFiles repositoryFiles, String commitId, String path) {
        this.repositoryFiles = repositoryFiles;
        this.commitId = commitId;
        this.path = path;
    }

    @Override
    public OptionalLong size() {
        var bytes = firstBytes();
        return bytes.length < FileHead.MAX_BYTES ? OptionalLong.of(bytes.length) : repositoryFiles.size(commitId, path);
    }

    @Override
    public FileHead head() {
        return FileHead.of(firstBytes());
    }

    private byte[] firstBytes() {
        if (firstBytes == null) {
            firstBytes = repositoryFiles.firstBytes(commitId, path, FileHead.MAX_BYTES);
        }
        return firstBytes;
    }
}
