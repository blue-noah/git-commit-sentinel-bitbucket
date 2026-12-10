package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GlobTest {

    @ParameterizedTest(name = "{0} on {1} -> {2}")
    @CsvSource(delimiter = '|', textBlock = """
            *.pem                  | key.pem                       | true
            *.pem                  | config/tls/key.pem            | true
            *.pem                  | key.pem.txt                   | false
            *.pem                  | pem                           | false
            .env                   | .env                          | true
            .env                   | app/.env                      | true
            .env                   | .env.example                  | false
            .env                   | app/.env/readme               | false
            .ENV                   | app/.env                      | true
            id_rsa*                | ID_RSA                        | true
            id_rsa*                | keys/id_rsa.bak               | true
            ?.txt                  | a.txt                         | true
            ?.txt                  | ab.txt                        | false
            core.[0-9]*            | core.1234                     | true
            core.[0-9]*            | core.java                     | false
            core                   | core                          | true
            core                   | core/src/Main.java            | false
            [!a]bc                 | xbc                           | true
            [!a]bc                 | abc                           | false
            [^a]bc                 | abc                           | false
            [a-c]x                 | bx                            | true
            [a-c]x                 | dx                            | false
            [\\]x                  | \\x                           | true
            [[]x                   | [x                            | true
            [&]x                   | &x                            | true
            [x^]y                  | ^y                            | true
            x][a]                  | x]a                           | true
            a.b                    | a.b                           | true
            a.b                    | axb                           | false
            a+b                    | a+b                           | true
            """)
    void aPatternWithoutSlashMatchesAFileNameAtAnyDepth(String pattern, String path, boolean expected) {
        // given
        var sut = Glob.parse(pattern);

        // when
        var matches = sut.matches(path);

        // then
        then(matches).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} on {1} -> {2}")
    @CsvSource(delimiter = '|', textBlock = """
            node_modules/          | node_modules/react/index.js   | true
            node_modules/          | web/node_modules/a.js         | true
            node_modules/          | node_modules                  | false
            node_modules/          | src/node_modules.js           | false
            .idea/                 | .IDEA/workspace.xml           | true
            build/generated/       | build/generated/A.java        | true
            build/generated/       | build/generated/deep/A.java   | true
            build/generated/       | app/build/generated/A.java    | false
            build/generated/       | build/generated               | false
            /dist/                 | dist/app.js                   | true
            /dist/                 | web/dist/app.js               | false
            """)
    void aPatternEndingInSlashMatchesADirectoryAndEveryFileBelowIt(String pattern, String path, boolean expected) {
        // given
        var sut = Glob.parse(pattern);

        // when
        var matches = sut.matches(path);

        // then
        then(matches).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} on {1} -> {2}")
    @CsvSource(delimiter = '|', textBlock = """
            **/.aws/credentials                    | .aws/credentials                          | true
            **/.aws/credentials                    | home/me/.aws/credentials                  | true
            **/.aws/credentials                    | home/me/aws/credentials                   | false
            .mvn/wrapper/maven-wrapper.jar         | .mvn/wrapper/maven-wrapper.jar            | true
            .mvn/wrapper/maven-wrapper.jar         | module/.mvn/wrapper/maven-wrapper.jar     | false
            /secrets.yml                           | secrets.yml                               | true
            /secrets.yml                           | conf/secrets.yml                          | false
            docs/*.pdf                             | docs/guide.pdf                            | true
            docs/*.pdf                             | docs/old/guide.pdf                        | false
            docs/**                                | docs/old/guide.pdf                        | true
            src/**/fixtures/*.bin                  | src/fixtures/a.bin                        | true
            src/**/fixtures/*.bin                  | src/test/deep/fixtures/a.bin              | true
            src/**/fixtures/*.bin                  | lib/fixtures/a.bin                        | false
            """)
    void anyOtherPatternWithASlashMatchesThePathFromTheRoot(String pattern, String path, boolean expected) {
        // given
        var sut = Glob.parse(pattern);

        // when
        var matches = sut.matches(path);

        // then
        then(matches).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"  *.pem  ", "*.pem"})
    void surroundingBlanksAreIgnoredAndThePatternKeptAsWritten(String rawPattern) {
        // when
        var sut = Glob.parse(rawPattern);

        // then
        then(sut.pattern()).isEqualTo("*.pem");
        then(sut.matches("key.pem")).isTrue();
    }

    @ParameterizedTest(name = "\"{0}\": {1}")
    @CsvSource(delimiter = '|', textBlock = """
            ''          | a pattern must name something
            /           | a pattern must name something
            //          | a pattern must name something
            core.[0-9   | "[" is never closed by "]"
            a[]b        | "[]" lists no character
            a[!]b       | "[]" lists no character
            """)
    void aPatternThatCannotMatchAnythingIsRefused(String rawPattern, String problem) {
        // when / then
        thenThrownBy(() -> Glob.parse(rawPattern))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(problem);
    }
}
