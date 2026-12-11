package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;

import com.atlassian.bitbucket.ServiceException;
import com.atlassian.bitbucket.commit.CommitService;
import com.atlassian.bitbucket.content.Change;
import com.atlassian.bitbucket.content.ChangeCallback;
import com.atlassian.bitbucket.content.ChangeSummary;
import com.atlassian.bitbucket.content.ChangeType;
import com.atlassian.bitbucket.content.ChangesRequest;
import com.atlassian.bitbucket.content.ContentService;
import com.atlassian.bitbucket.content.ContentTreeNode;
import com.atlassian.bitbucket.content.Path;
import com.atlassian.bitbucket.io.TypeAwareOutputSupplier;
import com.atlassian.bitbucket.repository.Repository;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.ChangedFile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.mockito.BDDMockito;

class BitbucketRepositoryFilesTest {

    private final CommitService commitService = mock(CommitService.class);
    private final ContentService contentService = mock(ContentService.class);
    private final Repository repository = mock(Repository.class);
    private final BitbucketRepositoryFiles sut =
            new BitbucketRepositoryFiles(commitService, contentService, repository);

    private Change change(String path, ChangeType type, ContentTreeNode.Type nodeType) {
        var change = mock(Change.class);
        var changePath = mock(Path.class);
        given(changePath.toString()).willReturn(path);
        given(change.getPath()).willReturn(changePath);
        given(change.getType()).willReturn(type);
        given(change.getNodeType()).willReturn(nodeType);
        given(change.getContentId()).willReturn("blob-%s".formatted(path));
        return change;
    }

    private List<Boolean> givenChangesStreamed(Change... changes) {
        return givenChangesStreamed(false, changes);
    }

    private List<Boolean> givenChangesStreamed(boolean truncated, Change... changes) {
        var answers = new ArrayList<Boolean>();
        var summary = mock(ChangeSummary.class);
        given(summary.isTruncated()).willReturn(truncated);
        willAnswer(invocation -> {
                    ChangeCallback callback = invocation.getArgument(1);
                    for (var change : changes) {
                        answers.add(callback.onChange(change));
                    }
                    callback.onEnd(summary);
                    return null;
                })
                .given(commitService)
                .streamChanges(any(), any());
        return answers;
    }

