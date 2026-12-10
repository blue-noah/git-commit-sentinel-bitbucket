package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.util.OptionalLong;

public interface FileContent {

    OptionalLong size();

    FileHead head();
}
