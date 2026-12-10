package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Predicate;

final class InMemoryRepositoryFiles implements RepositoryFiles {

    private final Map<String, List<ChangedFile>> changedFilesByCommit = new HashMap<>();
    private final Map<String, Long> sizes = new HashMap<>();
    private final Map<String, byte[]> contents = new HashMap<>();
    private final List<String> reads = new ArrayList<>();
    private final List<String> offeredFiles = new ArrayList<>();
    private final Set<String> truncatedCommits = new HashSet<>();

    InMemoryRepositoryFiles commit(String commitId, ChangedFile... files) {
        changedFilesByCommit.put(commitId, List.of(files));
        return this;
    }

    InMemoryRepositoryFiles truncated(String commitId) {
        truncatedCommits.add(commitId);
        return this;
    }

    InMemoryRepositoryFiles file(String commitId, String path, long size, byte[] content) {
        sizes.put("%s:%s".formatted(commitId, path), size);
        contents.put("%s:%s".formatted(commitId, path), content);
        return this;
    }

    List<String> reads() {
        return List.copyOf(reads);
    }

    List<String> offeredFiles() {
        return List.copyOf(offeredFiles);
    }

    @Override
    public boolean streamChangedFiles(String commitId, Predicate<ChangedFile> keepStreaming) {
        reads.add("changes %s".formatted(commitId));
        for (var file : changedFilesByCommit.getOrDefault(commitId, List.of())) {
            offeredFiles.add(file.path());
            if (!keepStreaming.test(file)) {
                return true;
            }
        }
        return !truncatedCommits.contains(commitId);
    }

    @Override
    public OptionalLong size(String commitId, String path) {
        reads.add("size %s:%s".formatted(commitId, path));
        var size = sizes.get("%s:%s".formatted(commitId, path));
        return size == null ? OptionalLong.empty() : OptionalLong.of(size);
    }

    @Override
    public byte[] firstBytes(String commitId, String path, int count) {
        reads.add("first %s bytes %s:%s".formatted(count, commitId, path));
        return contents.getOrDefault("%s:%s".formatted(commitId, path), new byte[0]);
    }
}
