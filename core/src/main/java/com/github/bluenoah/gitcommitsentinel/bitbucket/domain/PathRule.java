package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public record PathRule(String name, Level defaultLevel, List<Glob> patterns) {

    public PathRule {
        patterns = List.copyOf(patterns);
    }

    public static PathRule of(String name, Level defaultLevel, String... patterns) {
        return new PathRule(
                name, defaultLevel, Arrays.stream(patterns).map(Glob::parse).toList());
    }

    Optional<Glob> firstPatternMatching(String path) {
        return patterns.stream().filter(glob -> glob.matches(path)).findFirst();
    }
}
