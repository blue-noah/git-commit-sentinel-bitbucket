package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

public final class Glob {

    private enum Target {
        FILE_NAME,
        DIRECTORY_NAME,
        PATH,
        DIRECTORY_PATH
    }

    private final String pattern;
    private final Target target;
    private final Pattern regex;

    private Glob(String pattern) {
        var isDirectory = pattern.endsWith("/");
        var withoutTrailingSlash = isDirectory ? pattern.substring(0, pattern.length() - 1) : pattern;
        var isAnchored = withoutTrailingSlash.startsWith("/");
        var body = isAnchored ? withoutTrailingSlash.substring(1) : withoutTrailingSlash;
        if (body.isEmpty()) {
            throw new IllegalArgumentException("a pattern must name something");
        }
        var isPath = isAnchored || body.contains("/");
        this.pattern = pattern;
        this.target = target(isDirectory, isPath);
        this.regex = Pattern.compile(regexOf(body), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public static Glob parse(String rawPattern) {
        return new Glob(rawPattern.strip());
    }

    public String pattern() {
        return pattern;
    }

    public boolean matches(String path) {
        var segments = path.split("/");
        var directoryCount = segments.length - 1;
        return switch (target) {
            case FILE_NAME -> fullyMatches(segments[directoryCount]);
            case DIRECTORY_NAME -> Arrays.stream(segments, 0, directoryCount).anyMatch(this::fullyMatches);
            case PATH -> fullyMatches(path);
            case DIRECTORY_PATH ->
                IntStream.rangeClosed(1, directoryCount)
                        .mapToObj(depth -> String.join("/", Arrays.copyOf(segments, depth)))
                        .anyMatch(this::fullyMatches);
        };
    }

    private boolean fullyMatches(String text) {
        return regex.matcher(text).matches();
    }

    private Target target(boolean isDirectory, boolean isPath) {
        if (isDirectory) {
            return isPath ? Target.DIRECTORY_PATH : Target.DIRECTORY_NAME;
        }
        return isPath ? Target.PATH : Target.FILE_NAME;
    }

    private String regexOf(String glob) {
        var regex = new StringBuilder();
        var position = 0;
        while (position < glob.length()) {
            position = appendRegexOfNextToken(glob, position, regex);
        }
        return regex.toString();
    }

    private int appendRegexOfNextToken(String glob, int position, StringBuilder regex) {
        if (glob.startsWith("**/", position)) {
            regex.append("(?:.*/)?");
            return position + 3;
        }
        if (glob.startsWith("**", position)) {
            regex.append(".*");
            return position + 2;
        }
        return switch (glob.charAt(position)) {
            case '*' -> appended(regex, "[^/]*", position + 1);
            case '?' -> appended(regex, "[^/]", position + 1);
            case '[' -> appendCharacterClass(glob, position, regex);
            default -> appended(regex, Pattern.quote(String.valueOf(glob.charAt(position))), position + 1);
        };
    }

    private int appended(StringBuilder regex, String regexPart, int nextPosition) {
        regex.append(regexPart);
        return nextPosition;
    }

    private int appendCharacterClass(String glob, int opening, StringBuilder regex) {
        var closing = glob.indexOf(']', opening + 1);
        if (closing == -1) {
            throw new IllegalArgumentException("\"[\" is never closed by \"]\"");
        }
        var members = glob.substring(opening + 1, closing);
        var isNegated = members.startsWith("!") || members.startsWith("^");
        var listedMembers = isNegated ? members.substring(1) : members;
        if (listedMembers.isEmpty()) {
            throw new IllegalArgumentException("\"[]\" lists no character");
        }
        regex.append(isNegated ? "[^/" : "[");
        listedMembers.chars().forEach(member -> regex.append(characterClassMember(member)));
        regex.append(']');
        return closing + 1;
    }

    private String characterClassMember(int member) {
        return "\\[&^".indexOf(member) >= 0 ? "\\%s".formatted(Character.toString(member)) : Character.toString(member);
    }
}
