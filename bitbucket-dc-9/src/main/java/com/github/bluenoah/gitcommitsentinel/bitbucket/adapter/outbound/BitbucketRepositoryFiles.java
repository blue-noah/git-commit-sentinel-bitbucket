package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import com.atlassian.bitbucket.commit.CommitService;
import com.atlassian.bitbucket.content.ChangesRequest;
import com.atlassian.bitbucket.content.ContentService;
import com.atlassian.bitbucket.repository.Repository;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.ChangedFile;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.RepositoryFiles;
import java.util.OptionalLong;
import java.util.function.Predicate;

/**
 * The {@link RepositoryFiles} of the repository a push goes to, read through Bitbucket's own services while the push is
 * checked. A file's first bytes are read by stopping the stream once there are enough of them.
 */
public final class BitbucketRepositoryFiles implements RepositoryFiles {

    private final CommitService commitService;
    private final ContentService contentService;
    private final Repository repository;

    public BitbucketRepositoryFiles(CommitService commitService, ContentService contentService, Repository repository) {
        this.commitService = commitService;
        this.contentService = contentService;
        this.repository = repository;
    }

    @Override
    public boolean streamChangedFiles(String commitId, Predicate<ChangedFile> keepStreaming) {
        var changes = new ChangesStream(keepStreaming);
        commitService.streamChanges(
                new ChangesRequest.Builder(repository, commitId)
                        .withComments(false)
                        .build(),
                changes);
        return !changes.isTruncated();
    }

    @Override
    public OptionalLong size(String commitId, String path) {
        return contentService.getSize(repository, commitId, path);
    }

    @Override
    public byte[] firstBytes(String commitId, String path, int count) {
        try (var firstBytes = new FirstBytes(count)) {
            try {
                contentService.streamFile(repository, commitId, path, contentType -> firstBytes);
            } catch (RuntimeException streamStopped) {
                if (!firstBytes.isFull()) {
                    throw streamStopped;
                }
            }
            return firstBytes.bytes();
        }
    }
}
