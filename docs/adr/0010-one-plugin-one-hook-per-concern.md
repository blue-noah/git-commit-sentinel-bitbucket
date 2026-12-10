# 10. One plugin, one hook per concern

## Status

Accepted

## Context

The plugin checks more than commit messages, starting with files
([ADR 0011](0011-files-hook-forbidden-paths-and-size.md)).

## Decision

- One plugin jar; each concern is its own repository hook, enabled and
  configured on its own as in [ADR 0004](0004-project-and-repository-configuration.md),
  which this amends.
- Product name, plugin key, and the commit messages hook's key
  (`git-commit-sentinel-bitbucket-hook`) and name (*Git Commit Sentinel for
  Bitbucket*) do not change.
- Files hook: key `git-commit-sentinel-bitbucket-files-hook`, name *Git Commit
  Sentinel for Bitbucket: files*.
- Code common to the hooks is shared, not copied.
- The parity of [ADR 0003](0003-rule-parity-with-client-hook.md) covers the
  commit messages hook only.
- Each hook's ADR states what Bitbucket already does natively for its concern.

## Consequences

- Settings are per hook: a value both need (bypass users, branch regex) is
  entered in both.
