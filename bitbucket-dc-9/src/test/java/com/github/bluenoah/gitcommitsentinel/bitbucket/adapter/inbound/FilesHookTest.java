package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import static com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.PushedCommitsListenerTest.commit;
import static com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.PushedCommitsListenerTest.pushWithTerminal;
import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;
import static org.mockito.BDDMockito.never;
import static org.mockito.BDDMockito.willAnswer;

import com.atlassian.bitbucket.auth.AuthenticationContext;
import com.atlassian.bitbucket.commit.CommitService;
import com.atlassian.bitbucket.content.Change;
import com.atlassian.bitbucket.content.ChangeCallback;
import com.atlassian.bitbucket.content.ChangeType;
import com.atlassian.bitbucket.content.ChangesRequest;
import com.atlassian.bitbucket.content.ContentService;
import com.atlassian.bitbucket.content.ContentTreeNode;
import com.atlassian.bitbucket.content.Path;
import com.atlassian.bitbucket.hook.repository.PreRepositoryHookCommitCallback;
import com.atlassian.bitbucket.hook.repository.PreRepositoryHookContext;
import com.atlassian.bitbucket.hook.repository.RepositoryHookCommitFilter;
import com.atlassian.bitbucket.hook.repository.RepositoryHookResult;
import com.atlassian.bitbucket.hook.repository.RepositoryPushHookRequest;
import com.atlassian.bitbucket.hook.repository.StandardRepositoryHookTrigger;
import com.atlassian.bitbucket.repository.MinimalRef;
import com.atlassian.bitbucket.repository.RefChange;
import com.atlassian.bitbucket.repository.RefChangeType;
import com.atlassian.bitbucket.repository.StandardRefType;
import com.atlassian.bitbucket.scope.Scope;
import com.atlassian.bitbucket.setting.Settings;
import com.atlassian.bitbucket.setting.SettingsValidationErrors;
import com.atlassian.bitbucket.user.ApplicationUser;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings.FilesSettingsParser;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.CheckPushedFiles;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.BDDMockito;

class FilesHookTest {

    private static final FileRuleSet FILE_RULE_SET = FileRuleSet.standard();

    private final AuthenticationContext authenticationContext = mock(AuthenticationContext.class);
    private final CommitService commitService = mock(CommitService.class);
    private final ContentService contentService = mock(ContentService.class);
    private final PreRepositoryHookContext context = mock(PreRepositoryHookContext.class);
    private final SettingsValidationErrors formErrors = mock(SettingsValidationErrors.class);
    private final StringWriter terminalOutput = new StringWriter();

    private final FilesHook sut = new FilesHook(
            new CheckPushedFiles(FILE_RULE_SET),
            new FilesSettingsParser(FILE_RULE_SET),
            authenticationContext,
            commitService,
            contentService);

    @BeforeEach
    void aliceIsPushingWithDefaultSettings() {
        var alice = mock(ApplicationUser.class);
        given(alice.getName()).willReturn("Alice");
        given(authenticationContext.getCurrentUser()).willReturn(alice);
        givenHookSettings(Map.of());
    }

    private void givenHookSettings(Map<String, Object> values) {
        var hookSettings = settings(values);
        given(context.getSettings()).willReturn(hookSettings);
    }

    private Settings settings(Map<String, Object> values) {
        var settings = mock(Settings.class);
        given(settings.asMap()).willReturn(values);
        return settings;
    }

    private RepositoryPushHookRequest push(String branchName) {
        var ref = mock(MinimalRef.class);
        given(ref.getId()).willReturn("refs/heads/%s".formatted(branchName));
        given(ref.getDisplayId()).willReturn(branchName);
        given(ref.getType()).willReturn(StandardRefType.BRANCH);
        var change = mock(RefChange.class);
        given(change.getRef()).willReturn(ref);
        given(change.getType()).willReturn(RefChangeType.UPDATE);
        var push = pushWithTerminal(terminalOutput);
        given(push.getTrigger()).willReturn(StandardRepositoryHookTrigger.REPO_PUSH);
        given(push.getRefChanges()).willReturn(List.of(change));
        return push;
    }

    private void givenEveryCommitAdds(String path) {
        var change = mock(Change.class);
        var changePath = mock(Path.class);
        given(changePath.toString()).willReturn(path);
        given(change.getPath()).willReturn(changePath);
        given(change.getType()).willReturn(ChangeType.ADD);
        given(change.getNodeType()).willReturn(ContentTreeNode.Type.FILE);
        willAnswer(invocation -> {
                    ChangeCallback callback = invocation.getArgument(1);
                    callback.onChange(change);
                    return null;
                })
                .given(commitService)
                .streamChanges(any(), any());
    }

    private PreRepositoryHookCommitCallback registeredCallback() {
        var callback = ArgumentCaptor.forClass(PreRepositoryHookCommitCallback.class);
        BDDMockito.then(context)
                .should()
                .registerCommitCallback(callback.capture(), eq(RepositoryHookCommitFilter.ADDED_TO_REPOSITORY));
        return callback.getValue();
    }

