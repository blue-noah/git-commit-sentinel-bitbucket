package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.mock;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleConfig;
import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.BDDMockito;

class CheckPushedFilesTest {

    private static final FilesPolicy POLICY = new FilesPolicy(
            new PushScope(PushScope.DEFAULT_BRANCH_PATTERN, Set.of("ci")),
            FileRuleConfig.defaults(),
            new PushLimits(
                    PushLimits.DEFAULT_MAX_COMMITS, PushLimits.DEFAULT_MAX_FILES, PushLimits.DEFAULT_MAX_SECONDS),
            FailureMode.OPEN);

    private final PushReport report = mock(PushReport.class);
    private final InMemoryRepositoryFiles repositoryFiles = new InMemoryRepositoryFiles();
    private final CheckPushedFiles sut = new CheckPushedFiles(FileRuleSet.standard());

    private PushedRef branch(String name) {
        return new PushedRef("refs/heads/%s".formatted(name), name, true, false);
    }

    @Test
    void aPushToACheckedBranchStartsACheckOfItsCommitsOnThatBranchOnly() {
        // given
        repositoryFiles
                .commit("c1", new ChangedFile(".env", true, Optional.empty()))
                .commit("c2", new ChangedFile(".env", true, Optional.empty()));
        var check = sut.start(
                        List.of(branch("main"), branch("feature/x")),
                        Optional.of("alice"),
                        POLICY,
                        report,
                        repositoryFiles)
                .orElseThrow();

        // when
        check.check(PushedFilesCheckTest.commit("c1", "refs/heads/main", 1));
        check.check(PushedFilesCheckTest.commit("c2", "refs/heads/feature/x", 1));
        var verdict = check.finish();

        // then
        then(verdict.commitsWithErrors()).isOne();
    }

    @Test
    void aPushWithoutCheckedBranchesHasNothingToCheck() {
        // when
        var check = sut.start(List.of(branch("main")), Optional.of("alice"), POLICY, report, repositoryFiles);

        // then
        then(check).isEmpty();
    }

    @Test
    void aBypassUserIsNotCheckedAndIsToldSo() {
        // when
        var check = sut.start(List.of(branch("feature/x")), Optional.of("CI"), POLICY, report, repositoryFiles);

        // then
        then(check).isEmpty();
        BDDMockito.then(report).should().checksSkippedFor("CI");
    }
}
