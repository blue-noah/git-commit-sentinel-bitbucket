package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import java.util.OptionalLong;
import java.util.function.Predicate;

public interface RepositoryFiles {

    /**
     * Offers the files a commit changes, one at a time, until {@code keepStreaming} says to stop.
     *
     * @return {@code false} if the repository left some of them out, as it does past the changes it shows per commit
     */
    boolean streamChangedFiles(String commitId, Predicate<ChangedFile> keepStreaming);

    OptionalLong size(String commitId, String path);

    byte[] firstBytes(String commitId, String path, int count);
}
