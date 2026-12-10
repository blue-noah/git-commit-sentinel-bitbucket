package com.github.bluenoah.gitcommitsentinel.bitbucket.application;

import com.github.bluenoah.gitcommitsentinel.bitbucket.domain.RuleConfig;

public record PushPolicy(PushScope scope, RuleConfig ruleConfig, FailureMode onFailure) {}
