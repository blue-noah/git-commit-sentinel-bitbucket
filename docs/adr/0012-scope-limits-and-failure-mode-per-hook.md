# 12. Scope, limits and failure mode, per hook

## Status

Accepted

## Context

With one hook per concern ([ADR 0010](0010-one-plugin-one-hook-per-concern.md)),
three choices the commit messages hook made once for all become choices per
hook:

- **Which branches**: commit messages matter on feature branches; files may
  matter on every branch, a secret on `main` being worse than on a feature
  branch.
- **How much work per push**: checking a commit message is a few regex
  matches; checking files reads the repository for each commit and file
  ([ADR 0011](0011-files-hook-forbidden-paths-and-size.md)). A push of an
  imported history, with thousands of commits, must not stall.
- **What a failure means**: failing open ([ADR 0005](0005-fail-open.md)) is
  right for commit messages; for secrets some teams would rather block a push
  than let it through unchecked.

## Decision

- **Branches**: each hook has its own branch regex (`branchPattern`); the
  default is `feature/.+` for every hook.
- **Limits**: the files hook checks at most `maxCommits` commits (default 500)
  and `maxFiles` changed files (default 5000) per push. Past a limit the hook
  stops reading and handles the rest of the push as it handles an internal
  failure, below. Errors found before the limit still reject the push.
- **Failure mode**: each hook has an `onFailure` setting, `open` (default) or
  `closed`. This supersedes ADR 0005, whose behaviour stays the default.
  - `open`: the push is accepted with a `remote:` warning, as today.
  - `closed`: the push is rejected, with a message asking the developer to
    tell their administrator.
  - In both cases the failure is logged at `ERROR` with the repository.
- **Bypass users**: still never checked, whatever the failure mode. They are
  the way out when a hook fails closed, besides disabling the hook.

## Consequences

- An admin can protect `main` against forbidden files without applying the
  commit message rules to it.
- With `closed`, a plugin bug or a push past the limits stops a team until an
  admin acts (bypass user, higher limits, hook disabled): the choice is
  explicit and per hook.
- A push past the limits on a hook that fails open is partly unchecked; the
  developer and the logs say so.
