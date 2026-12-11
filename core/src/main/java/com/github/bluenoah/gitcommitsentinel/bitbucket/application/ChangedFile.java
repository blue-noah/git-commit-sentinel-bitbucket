package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import java.util.Optional;

/**
 * A file a commit adds or modifies. Its content id is git's id of its content, when the repository gives it: two files
 * with the same content id have the same bytes.
 */
public record ChangedFile(String path, boolean isAddition, Optional<String> contentId) {}