    @Test
    void aCheckedBranchPushIsAcceptedNowAndTheFilesOfItsNewCommitsAreReadInItsRepository() {
        // given
        givenEveryCommitAdds(".env");
        var push = push("feature/x");

        // when
        var result = sut.preUpdate(context, push);

        // then
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        var callback = registeredCallback();
        callback.onCommitAdded(commit("refs/heads/feature/x", "feat: x", 1));
        then(callback.getResult()).matches(RepositoryHookResult::isRejected, "rejected");
        BDDMockito.then(commitService)
                .should()
                .streamChanges(
                        argThat((ChangesRequest request) -> request.getRepository() == push.getRepository()
                                && request.getUntilId().equals("abc1234def")),
                        any());
    }

    @Test
    void theHookSettingsReachTheUseCase() {
        // given
        givenHookSettings(Map.of("allowedPatterns", ".env", "maxFileSize", "x"));
        givenEveryCommitAdds(".env");
        given(contentService.getSize(any(), any(), any())).willReturn(OptionalLong.of(1));

        // when
        sut.preUpdate(context, push("feature/x"));

        // then
        var callback = registeredCallback();
        callback.onCommitAdded(commit("refs/heads/feature/x", "feat: x", 1));
        then(callback.getResult()).matches(RepositoryHookResult::isAccepted, "accepted");
    }

    @Test
    void aBypassUserIsToldTheFileChecksWereSkipped() {
        // given
        givenHookSettings(Map.of("bypassUsers", "alice"));

        // when
        sut.preUpdate(context, push("feature/x"));

        // then
        BDDMockito.then(context).should(never()).registerCommitCallback(any(), any());
        then(terminalOutput.toString()).contains("file checks skipped for Alice (bypass)");
    }

    @Test
    void aFileAddedInTheWebEditorIsCheckedAndItsRejectionShowsTheFindings() {
        // given
        givenEveryCommitAdds(".env");
        var webEdit = push("feature/x");
        given(webEdit.getTrigger()).willReturn(StandardRepositoryHookTrigger.FILE_EDIT);

        // when
        var result = sut.preUpdate(context, webEdit);
        var callback = registeredCallback();
        callback.onCommitAdded(commit("refs/heads/feature/x", "feat: x", 1));
        var verdict = callback.getResult();

        // then
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        then(verdict).matches(RepositoryHookResult::isRejected, "rejected");
        then(verdict.getVetoes().get(0).getDetailedMessage())
                .contains("error: [secrets] .env matches \".env\"")
                .contains("artifact repository")
                .doesNotContain("see above");
        then(terminalOutput.toString()).isEmpty();
    }

    @Test
    void pullRequestMergesAreNotChecked() {
        // given
        var merge = push("feature/x");
        given(merge.getTrigger()).willReturn(StandardRepositoryHookTrigger.PULL_REQUEST_MERGE);

        // when
        var result = sut.preUpdate(context, merge);

        // then
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        BDDMockito.then(context).should(never()).registerCommitCallback(any(), any());
    }

    @Test
    void aFailureWhileReadingTheSettingsAcceptsThePush() {
        // given
        given(context.getSettings()).willThrow(new IllegalStateException("settings store down"));

        // when
        var result = sut.preUpdate(context, push("feature/x"));

        // then
        then(result).matches(RepositoryHookResult::isAccepted, "accepted");
        then(terminalOutput.toString()).contains("warning: files were not checked because of an internal error");
    }

    @Test
    void aFailureAfterReadingTheSettingsRejectsThePushWhenTheHookFailsClosed() {
        // given
        givenHookSettings(Map.of("onFailure", "closed"));
        given(authenticationContext.getCurrentUser()).willThrow(new IllegalStateException("directory down"));

        // when
        var result = sut.preUpdate(context, push("feature/x"));

        // then
        then(result).matches(RepositoryHookResult::isRejected, "rejected");
        then(terminalOutput.toString()).contains("error: files were not checked because of an internal error");
    }

    @Test
    void validateReportsEveryInvalidFieldToTheForm() {
        // given
        var settings = settings(Map.of("maxFileSize", "x", "forbiddenPatterns", "[abc", "modifiedFiles", "error"));

        // when
        sut.validate(settings, formErrors, mock(Scope.class));

        // then
        BDDMockito.then(formErrors).should().addFieldError(eq("maxFileSize"), anyString());
        BDDMockito.then(formErrors).should().addFieldError(eq("forbiddenPatterns"), anyString());
        BDDMockito.then(formErrors).should().addFieldError(eq("modifiedFiles"), anyString());
    }

    @Test
    void validateAcceptsValidSettings() {
        // given
        var settings = settings(Map.of("forbiddenPatterns", "*.sql", "maxFileSize", 50, "onFailure", "closed"));

        // when
        sut.validate(settings, formErrors, mock(Scope.class));

        // then
        BDDMockito.then(formErrors).should(never()).addFieldError(anyString(), anyString());
    }
}
