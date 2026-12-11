# Architecture Decision Records

One file per significant decision, in the standard [ADR
format](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions)
(Nygard): Status, Context, Decision, Consequences. Never edited after
acceptance — a changed decision gets a new ADR that supersedes the old one.
Renamed code (classes, packages, modules) is corrected in place: it changes
no decision.

| ADR | Decision |
|---|---|
| [0001](0001-push-time-enforcement.md) | Enforce at push time, on commits new to the repository |
| [0002](0002-no-bundled-dependencies-no-io.md) | No bundled libraries, no I/O on the push path |
| [0003](0003-rule-parity-with-client-hook.md) | Same rules, names and levels as git-commit-sentinel |
| [0004](0004-project-and-repository-configuration.md) | Configuration per project and repository, through Bitbucket's hook settings |
| [0005](0005-fail-open.md) | Fail open on internal errors |
| [0006](0006-scope-push-only-skip-merges.md) | Only `git push`; merge commits are never checked |
| [0007](0007-hexagonal-architecture.md) | Hexagonal architecture |
| [0008](0008-core-and-bitbucket-plugin-modules.md) | A core module and a Bitbucket plugin module |
| [0009](0009-testing-strategy-and-quality-gates.md) | Testing strategy and quality gates |
| [0010](0010-one-plugin-one-hook-per-concern.md) | One plugin, one hook per concern (amends 0004) |
| [0011](0011-files-hook-forbidden-paths-and-size.md) | Files hook: forbidden paths and file size (amends 0001, 0002) |
| [0012](0012-branches-limits-and-failure-mode-per-hook.md) | Branches, limits and failure mode, per hook (supersedes 0005) |
| [0013](0013-files-hook-configuration.md) | Files hook configuration |
| [0014](0014-content-checks-layered-by-cost.md) | Content checks, layered by cost |
| [0015](0015-files-hook-binary-files-other-than-images.md) | Files hook: binary files other than images |
| [0016](0016-files-hook-os-files-rule.md) | Files hook: operating system files are an error (amends 0013) |
| [0017](0017-push-timings-on-every-ci-run.md) | Push timings on every CI run |
| [0018](0018-files-hook-first-bytes-before-size.md) | Files hook: first bytes before the size (amends 0014) |
| [0019](0019-concurrent-pushes-on-main.md) | Concurrent pushes measured on main |
| [0020](0020-files-hook-artifacts-rule.md) | Files hook: packages and images belong in an artifact repository (amends 0013) |
| [0021](0021-files-hook-time-limit.md) | Files hook: a time limit per push (amends 0012) |
| [0022](0022-web-editor-commits-are-checked.md) | Commits made in the web editor are checked (amends 0006) |
| [0023](0023-files-hook-each-content-read-once.md) | Files hook: each content read once per push, changes listed without comments (amends 0018) |
| [0024](0024-concurrent-pushes-up-to-150-in-ci.md) | Concurrent pushes: up to 150 developers in CI (amends 0019) |
