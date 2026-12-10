package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.auth.AuthenticationContext;
import com.atlassian.bitbucket.commit.CommitService;
import com.atlassian.bitbucket.content.ContentService;
import com.atlassian.bitbucket.hook.repository.PreRepositoryHook;
import com.atlassian.bitbucket.hook.repository.PreRepositoryHookContext;
import com.atlassian.bitbucket.hook.repository.RepositoryHookCommitFilter;
import com.atlassian.bitbucket.hook.repository.RepositoryHookResult;
import com.atlassian.bitbucket.hook.repository.RepositoryPushHookRequest;
import com.atlassian.bitbucket.scope.Scope;
import com.atlassian.bitbucket.setting.Settings;
import com.atlassian.bitbucket.setting.SettingsValidationErrors;
import com.atlassian.bitbucket.setting.SettingsValidator;
import com.atlassian.plugin.spring.scanner.annotation.imports.ComponentImport;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings.FilesSettingsParser;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.BitbucketRepositoryFiles;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.CheckedSubject;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.PusherTerminal;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.CheckPushedFiles;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FilesPolicy;
import javax.annotation.Nonnull;
import javax.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bitbucket's entry point for the files hook, called once per push, before any commit is read. From the refs the push
 * changes, it asks {@link CheckPushedFiles} whether there is anything to check and, if so, registers a
 * {@link PushedFilesListener} for the push's new commits, with access to the repository's files. Rejecting is up to the
 * listener, except when the check cannot start and the hook settings say to fail closed. It also validates the hook
 * settings form.
 */
public class FilesHook implements PreRepositoryHook<RepositoryPushHookRequest>, SettingsValidator {

    private static final Logger log = LoggerFactory.getLogger(FilesHook.class);

    private final CheckPushedFiles checkPushedFiles;
    private final FilesSettingsParser filesSettingsParser;
    private final AuthenticationContext authenticationContext;
    private final CommitService commitService;
    private final ContentService contentService;
    private final PushTranslation pushTranslation = new PushTranslation();
    private final HookResults hookResults = new HookResults();

    @Inject
    public FilesHook(
            CheckPushedFiles checkPushedFiles,
            FilesSettingsParser filesSettingsParser,
            @ComponentImport AuthenticationContext authenticationContext,
            @ComponentImport CommitService commitService,
            @ComponentImport ContentService contentService) {
        this.checkPushedFiles = checkPushedFiles;
        this.filesSettingsParser = filesSettingsParser;
        this.authenticationContext = authenticationContext;
        this.commitService = commitService;
        this.contentService = contentService;
    }

    @Nonnull
    @Override
    public RepositoryHookResult preUpdate(
            @Nonnull PreRepositoryHookContext context, @Nonnull RepositoryPushHookRequest push) {
        var pusherTerminal = PusherTerminal.of(push, CheckedSubject.FILES);
        var onFailure = FailureMode.OPEN;
        try {
            if (pushTranslation.isGitPush(push)) {
                var policy = filesPolicy(context, push);
                onFailure = policy.onFailure();
                checkPushedFiles
                        .start(
                                pushTranslation.pushedRefs(push),
                                pushTranslation.pusherName(authenticationContext),
                                policy,
                                pusherTerminal,
                                new BitbucketRepositoryFiles(commitService, contentService, push.getRepository()))
                        .ifPresent(pushedFilesCheck -> context.registerCommitCallback(
                                new PushedFilesListener(pushedFilesCheck, pusherTerminal, policy),
                                RepositoryHookCommitFilter.ADDED_TO_REPOSITORY));
            }
            return RepositoryHookResult.accepted();
        } catch (RuntimeException e) {
            log.error(
                    "git-commit-sentinel-bitbucket failed checking the files of a push to {} (onFailure: {})",
                    pushTranslation.repositoryName(push),
                    onFailure,
                    e);
            return hookResults.afterInternalError(onFailure, pusherTerminal);
        }
    }

    @Override
    public void validate(@Nonnull Settings settings, @Nonnull SettingsValidationErrors errors, @Nonnull Scope scope) {
        filesSettingsParser.filesPolicy(settings.asMap(), errors::addFieldError);
    }

    private FilesPolicy filesPolicy(PreRepositoryHookContext context, RepositoryPushHookRequest push) {
        return filesSettingsParser.filesPolicy(
                context.getSettings().asMap(),
                (key, problem) -> log.warn(
                        "Ignoring invalid git-commit-sentinel-bitbucket files setting {} on {}: {}",
                        key,
                        pushTranslation.repositoryName(push),
                        problem));
    }
}
