# 13. Files hook configuration: rules, patterns and levels

## Status

Accepted

## Context

Which files are unwanted depends on the team: a `.vscode/` folder can be shared
on purpose, a test needs a fake private key, a build needs
`gradle-wrapper.jar`. Built-in defaults make the hook useful as soon as it is
enabled; every default needs a way out.

## Decision

Settings of the files hook, with the semantics of ADR 0004 (project, repository
override, blank means default):

| Field (key) | Meaning | Default |
|---|---|---|
| Branch regex (`branchPattern`) | as in [ADR 0012](0012-scope-limits-and-failure-mode-per-hook.md) | `feature/.+` |
| Rule levels (`rule-<name>`) | `default` / `off` / `warn` / `error`, per rule of [ADR 0011](0011-files-hook-forbidden-paths-and-size.md) | below |
| Modified files (`modifiedFiles`) | `off` / `warn`, level for edits to a file that matches a forbidden pattern | `warn` |
| Forbidden patterns (`forbiddenPatterns`) | globs, one per line, rule `custom` | none |
| Allowed patterns (`allowedPatterns`) | globs, one per line, exempt from every path rule | below |
| Max file size (`maxFileSize`) | MiB | 10 |
| Max commits / files (`maxCommits`, `maxFiles`) | per push, ADR 0012 | 500 / 5000 |
| On failure (`onFailure`) | `open` / `closed`, ADR 0012 | `open` |
| Bypass users (`bypassUsers`) | as for commit messages | none |

Default levels and patterns:

| Rule | Level | Patterns |
|---|---|---|
| `secrets` | error | `id_rsa`, `id_dsa`, `id_ecdsa`, `id_ed25519`, `*.pem`, `*.key`, `*.ppk`, `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, `*.kdbx`, `.env`, `.env.local`, `.env.*.local`, `credentials.json`, `**/.aws/credentials`, `.netrc`, `_netrc`, `.git-credentials`, `.htpasswd`, `.pypirc`, `*.tfstate`, `*.tfstate.*` |
| `dumps` | error | `*.hprof`, `core`, `core.[0-9]*`, `*.dump` |
| `build-output` | error | `target/`, `node_modules/`, `__pycache__/`, `.gradle/`, `.venv/`, `venv/`, `*.class`, `*.pyc`, `*.o`, `*.so`, `*.dylib`, `*.jar`, `*.war`, `*.ear` |
| `local-files` | warn | `.DS_Store`, `Thumbs.db`, `desktop.ini`, `*.swp`, `*~`, `.idea/`, `*.iml`, `*.local.*`, `*.log`, `*.bak`, `*.orig`, `*.rej` |
| `custom` | error | `forbiddenPatterns` |
| `file-size` | error | above `maxFileSize` |

Default allowed patterns: `**/gradle/wrapper/gradle-wrapper.jar`,
`**/.mvn/wrapper/maven-wrapper.jar`.

- The built-in patterns are fixed in code: a rule can be turned off or
  lowered, and a path carved out with `allowedPatterns`, but the lists are not
  edited. A changed default is a new release, with its changelog.
- `allowedPatterns` wins over every path rule, built-in or custom. It does not
  exempt from `file-size`, which has its own threshold.
- `modifiedFiles` can never reject a push: edits to a file already in the
  history are at most a warning ([ADR 0011](0011-files-hook-forbidden-paths-and-size.md)).
- Patterns and numbers are validated when the settings are saved, from the UI
  or the REST API, as for the commit messages hook.
- `allowedPatterns` adds to the default allowed patterns, it does not replace
  them: allowing one more path never takes away another exception. The other
  fields replace their default when set, as in ADR 0004.
- `.env` files: only the ones meant to hold secrets are forbidden: `.env`,
  `.env.local` and `.env.<mode>.local`. Frameworks such as Vite and Next.js
  commit `.env.development` and `.env.production` on purpose, with values that
  are not secret, and `.env.example`-style templates are meant to be shared.

## Consequences

- The hook is useful with no setting at all; most teams only add allowed or
  forbidden patterns.
- Admins cannot remove one built-in pattern from a rule; they allow the paths
  they need instead, which states the exception where it applies.
- `*.sql` is not a default: migrations are SQL files kept in the repository on
  purpose. Teams that want it add it to `forbiddenPatterns`.
- `.npmrc` is not a default either: a project-level `.npmrc` usually holds the
  registry, not a token.
- `dist/`, `build/` and `out/` are not defaults: a JavaScript GitHub Action must
  commit `dist/`, and many projects keep hand-written scripts in `build/`.
- `*.tfvars` is not a default: it usually holds parameters (region, sizes); the
  dangerous Terraform file is `*.tfstate`.
- Logs, backups and merge leftovers are `local-files`, a warning: committed by
  mistake they are clutter, not a leak, and logs are common test fixtures.
- A `.env.production` holding real secrets gets through: the price of not
  blocking frameworks that commit it on purpose. Teams that never commit any
  `.env` file add `.env.*` to `forbiddenPatterns`.
- Symfony commits `.env` with its defaults: Symfony teams add `.env` to
  `allowedPatterns`.
