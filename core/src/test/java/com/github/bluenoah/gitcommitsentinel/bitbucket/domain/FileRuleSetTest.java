package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FileRuleSetTest {

    private static final boolean ADDED = true;
    private static final boolean MODIFIED = false;
    private static final long MIB = 1024L * 1024L;
    private static final String TEXT = "68656c6c6f0a";
    private static final String BINARY = "504b030400";
    private static final String PNG = "89504e470d0a1a0a00";

    private final FileRuleSet sut = FileRuleSet.standard();

    private static final class Content implements FileContent {

        private final long size;
        private final String hex;
        private int sizeReads;
        private int headReads;

        Content(long size, String hex) {
            this.size = size;
            this.hex = hex;
        }

        @Override
        public OptionalLong size() {
            sizeReads++;
            return size < 0 ? OptionalLong.empty() : OptionalLong.of(size);
        }

        @Override
        public FileHead head() {
            headReads++;
            return FileHead.of(HexFormat.of().parseHex(hex));
        }
    }

    private Content smallText() {
        return new Content(10, TEXT);
    }

    private FileRuleConfig config(Map<String, Level> levels) {
        return new FileRuleConfig(levels, Level.WARN, List.of(), List.of(), 10);
    }

    private Optional<RuleViolation> added(String path) {
        return sut.violationOf(path, ADDED, FileRuleConfig.defaults(), smallText());
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            id_rsa                              | secrets
            .ssh/id_ed25519                     | secrets
            keys/id_rsa.bak                     | secrets
            tls/server.pem                      | secrets
            server.key                          | secrets
            putty.ppk                           | secrets
            cert.p12                            | secrets
            cert.pfx                            | secrets
            app.jks                             | secrets
            release.keystore                    | secrets
            vault.kdbx                          | secrets
            .env                                | secrets
            web/.env.local                      | secrets
            web/.env.production.local           | secrets
            credentials.json                    | secrets
            home/.aws/credentials               | secrets
            .netrc                              | secrets
            _netrc                              | secrets
            .git-credentials                    | secrets
            .htpasswd                           | secrets
            .pypirc                             | secrets
            infra/terraform.tfstate             | secrets
            infra/terraform.tfstate.backup      | secrets
            java_pid42.hprof                    | dumps
            core                                | dumps
            core.4242                           | dumps
            db.dump                             | dumps
            target/app.jar                      | build-output
            web/node_modules/react/index.js     | build-output
            src/__pycache__/a.cpython-312.pyc   | build-output
            .gradle/8.0/checksums.bin           | build-output
            .venv/bin/python                    | build-output
            venv/bin/python                     | build-output
            out/Main.class                      | build-output
            lib.o                               | build-output
            lib.so                              | build-output
            lib.dylib                           | build-output
            bin/tool.exe                        | build-output
            bin/native.DLL                      | build-output
            bin/tool.pdb                        | build-output
            obj/main.obj                        | build-output
            lib/libfoo.a                        | build-output
            lib/foo.lib                         | build-output
            web/app.wasm                        | build-output
            src/a.pyo                           | build-output
            src/app.egg-info/PKG-INFO           | build-output
            web/.next/server/app.js             | build-output
            libs/guava.jar                      | artifacts
            app.war                             | artifacts
            app.ear                             | artifacts
            android/lib.aar                     | artifacts
            dist/app-1.0-py3-none-any.whl       | artifacts
            dist/app-1.0-py3.12.egg             | artifacts
            packages/App.1.0.0.nupkg            | artifacts
            packages/App.1.0.0.snupkg           | artifacts
            vendor/rake-13.0.gem                | artifacts
            app-1.0.0.tgz                       | artifacts
            release.zip                         | artifacts
            backup.tar                          | artifacts
            backup.tar.gz                       | artifacts
            backup.tar.bz2                      | artifacts
            backup.tar.xz                       | artifacts
            backup.tar.zst                      | artifacts
            assets.7z                           | artifacts
            assets.RAR                          | artifacts
            dist/app-1.0.x86_64.rpm             | artifacts
            dist/app_1.0_amd64.deb              | artifacts
            dist/app.apk                        | artifacts
            dist/app.aab                        | artifacts
            dist/App.ipa                        | artifacts
            dist/setup.msi                      | artifacts
            dist/App.dmg                        | artifacts
            dist/app.snap                       | artifacts
            dist/App.AppImage                   | artifacts
            images/ubuntu.iso                   | artifacts
            images/disk.img                     | artifacts
            images/vm.vmdk                      | artifacts
            images/vm.vdi                       | artifacts
            images/vm.vhd                       | artifacts
            images/vm.vhdx                      | artifacts
            images/vm.qcow2                     | artifacts
            images/appliance.ova                | artifacts
            .DS_Store                           | os-files
            img/Thumbs.db                       | os-files
            desktop.ini                         | os-files
            """)
    void anAddedFileThatMatchesABuiltInPatternIsAnError(String path, String rule) {
        // when
        var violation = added(path);

        // then
        then(violation).hasValueSatisfying(found -> {
            then(found.ruleName()).isEqualTo(rule);
            then(found.level()).isEqualTo(Level.ERROR);
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                ".Main.java.swp",
                "Main.java~",
                ".idea/workspace.xml",
                "app.iml",
                "settings.local.json",
                "logs/app.log",
                "pom.xml.bak",
                "Main.java.orig",
                "Main.java.rej"
            })
    void anAddedLocalFileIsAWarning(String path) {
        // when
        var violation = added(path);

        // then
        then(violation).hasValueSatisfying(found -> {
            then(found.ruleName()).isEqualTo("local-files");
            then(found.level()).isEqualTo(Level.WARN);
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "src/main/java/App.java",
                ".env.example",
                ".env.production",
                "web/.env.development",
                "id_rsa.pub",
                "gradle/wrapper/gradle-wrapper.jar",
                "module/gradle/wrapper/gradle-wrapper.jar",
                ".mvn/wrapper/maven-wrapper.jar",
                "infra/prod.tfvars",
                "db/migration/V1__init.sql",
                ".npmrc",
                "dist/index.js",
                "build/Dockerfile",
                "bin/run.sh",
                "deploy/app.ovf",
                "docs/zip-format.md",
                "src/archive/Tar.java",
                "img/logo.png",
                "core/src/main/java/Core.java",
                "docs/logo.svg"
            })
    void ordinaryAndAllowedFilesPass(String path) {
        // when
        var violation = added(path);

        // then
        then(violation).isEmpty();
    }

    @Test
    void theViolationNamesThePathAndThePatternItMatches() {
        // when
        var violation = added("config/.env");

        // then
        then(violation).contains(new RuleViolation("secrets", Level.ERROR, "config/.env matches \".env\""));
    }

    @Test
    void whenSeveralRulesMatchTheHighestLevelWins() {
        // given
        var backupOfAKey = "id_rsa.bak";

        // when
        var violation = added(backupOfAKey);

        // then
        then(violation).map(RuleViolation::ruleName).contains("secrets");
    }

    @Test
    void whenSeveralRulesMatchAtTheSameLevelTheFirstRuleWins() {
        // given
        var config = new FileRuleConfig(
                Map.of("secrets", Level.WARN, "custom", Level.WARN),
                Level.WARN,
                List.of(Glob.parse("*.bak")),
                List.of(),
                10);

        // when
        var violation = sut.violationOf("id_rsa.bak", ADDED, config, smallText());

        // then
        then(violation).contains(new RuleViolation("secrets", Level.WARN, "id_rsa.bak matches \"id_rsa*\""));
    }

    @Test
    void aRuleTurnedOffLetsTheNextMatchingRuleReport() {
        // when
        var violation = sut.violationOf("id_rsa.bak", ADDED, config(Map.of("secrets", Level.OFF)), smallText());

        // then
        then(violation).contains(new RuleViolation("local-files", Level.WARN, "id_rsa.bak matches \"*.bak\""));
    }

    @Test
    void aConfiguredLevelReplacesTheDefault() {
        // when
        var violation = sut.violationOf("app.log", ADDED, config(Map.of("local-files", Level.ERROR)), smallText());

        // then
        then(violation).map(RuleViolation::level).contains(Level.ERROR);
    }

    @Test
    void forbiddenPatternsAreTheCustomRule() {
        // given
        var config = new FileRuleConfig(Map.of(), Level.WARN, List.of(Glob.parse("*.sql")), List.of(), 10);

        // when
        var violation = sut.violationOf("db/dump.sql", ADDED, config, smallText());

        // then
        then(violation).contains(new RuleViolation("custom", Level.ERROR, "db/dump.sql matches \"*.sql\""));
    }

    @Test
    void allowedPatternsAddToTheDefaultOnesAndExemptFromEveryPathRule() {
        // given
        var config = new FileRuleConfig(
                Map.of(), Level.WARN, List.of(Glob.parse("fixtures/**")), List.of(Glob.parse("fixtures/**")), 10);

        // when
        var fixture = sut.violationOf("fixtures/test.pem", ADDED, config, smallText());
        var wrapper = sut.violationOf("gradle/wrapper/gradle-wrapper.jar", ADDED, config, smallText());

        // then
        then(fixture).isEmpty();
        then(wrapper).isEmpty();
    }

    @Test
    void aModifiedFileIsAtMostAWarning() {
        // when
        var violation = sut.violationOf(".env", MODIFIED, FileRuleConfig.defaults(), smallText());

        // then
        then(violation).contains(new RuleViolation("secrets", Level.WARN, ".env matches \".env\""));
    }

    @Test
    void modifiedFilesCanBeLeftUnreported() {
        // given
        var config = new FileRuleConfig(Map.of(), Level.OFF, List.of(), List.of(), 10);
        var content = new Content(100 * MIB, BINARY);

        // when
        var violation = sut.violationOf(".env", MODIFIED, config, content);

        // then
        then(violation).isEmpty();
        then(content.sizeReads).isZero();
        then(content.headReads).isZero();
    }

    @Test
    void aModifiedFileKeepsALowerConfiguredLevel() {
        // given
        var config = new FileRuleConfig(Map.of("secrets", Level.OFF), Level.WARN, List.of(), List.of(), 10);

        // when
        var violation = sut.violationOf(".env", MODIFIED, config, smallText());

        // then
        then(violation).isEmpty();
    }

    @ParameterizedTest(name = "{0} bytes -> reported: {1}")
    @CsvSource({"10485760, false", "10485761, true"})
    void aFileAboveTheMaxSizeIsAnError(long size, boolean reported) {
        // when
        var violation = sut.violationOf("video.mp4", ADDED, FileRuleConfig.defaults(), new Content(size, TEXT));

        // then
        then(violation.isPresent()).isEqualTo(reported);
    }

    @Test
    void theSizeViolationTellsTheSizeRoundedUpAndTheLimit() {
        // when
        var violation = sut.violationOf("video.mp4", ADDED, FileRuleConfig.defaults(), new Content(10 * MIB + 1, TEXT));

        // then
        then(violation)
                .contains(new RuleViolation(
                        "file-size", Level.ERROR, "video.mp4 is 10.1 MiB, above the limit of 10 MiB"));
    }

    @Test
    void theMaxSizeIsConfigurable() {
        // given
        var config = new FileRuleConfig(Map.of(), Level.WARN, List.of(), List.of(), 1);

        // when
        var violation = sut.violationOf("data.csv", ADDED, config, new Content(2 * MIB, TEXT));

        // then
        then(violation)
                .contains(new RuleViolation("file-size", Level.ERROR, "data.csv is 2.0 MiB, above the limit of 1 MiB"));
    }

    @Test
    void allowedPatternsDoNotExemptFromTheSizeLimit() {
        // when
        var violation = sut.violationOf(
                "gradle/wrapper/gradle-wrapper.jar", ADDED, FileRuleConfig.defaults(), new Content(11 * MIB, BINARY));

        // then
        then(violation).map(RuleViolation::ruleName).contains("file-size");
    }

    @Test
    void aFileWithoutAKnownSizeHasNoSizeViolation() {
        // when
        var violation = sut.violationOf("readme.md", ADDED, FileRuleConfig.defaults(), new Content(-1, TEXT));

        // then
        then(violation).isEmpty();
    }

    @Test
    void aModifiedFileAboveTheMaxSizeIsAWarning() {
        // when
        var violation = sut.violationOf("video.mp4", MODIFIED, FileRuleConfig.defaults(), new Content(11 * MIB, TEXT));

        // then
        then(violation).map(RuleViolation::level).contains(Level.WARN);
    }

    @Test
    void anAddedBinaryFileThatIsNotAnImageIsAnError() {
        // when
        var violation = sut.violationOf("lib/tool.bin", ADDED, FileRuleConfig.defaults(), new Content(10, BINARY));

        // then
        then(violation)
                .contains(new RuleViolation("binary", Level.ERROR, "lib/tool.bin is a binary file, not an image"));
    }

    @Test
    void anImageIsRecognisedByItsContentNotItsName() {
        // when
        var renamedZip = sut.violationOf("logo.png", ADDED, FileRuleConfig.defaults(), new Content(10, BINARY));
        var realImage = sut.violationOf("logo.dat", ADDED, FileRuleConfig.defaults(), new Content(10, PNG));

        // then
        then(renamedZip).map(RuleViolation::ruleName).contains("binary");
        then(realImage).isEmpty();
    }

    @Test
    void anAllowedBinaryFileIsNotReadNorReported() {
        // given
        var config = new FileRuleConfig(Map.of(), Level.WARN, List.of(), List.of(Glob.parse("*.woff2")), 10);
        var content = new Content(10, BINARY);

        // when
        var violation = sut.violationOf("fonts/a.woff2", ADDED, config, content);

        // then
        then(violation).isEmpty();
        then(content.headReads).isZero();
    }

    @Test
    void aRuleTurnedOffReadsNothing() {
        // given
        var config = config(Map.of("file-size", Level.OFF, "binary", Level.OFF));
        var content = new Content(100 * MIB, BINARY);

        // when
        var violation = sut.violationOf("tool.bin", ADDED, config, content);

        // then
        then(violation).isEmpty();
        then(content.sizeReads).isZero();
        then(content.headReads).isZero();
    }

    @Test
    void anErrorOnThePathReadsNothingMore() {
        // given
        var content = new Content(100 * MIB, BINARY);

        // when
        var violation = sut.violationOf(".env", ADDED, FileRuleConfig.defaults(), content);

        // then
        then(violation).map(RuleViolation::ruleName).contains("secrets");
        then(content.sizeReads).isZero();
        then(content.headReads).isZero();
    }

    @Test
    void anErrorOnTheSizeDoesNotReadTheContent() {
        // given
        var content = new Content(100 * MIB, BINARY);

        // when
        var violation = sut.violationOf("tool.bin", ADDED, FileRuleConfig.defaults(), content);

        // then
        then(violation).map(RuleViolation::ruleName).contains("file-size");
        then(content.headReads).isZero();
    }

    @Test
    void aWarningOnThePathStillLetsTheContentRaiseAnError() {
        // given
        var content = new Content(10, BINARY);

        // when
        var violation = sut.violationOf("app.log", ADDED, FileRuleConfig.defaults(), content);

        // then
        then(violation).map(RuleViolation::ruleName).contains("binary");
        then(content.sizeReads).isOne();
        then(content.headReads).isOne();
    }

    @Test
    void aWarningOnThePathOutranksALaterWarning() {
        // when
        var violation =
                sut.violationOf("app.log", ADDED, config(Map.of("binary", Level.WARN)), new Content(10, BINARY));

        // then
        then(violation).map(RuleViolation::ruleName).contains("local-files");
    }

    @Test
    void aWarningOnTheSizeStillLetsTheContentRaiseAnError() {
        // when
        var violation = sut.violationOf(
                "tool.bin", ADDED, config(Map.of("file-size", Level.WARN)), new Content(11 * MIB, BINARY));

        // then
        then(violation).map(RuleViolation::ruleName).contains("binary");
    }

    @Test
    void theRuleNamesAreTheSettingsOfTheFilesHook() {
        // when
        var ruleNames = sut.ruleNames();

        // then
        then(ruleNames)
                .containsExactly(
                        "secrets",
                        "dumps",
                        "build-output",
                        "artifacts",
                        "os-files",
                        "local-files",
                        "custom",
                        "file-size",
                        "binary");
    }

    @Test
    void theListsCannotBeChangedAfterwards() {
        // given
        var rules = new ArrayList<>(List.of(PathRule.of("a", Level.ERROR, "*.a")));
        var allowed = new ArrayList<>(List.of(Glob.parse("*.b")));
        var ruleSet = new FileRuleSet(rules, allowed);

        // when
        rules.clear();
        allowed.clear();

        // then
        then(ruleSet.builtInPathRules()).hasSize(1);
        then(ruleSet.defaultAllowedPatterns()).hasSize(1);
        then(ruleSet.builtInPathRules().get(0).patterns()).hasSize(1);
    }
}
