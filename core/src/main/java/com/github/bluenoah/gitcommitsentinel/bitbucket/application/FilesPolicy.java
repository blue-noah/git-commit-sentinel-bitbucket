package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.FileRuleConfig;

public record FilesPolicy(PushScope scope, FileRuleConfig fileRuleConfig, PushLimits limits, FailureMode onFailure) {}