    private void givenFileStreamed(byte[] content) {
        willAnswer(invocation -> {
                    TypeAwareOutputSupplier supplier = invocation.getArgument(3);
                    try (var out = supplier.getStream("application/octet-stream")) {
                        out.write(content);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    return null;
                })
                .given(contentService)
                .streamFile(eq(repository), eq("c1"), eq("lib/tool.bin"), any(TypeAwareOutputSupplier.class));
    }

    @Test
    void theChangesOfACommitAreReadAgainstItsParentInTheRepositoryOfThePush() {
        // given
        givenChangesStreamed();

        // when
        sut.streamChangedFiles("c1", file -> true);

        // then
        BDDMockito.then(commitService)
                .should()
                .streamChanges(
                        argThat((ChangesRequest request) -> request.getRepository() == repository
                                && request.getUntilId().equals("c1")
                                && request.getSinceId() == null
                                && !request.isWithComments()),
                        any());
    }

    @Test
    void additionsCopiesAndMovesAreAdditionsAndEditsAreModifications() {
        // given
        var files = new ArrayList<ChangedFile>();
        givenChangesStreamed(
                change("a.txt", ChangeType.ADD, ContentTreeNode.Type.FILE),
                change("b.txt", ChangeType.COPY, ContentTreeNode.Type.FILE),
                change("c.txt", ChangeType.MOVE, ContentTreeNode.Type.FILE),
                change("d.txt", ChangeType.MODIFY, ContentTreeNode.Type.FILE),
                change("e.txt", ChangeType.UNKNOWN, null));

        // when
        sut.streamChangedFiles("c1", files::add);

        // then
        then(files)
                .containsExactly(
                        new ChangedFile("a.txt", true, Optional.of("blob-a.txt")),
                        new ChangedFile("b.txt", true, Optional.of("blob-b.txt")),
                        new ChangedFile("c.txt", true, Optional.of("blob-c.txt")),
                        new ChangedFile("d.txt", false, Optional.of("blob-d.txt")),
                        new ChangedFile("e.txt", true, Optional.of("blob-e.txt")));
    }

    @Test
    void aChangeWithoutAContentIdHasNone() {
        // given
        var files = new ArrayList<ChangedFile>();
        var change = change("a.txt", ChangeType.ADD, ContentTreeNode.Type.FILE);
        given(change.getContentId()).willReturn(null);
        givenChangesStreamed(change);

        // when
        sut.streamChangedFiles("c1", files::add);

        // then
        then(files).containsExactly(new ChangedFile("a.txt", true, Optional.empty()));
    }

    @Test
    void deletionsAndSubmodulesAreSkippedAndStreamingGoesOn() {
        // given
        var files = new ArrayList<ChangedFile>();
        var answers = givenChangesStreamed(
                change("gone.txt", ChangeType.DELETE, ContentTreeNode.Type.FILE),
                change("lib/sub", ChangeType.ADD, ContentTreeNode.Type.SUBMODULE),
                change("kept.txt", ChangeType.ADD, ContentTreeNode.Type.FILE));

        // when
        sut.streamChangedFiles("c1", files::add);

        // then
        then(files).containsExactly(new ChangedFile("kept.txt", true, Optional.of("blob-kept.txt")));
        then(answers).containsExactly(true, true, true);
    }

    @Test
    void streamingStopsWhenTheCheckSaysSo() {
        // given
        var answers = givenChangesStreamed(change("a.txt", ChangeType.ADD, ContentTreeNode.Type.FILE));

        // when
        sut.streamChangedFiles("c1", file -> false);

        // then
        then(answers).containsExactly(false);
    }

    @Test
    void everyChangedFileWasOfferedUnlessBitbucketTruncatedTheChanges() {
        // given
        givenChangesStreamed(false, change("a.txt", ChangeType.ADD, ContentTreeNode.Type.FILE));

        // when
        var everyFileOffered = sut.streamChangedFiles("c1", file -> true);

        // then
        then(everyFileOffered).isTrue();
    }

    @Test
    void changesTruncatedByBitbucketLeaveFilesOut() {
        // given
        givenChangesStreamed(true, change("a.txt", ChangeType.ADD, ContentTreeNode.Type.FILE));

        // when
        var everyFileOffered = sut.streamChangedFiles("c1", file -> true);

        // then
        then(everyFileOffered).isFalse();
    }

    @Test
    void theSizeOfAFileIsReadAtTheCommit() {
        // given
        given(contentService.getSize(repository, "c1", "video.mp4")).willReturn(OptionalLong.of(42));

        // when
        var size = sut.size("c1", "video.mp4");

        // then
        then(size).hasValue(42);
    }

    @Test
    void aSmallFileIsReadWhole() {
        // given
        givenFileStreamed(new byte[] {1, 2, 3});

        // when
        var bytes = sut.firstBytes("c1", "lib/tool.bin", 8);

        // then
        then(bytes).containsExactly(1, 2, 3);
    }

    @Test
    void aLargeFileIsReadOnlyUntilThereAreEnoughBytes() {
        // given
        givenFileStreamed(new byte[] {1, 2, 3, 4, 5, 6});

        // when
        var bytes = sut.firstBytes("c1", "lib/tool.bin", 4);

        // then
        then(bytes).containsExactly(1, 2, 3, 4);
    }

    @Test
    void aFailureBeforeThereAreEnoughBytesIsNotHidden() {
        // given
        var failure = mock(ServiceException.class);
        willThrow(failure)
                .given(contentService)
                .streamFile(eq(repository), eq("c1"), eq("lib/tool.bin"), any(TypeAwareOutputSupplier.class));

        // when / then
        thenThrownBy(() -> sut.firstBytes("c1", "lib/tool.bin", 4)).isSameAs(failure);
    }
}
