package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import com.atlassian.bitbucket.auth.AuthenticationContext;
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
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound.settings.SettingsParser;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.CheckedSubject;
import com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound.PusherTerminal;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.CheckPush;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.FailureMode;
import com.github.bluenoah.gitcommitsentinel.bitbucket.application.PushPolicy;
import javax.annotation.Nonnull;
import javax.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bitbucket's entry point for the commit messages hook, called once per push, before any commit is read. From the refs
 * the push changes, it asks {@link CheckPush} whether there is anything to check and, if so, registers a
 * {@link PushedCommitsListener} for the push's new commits. Rejecting is up to the listener, except when the check
 * cannot start and the hook settings say to fail closed. It also validates the hook settings form.
 */
public class ConventionalCommitsHook implements PreRepositoryHook<RepositoryPushHookRequest>, SettingsValidator {

    private static final Logger log = LoggerFactory.getLogger(ConventionalCommitsHook.class);

    private final CheckPush checkPush;
    private final SettingsParser settingsParser;
    private final AuthenticationContext authenticationContext;
    private final PushTranslation pushTranslation = new PushTranslation();
    private final HookResults hookResults = new HookResults();

    @Inject
    public ConventionalCommitsHook(
            CheckPush checkPush,
            SettingsParser settingsParser,
            @ComponentImport AuthenticationContext authenticationContext) {
        this.checkPush = checkPush;
        this.settingsParser = settingsParser;
        this.authenticationContext = authenticationContext;
    }

    @Nonnull
    @Override
    public RepositoryHookResult preUpdate(
            @Nonnull PreRepositoryHookContext context, @Nonnull RepositoryPushHookRequest push) {
        var pusherTerminal = PusherTerminal.of(push, CheckedSubject.COMMIT_MESSAGES);
        var onFailure = FailureMode.OPEN;
        try {
            if (pushTranslation.isGitPush(push)) {
                var policy = pushPolicy(context, push);
                onFailure = policy.onFailure();
                checkPush
                        .start(
                                pushTranslation.pushedRefs(push),
                                pushTranslation.pusherName(authenticationContext),
                                policy,
                                pusherTerminal)
                        .ifPresent(pushedCommitsCheck -> context.registerCommitCallback(
                                new PushedCommitsListener(pushedCommitsCheck, pusherTerminal, policy.onFailure()),
                                RepositoryHookCommitFilter.ADDED_TO_REPOSITORY));
            }
            return RepositoryHookResult.accepted();
        } catch (RuntimeException e) {
            log.error(
                    "git-commit-sentinel-bitbucket failed on a push to {} (onFailure: {})",
                    pushTranslation.repositoryName(push),
                    onFailure,
                    e);
            return hookResults.afterInternalError(onFailure, pusherTerminal);
        }
    }

    @Override
    public void validate(@Nonnull Settings settings, @Nonnull SettingsValidationErrors errors, @Nonnull Scope scope) {
        settingsParser.pushPolicy(settings.asMap(), errors::addFieldError);
    }

    private PushPolicy pushPolicy(PreRepositoryHookContext context, RepositoryPushHookRequest push) {
        return settingsParser.pushPolicy(
                context.getSettings().asMap(),
                (key, problem) -> log.warn(
                        "Ignoring invalid git-commit-sentinel-bitbucket setting {} on {}: {}",
                        key,
                        pushTranslation.repositoryName(push),
                        problem));
    }
}
