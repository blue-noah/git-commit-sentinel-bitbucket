package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.inbound;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.mock;

import com.atlassian.bitbucket.hook.repository.RepositoryPushHookRequest;
import com.atlassian.bitbucket.project.Project;
import com.atlassian.bitbucket.repository.Repository;
import org.junit.jupiter.api.Test;

class PushTranslationTest {

    private final PushTranslation sut = new PushTranslation();

    @Test
    void theRepositoryOfAPushIsNamedByItsProjectKeyAndSlug() {
        // given
        var project = mock(Project.class);
        given(project.getKey()).willReturn("PAY");
        var repository = mock(Repository.class);
        given(repository.getProject()).willReturn(project);
        given(repository.getSlug()).willReturn("billing");
        var push = mock(RepositoryPushHookRequest.class);
        given(push.getRepository()).willReturn(repository);

        // when
        var name = sut.repositoryName(push);

        // then
        then(name).isEqualTo("PAY/billing");
    }
}
