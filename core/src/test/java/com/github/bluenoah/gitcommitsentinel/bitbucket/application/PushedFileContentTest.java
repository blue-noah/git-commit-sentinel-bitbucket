package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import static org.assertj.core.api.BDDAssertions.then;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileHead;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class PushedFileContentTest {

    private final InMemoryRepositoryFiles repositoryFiles = new InMemoryRepositoryFiles();

    private PushedFileContent sut() {
        return new PushedFileContent(repositoryFiles, "c1", "a.txt");
    }

    @Test
    void aFileShorterThanItsHeadIsMeasuredByItsFirstBytesAlone() {
        // given
        repositoryFiles.file("c1", "a.txt", 1_000_000, new byte[FileHead.MAX_BYTES - 1]);

        // when
        var size = sut().size();

        // then
        then(size).isEqualTo(OptionalLong.of(FileHead.MAX_BYTES - 1));
        then(repositoryFiles.reads()).containsExactly("first 8000 bytes c1:a.txt");
    }

    @Test
    void aFileAsLongAsItsHeadIsMeasuredByTheRepository() {
        // given
        repositoryFiles.file("c1", "a.txt", 1_000_000, new byte[FileHead.MAX_BYTES]);

        // when
        var size = sut().size();

        // then
        then(size).isEqualTo(OptionalLong.of(1_000_000));
        then(repositoryFiles.reads()).containsExactly("first 8000 bytes c1:a.txt", "size c1:a.txt");
    }

    @Test
    void theHeadAloneIsReadFromTheFirstBytes() {
        // given
        repositoryFiles.file("c1", "a.txt", 3, new byte[] {'a', 0, 'b'});

        // when
        var head = sut().head();

        // then
        then(head.isBinary()).isTrue();
        then(repositoryFiles.reads()).containsExactly("first 8000 bytes c1:a.txt");
    }

    @Test
    void aLargeFileIsMeasuredOnce() {
        // given
        repositoryFiles.file("c1", "a.txt", 1_000_000, new byte[FileHead.MAX_BYTES]);
        var sut = sut();

        // when
        sut.size();
        var size = sut.size();

        // then
        then(size).isEqualTo(OptionalLong.of(1_000_000));
        then(repositoryFiles.reads()).containsExactly("first 8000 bytes c1:a.txt", "size c1:a.txt");
    }

    @Test
    void theFirstBytesAreReadOnceForTheSizeAndTheHead() {
        // given
        repositoryFiles.file("c1", "a.txt", 3, new byte[] {'a', 0, 'b'});
        var sut = sut();

        // when
        var size = sut.size();
        var head = sut.head();

        // then
        then(size).isEqualTo(OptionalLong.of(3));
        then(head.isBinary()).isTrue();
        then(repositoryFiles.reads()).containsExactly("first 8000 bytes c1:a.txt");
    }
}
