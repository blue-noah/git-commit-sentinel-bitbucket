# 11. Files hook: forbidden paths and file size, on every new commit

## Status

Proposed: accepted once an end-to-end test shows that the Bitbucket services
below see the pushed commits during the pre-receive check, while the push is
still in quarantine.

## Context

Some files must never reach the remote: private keys and credentials, database
and memory dumps, build output, IDE and OS files, very large files. Once
pushed, a file stays in the history: every clone downloads it, and a leaked
secret is leaked for good, even if a later commit deletes it.

Example: commit A adds `lib/x.jar`, commit B runs `git rm lib/x.jar`, both are
pushed together. The tip has no jar, but A does: a check on the tip alone lets
it through. The plugin already sees every commit new to the repository
([ADR 0001](0001-push-time-enforcement.md)), one at a time.

Reading file contents costs time proportional to the push, on a path that
should stay near real time. Bitbucket 9.4's API gives what a check on names and
sizes needs without reading any content:

- `CommitService.streamChanges` (a `git diff-tree` underneath): per changed
  file, its path, the change type (`ADD`, `COPY`, `MOVE`, `MODIFY`, `DELETE`)
  and the node type (`FILE`, `SUBMODULE`).
- `ContentService.getSize`: the size of a file at a commit, read from the
  object header.

Checks on content are left to [ADR 0014](0014-content-checks-layered-by-cost.md).

What Bitbucket does natively: to be checked on 9.4 before implementation,
whether a built-in hook already rejects files by name or size, and how it
compares with this one.

## Decision

- **Which commits**: every commit new to the repository on a checked branch,
  as for commit messages; merge commits are skipped ([ADR 0006](0006-scope-push-only-skip-merges.md)).
- **Which changes**: each commit's changes against its parent, through an
  outbound port of the application, implemented with `streamChanges`.
  - `ADD`, `COPY` and `MOVE` (on the destination path): the level of the
    matching rule; renaming a forbidden file is adding it under a new name.
  - `MODIFY` of a file that matches a forbidden pattern: at most a warning,
    since the file is already in the history and blocking edits would freeze
    repositories that inherited it ([ADR 0013](0013-files-hook-configuration.md)).
  - `DELETE`: never reported, removing such a file is the goal.
  - Submodules: skipped, they carry no file.
- **Rules**, each with the `off`/`warn`/`error` levels of the commit messages
  hook ([ADR 0013](0013-files-hook-configuration.md)):
  - `secrets`: private keys and keystores, `.env` files meant for secrets,
    credential files, Terraform state.
  - `dumps`: database, heap and core dumps.
  - `build-output`: build directories, dependency directories, compiled files.
  - `local-files`: IDE, editor and OS files, logs, backups, merge leftovers.
  - `custom`: patterns added by the admin.
  - `file-size`: added or modified files above a threshold, read with
    `getSize` only for files no path rule already rejects.
- **Matching**: gitignore-style globs (`*`, `**`, `?`), implemented in `core`
  with no library ([ADR 0002](0002-no-bundled-dependencies-no-io.md)):
  - a pattern without `/` matches a file name at any depth (`*.pem`);
  - a pattern ending in `/` matches a directory name at any depth, and so every
    file below it (`node_modules/`); without the trailing `/`, a pattern never
    matches a directory, so `core` matches a file named `core`, not a `core/`
    module;
  - any other pattern with `/` matches the whole path from the repository
    root, `**/` standing for any depth (`**/.aws/credentials`);
  - matching ignores case, so `.ENV` or `ID_RSA` are not a way around it.
- **Report**: commit, path and rule, as for commit messages. A rejected push
  says to rewrite the history, not to add a commit that deletes the file: for
  example squash the commit that removes the file into the one that adds it
  (`git rebase -i`, `fixup`), so that the file disappears from both.
- **I/O on the push path**: this amends ADR 0002. The hook reads repository
  data through Bitbucket's own services (local git, no network or database
  access of its own), bounded by the limits of [ADR 0012](0012-scope-limits-and-failure-mode-per-hook.md).

## Consequences

- A forbidden file never enters the repository through `git push` on a
  checked branch, even if a later commit in the same push deletes it: the
  pre-receive rejection discards the pushed objects.
- Cost per push: one `streamChanges` per new commit, plus one `getSize` per
  added or modified file.
- Files already in the repository before the hook was enabled are untouched;
  editing them gives a warning, moving or copying them is an addition.
- Files added through the Bitbucket UI or by a pull request merge are not
  checked (ADR 0006).
