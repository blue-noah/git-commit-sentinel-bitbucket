package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileContent;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileHead;
import java.util.OptionalLong;

/**
 * A pushed file, read lazily and at most once per read kind. The first bytes are read before the size: a file shorter
 * than {@link FileHead#MAX_BYTES} is whole in them, so its size needs no second read, and most files are that short.
 * Only what the rules need is kept: the head's answers and the size, not the bytes.
 */
final class PushedFileContent implements FileContent {

    private final RepositoryFiles repositoryFiles;
    private final String commitId;
    private final String path;

    private FileHead head;
    private int headLength;
    private OptionalLong size;

    PushedFileContent(RepositoryFiles repositoryFiles, String commitId, String path) {
        this.repositoryFiles = repositoryFiles;
        this.commitId = commitId;
        this.path = path;
    }

    @Override
    public OptionalLong size() {
        if (size == null) {
            readHead();
            size = headLength < FileHead.MAX_BYTES ? OptionalLong.of(headLength) : repositoryFiles.size(commitId, path);
        }
        return size;
    }

    @Override
    public FileHead head() {
        readHead();
        return head;
    }

    private void readHead() {
        if (head == null) {
            var firstBytes = repositoryFiles.firstBytes(commitId, path, FileHead.MAX_BYTES);
            head = FileHead.of(firstBytes);
            headLength = firstBytes.length;
        }
    }
}
