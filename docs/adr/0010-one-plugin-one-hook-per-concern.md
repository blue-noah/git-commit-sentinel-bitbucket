# 10. One plugin, one hook per concern

## Status

Accepted

## Context

The plugin has one repository hook, which checks commit messages against
Conventional Commits ([ADR 0004](0004-project-and-repository-configuration.md)).
The next concern is the files a push adds ([ADR 0011](0011-files-hook-forbidden-paths-and-size.md)),
and more may follow.

Three shapes were considered:

- **More settings on the existing hook**: one switch turns on checks that have
  nothing in common, and every repository that wants one concern carries the
  settings of all of them.
- **One plugin per concern**: one more jar to build, release and install, for
  code that shares the push handling, the settings parsing and the report.
- **One plugin, one hook per concern**: each concern is enabled and configured
  on its own, from the same jar.

## Decision

- One plugin jar. Each concern is its own `repository-hook` module, with
  project and repository scope, enabled and configured independently: the
  semantics of ADR 0004 apply to each hook on its own.
- The product keeps its name, `git-commit-sentinel-bitbucket`: plugin key,
  artifact, jar and repository are unchanged.
- The commit messages hook is unchanged: key `git-commit-sentinel-bitbucket-hook`
  and name *Git Commit Sentinel for Bitbucket*, so existing installations keep
  their settings and find the hook where it was.
- The files hook is `git-commit-sentinel-bitbucket-files-hook`, named
  *Git Commit Sentinel for Bitbucket: files*.
- What is not specific to a concern (which refs and commits are checked, bypass
  users, the report to the pusher, fail-open) is shared code in `core` and the
  adapters, not copied per hook.
- The parity with git-commit-sentinel ([ADR 0003](0003-rule-parity-with-client-hook.md))
  covers the commit messages hook only. Another hook gets a client-side twin
  only if a later ADR decides so.
- Before a concern becomes a hook, its ADR records what Bitbucket Data Center
  already does natively for it, and why the hook is still worth having.

## Consequences

- Admins enable only what they need, per project or repository.
- Settings are not shared between hooks: a bypass user or a branch regex that
  applies to both is entered in both.
- Each enabled hook handles the push on its own: two hooks mean two passes over
  the new commits.
- The README and the docs site are organised per hook.
