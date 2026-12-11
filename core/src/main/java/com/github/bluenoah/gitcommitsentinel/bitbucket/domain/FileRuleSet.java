package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public record FileRuleSet(List<PathRule> builtInPathRules, List<Glob> defaultAllowedPatterns) {

    public static final String CUSTOM = "custom";
    public static final String FILE_SIZE = "file-size";
    public static final String BINARY = "binary";

    private static final Comparator<RuleViolation> BY_LEVEL = Comparator.comparing(RuleViolation::level);
    private static final BigDecimal BYTES_PER_MIB = BigDecimal.valueOf(1024L * 1024L);

    public FileRuleSet {
        builtInPathRules = List.copyOf(builtInPathRules);
        defaultAllowedPatterns = List.copyOf(defaultAllowedPatterns);
    }

    public static FileRuleSet standard() {
        return new FileRuleSet(
                List.of(
                        PathRule.of(
                                "secrets",
                                Level.ERROR,
                                "id_rsa*",
                                "id_dsa*",
                                "id_ecdsa*",
                                "id_ed25519*",
                                "*.pem",
                                "*.key",
                                "*.ppk",
                                "*.p12",
                                "*.pfx",
                                "*.jks",
                                "*.keystore",
                                "*.kdbx",
                                ".env",
                                ".env.local",
                                ".env.*.local",
                                "credentials.json",
                                "**/.aws/credentials",
                                ".netrc",
                                "_netrc",
                                ".git-credentials",
                                ".htpasswd",
                                ".pypirc",
                                "*.tfstate",
                                "*.tfstate.*"),
                        PathRule.of("dumps", Level.ERROR, "*.hprof", "core", "core.[0-9]*", "*.dump"),
                        PathRule.of(
                                "build-output",
                                Level.ERROR,
                                "target/",
                                "node_modules/",
                                "__pycache__/",
                                ".gradle/",
                                ".venv/",
                                "venv/",
                                "*.class",
                                "*.pyc",
                                "*.o",
                                "*.so",
                                "*.dylib",
                                "*.exe",
                                "*.dll",
                                "*.pdb",
                                "*.obj",
                                "*.a",
                                "*.lib",
                                "*.wasm",
                                "*.pyo",
                                "*.egg-info/",
                                ".next/"),
                        PathRule.of(
                                "artifacts",
                                Level.ERROR,
                                "*.jar",
                                "*.war",
                                "*.ear",
                                "*.aar",
                                "*.whl",
                                "*.egg",
                                "*.nupkg",
                                "*.snupkg",
                                "*.gem",
                                "*.tgz",
                                "*.zip",
                                "*.tar",
                                "*.tar.gz",
                                "*.tar.bz2",
                                "*.tar.xz",
                                "*.tar.zst",
                                "*.7z",
                                "*.rar",
                                "*.rpm",
                                "*.deb",
                                "*.apk",
                                "*.aab",
                                "*.ipa",
                                "*.msi",
                                "*.dmg",
                                "*.snap",
                                "*.appimage",
                                "*.iso",
                                "*.img",
                                "*.vmdk",
                                "*.vdi",
                                "*.vhd",
                                "*.vhdx",
                                "*.qcow2",
                                "*.ova"),
                        PathRule.of("os-files", Level.ERROR, ".DS_Store", "Thumbs.db", "desktop.ini"),
                        PathRule.of(
                                "local-files",
                                Level.WARN,
                                "*.swp",
                                "*~",
                                ".idea/",
                                "*.iml",
                                "*.local.*",
                                "*.log",
                                "*.bak",
                                "*.orig",
                                "*.rej")),
                Stream.of("*.pub", "**/gradle/wrapper/gradle-wrapper.jar", "**/.mvn/wrapper/maven-wrapper.jar")
                        .map(Glob::parse)
                        .toList());
    }

    public List<String> ruleNames() {
        return Stream.concat(builtInPathRules.stream().map(PathRule::name), Stream.of(CUSTOM, FILE_SIZE, BINARY))
                .toList();
    }

    public Optional<RuleViolation> violationOf(
            String path, boolean isAddition, FileRuleConfig config, FileContent content) {
        var levels = new EffectiveLevels(config, isAddition);
        var isAllowed = isAllowed(path, config);
        var byPath = isAllowed ? Optional.<RuleViolation>empty() : pathViolation(path, config, levels);
        if (isError(byPath)) {
            return byPath;
        }
        var bySize = sizeViolation(path, config, levels, content);
        if (isError(bySize)) {
            return bySize;
        }
        var byContent = isAllowed ? Optional.<RuleViolation>empty() : binaryViolation(path, levels, content);
        return Stream.of(byPath, bySize, byContent).flatMap(Optional::stream).max(BY_LEVEL);
    }

    private boolean isAllowed(String path, FileRuleConfig config) {
        return Stream.concat(defaultAllowedPatterns.stream(), config.allowedPatterns().stream())
                .anyMatch(glob -> glob.matches(path));
    }

    private Optional<RuleViolation> pathViolation(String path, FileRuleConfig config, EffectiveLevels levels) {
        return Stream.concat(
                        builtInPathRules.stream(),
                        Stream.of(new PathRule(CUSTOM, Level.ERROR, config.forbiddenPatterns())))
                .flatMap(rule -> levels.enforced(rule.name(), rule.defaultLevel()).stream()
                        .flatMap(level -> rule.firstPatternMatching(path).stream()
                                .map(glob -> new RuleViolation(
                                        rule.name(), level, "%s matches \"%s\"".formatted(path, glob.pattern())))))
                .max(BY_LEVEL);
    }

    private Optional<RuleViolation> sizeViolation(
            String path, FileRuleConfig config, EffectiveLevels levels, FileContent content) {
        return levels.enforced(FILE_SIZE, Level.ERROR)
                .flatMap(level -> content.size().stream()
                        .filter(size -> size > config.maxFileSizeBytes())
                        .mapToObj(size -> new RuleViolation(
                                FILE_SIZE,
                                level,
                                "%s is %s MiB, above the limit of %s MiB"
                                        .formatted(path, mebibytes(size), config.maxFileSizeMib())))
                        .findFirst());
    }

    private Optional<RuleViolation> binaryViolation(String path, EffectiveLevels levels, FileContent content) {
        return levels.enforced(BINARY, Level.ERROR)
                .filter(level -> isBinaryButNotAnImage(content.head()))
                .map(level -> new RuleViolation(BINARY, level, "%s is a binary file, not an image".formatted(path)));
    }

    private boolean isBinaryButNotAnImage(FileHead head) {
        return head.isBinary() && !head.isImage();
    }

    private boolean isError(Optional<RuleViolation> violation) {
        return violation.filter(RuleViolation::isError).isPresent();
    }

    private String mebibytes(long bytes) {
        return BigDecimal.valueOf(bytes)
                .divide(BYTES_PER_MIB, 1, RoundingMode.UP)
                .toPlainString();
    }

    private record EffectiveLevels(FileRuleConfig config, boolean isAddition) {

        Optional<Level> enforced(String ruleName, Level defaultLevel) {
            var configured = config.configuredLevels().getOrDefault(ruleName, defaultLevel);
            var cap = isAddition ? Level.ERROR : config.modifiedFilesLevel();
            return Optional.of(Collections.min(List.of(configured, cap))).filter(level -> level != Level.OFF);
        }
    }
}
