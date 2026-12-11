# Messages

Everything git-commit-sentinel-bitbucket says to the person who pushes or saves, and to the administrator who
configures it.

- **On `git push`**, each line is shown in the terminal while the push is checked, after git's `remote:` and the
  plugin's `git-commit-sentinel-bitbucket: ` prefix. If the push is rejected, Bitbucket then shows the rejection
  below them.
- **In Bitbucket's web editor**, nothing is shown while the commit is checked. If it is rejected, Bitbucket shows
  the rejection, and its details start with the same lines, without the prefix.

Values in `<angle brackets>` vary.

## Findings

For each checked commit that breaks a rule, one line names the commit, then one line per rule it breaks:

```text
<commit> on <branch>: "<first line of the commit message>"
  error: [<rule>] <message>
  warning: [<rule>] <message>
```

- `error`: the push, or the save in the web editor, is rejected.
- `warning`: it is shown, and the push or the save goes on.

Each rule's level is configurable (`off`, `warn`, `error`); the defaults are below. In a push with findings in more
than 20 commits, the first 20 are shown, then:

```text
... and <count> more commit(s) with findings, not shown
```

### Commit messages hook

| Rule | Default | Message |
|---|---|---|
| `format` | error | `header "<header>" does not match the expected format: <type>(<scope>)!: <description>` |
| `type` | error | `type "<type>" is not in the allowed list: <allowed types>` |
| `description-empty` | error | `description must not be empty` |
| `description-period` | warn | `description must not end with a period` |
| `header-length` | warn | `header is <length> characters long, exceeds the limit of <limit>` |
| `body-blank-line` | warn | `second line must be blank to separate header from body` |

### Files hook

| Rule | Default | Message |
|---|---|---|
| `secrets`, `dumps`, `build-output`, `artifacts`, `os-files`, `custom` | error | `<path> matches "<pattern>"` |
| `local-files` | warn | `<path> matches "<pattern>"` |
| `file-size` | error | `<path> is <size> MiB, above the limit of <limit> MiB` |
| `binary` | error | `<path> is a binary file, not an image` |

A file added (or copied, or renamed) takes the rule's level. A file modified is at most a warning (`modifiedFiles`),
so a file already in the repository never blocks a push. A file deleted is never reported.

## When the check does not run, or stops early

These are warnings when the hook fails open (`onFailure: open`, the default), and errors when it fails closed
(`onFailure: closed`), with the push accepted or rejected to match.

| When | Hook | Line |
|---|---|---|
| The pusher is in `bypassUsers` | both | `commit message checks skipped for <user> (bypass)`, or `file checks skipped for <user> (bypass)` |
| The hook fails | both | `<warning\|error>: <commit messages\|files> were not checked because of an internal error; the push is <accepted\|rejected>. Please tell your Bitbucket administrator.` |
| The push goes past `maxCommits`, `maxFiles` or `maxSeconds`, or a commit changes more files than Bitbucket lists (`page.max.changes`) | files | `<warning\|error>: files were not all checked: the push goes past the limits of the check (<maxCommits> commits, <maxFiles> files, <maxSeconds> seconds), or a commit changes more files than Bitbucket lists; the push is <accepted\|rejected>.` |

The bypass line is information, never a warning: the push is accepted.

## Rejections

A rejection has a title and details. On `git push`, they are printed after the findings, each line after `remote:`,
then git reports the branch as `! [remote rejected] <branch> -> <branch> (pre-receive hook declined)`. In the web
editor, Bitbucket refuses to save and shows them as the error.

| Title | When | Details |
|---|---|---|
| `Commit messages are not Conventional Commits` | a commit message breaks a rule at level `error` | on `git push`: `<count> commit(s) on feature branches have errors (see above). Reword them (git commit --amend, or git rebase -i) and push again.`; in the web editor: the findings, then `Write the commit message as <type>(<scope>): <description>, for example "fix: wrong total", and commit again.` |
| `Files that must not reach the repository` | a file breaks a rule at level `error` | on `git push`: `<count> commit(s) on checked branches add files that are not allowed (see above). Remove them from the history, not just from the last commit: for example squash the commit that deletes a file into the one that adds it (git rebase -i), then push again. Large and binary files belong in Git LFS.`; in the web editor: the findings, then `The file was not saved. Secrets belong in a secrets manager, packages and images in an artifact repository, large files in Git LFS.` |
| `Push too large to check` | a limit is passed, with `onFailure: closed` | `The push goes past what git-commit-sentinel-bitbucket checks (<maxCommits> commits, <maxFiles> files, <maxSeconds> seconds), or a commit changes more files than Bitbucket lists. Push it in smaller parts, or ask your Bitbucket administrator.` |
| `Push not checked` | the hook fails, with `onFailure: closed` | `git-commit-sentinel-bitbucket could not check this push because of an internal error. Please tell your Bitbucket administrator.` |

## Settings errors (administrators)

Saving the settings of a hook, from its form or through REST, is refused with an error on each invalid field
(HTTP 400 through REST):

| Setting | Message |
|---|---|
| a choice (`rule-<name>`, `modifiedFiles`, `onFailure`) | `Must be one of <accepted values>, got "<value>".` |
| a number (`headerMaxLength`, `maxFileSize`, `maxCommits`, `maxFiles`, `maxSeconds`) | `Must be a positive integer, got "<value>".` |
| `branchPattern` | `Invalid regular expression: <reason>` |
| `forbiddenPatterns`, `allowedPatterns` | `Invalid pattern "<pattern>": <reason>` |

A setting that is invalid when a push arrives (saved before a validation existed, for example) is logged as a warning
on the server, and its default is used.

## Characters that could deceive

Commit messages, branch names, paths and setting values are shown as written, except for characters that could
attack or deceive the reader: terminal escape sequences, carriage returns, bidirectional overrides and invisible
characters are printed as a visible `\u{...}`.
