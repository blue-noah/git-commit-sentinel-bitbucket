package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import com.atlassian.bitbucket.content.Change;
import com.atlassian.bitbucket.content.ChangeCallback;
import com.atlassian.bitbucket.content.ChangeSummary;
import com.atlassian.bitbucket.content.ChangeType;
import com.atlassian.bitbucket.content.ContentTreeNode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.ChangedFile;
import java.util.Optional;
import java.util.function.Predicate;
import javax.annotation.Nonnull;

/**
 * The changes of one commit, as Bitbucket streams them: the files still there after the commit are offered to the
 * check, and the end of the stream tells whether Bitbucket left some out (past {@code page.max.changes}).
 */
final class ChangesStream implements ChangeCallback {

    private final Predicate<ChangedFile> keepStreaming;

    private boolean truncated;

    ChangesStream(Predicate<ChangedFile> keepStreaming) {
        this.keepStreaming = keepStreaming;
    }

    @Override
    public boolean onChange(@Nonnull Change change) {
        return !isAFileAfterTheCommit(change) || keepStreaming.test(changedFile(change));
    }

    @Override
    public void onEnd(@Nonnull ChangeSummary summary) {
        truncated = summary.isTruncated();
    }

    boolean isTruncated() {
        return truncated;
    }

    private boolean isAFileAfterTheCommit(Change change) {
        return change.getType() != ChangeType.DELETE && change.getNodeType() != ContentTreeNode.Type.SUBMODULE;
    }

    private ChangedFile changedFile(Change change) {
        return new ChangedFile(
                change.getPath().toString(),
                change.getType() != ChangeType.MODIFY,
                Optional.ofNullable(change.getContentId()));
    }
}
