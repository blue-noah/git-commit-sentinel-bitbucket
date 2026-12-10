package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

public enum CheckedSubject {
    COMMIT_MESSAGES("commit message checks", "commit messages"),
    FILES("file checks", "files");

    private final String checks;
    private final String checked;

    CheckedSubject(String checks, String checked) {
        this.checks = checks;
        this.checked = checked;
    }

    String checks() {
        return checks;
    }

    String checked() {
        return checked;
    }
}
