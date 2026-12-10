# 13. Files hook configuration

## Status

Accepted

## Context

The files hook ([ADR 0011](0011-files-hook-forbidden-paths-and-size.md)) must
work with no setting, and let each team adapt it.

## Decision

Settings, with the semantics of [ADR 0004](0004-project-and-repository-configuration.md):

| Key | Meaning | Default |
|---|---|---|
| `branchPattern` | branch regex | `feature/.+` |
| `rule-<name>` | `default` / `off` / `warn` / `error` | below |
| `modifiedFiles` | `off` / `warn`, for edits | `warn` |
| `forbiddenPatterns` | globs, one per line, rule `custom` | none |
| `allowedPatterns` | globs, one per line, exempt from path rules, added to the defaults | below |
| `maxFileSize` | MiB | 10 |
| `maxCommits` / `maxFiles` | per push | 500 / 5000 |
| `onFailure` | `open` / `closed` | `open` |
| `bypassUsers` | never checked | none |

| Rule | Level | Patterns |
|---|---|---|
| `secrets` | error | `id_rsa*`, `id_dsa*`, `id_ecdsa*`, `id_ed25519*`, `*.pem`, `*.key`, `*.ppk`, `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, `*.kdbx`, `.env`, `.env.local`, `.env.*.local`, `credentials.json`, `**/.aws/credentials`, `.netrc`, `_netrc`, `.git-credentials`, `.htpasswd`, `.pypirc`, `*.tfstate`, `*.tfstate.*` |
| `dumps` | error | `*.hprof`, `core`, `core.[0-9]*`, `*.dump` |
| `build-output` | error | `target/`, `node_modules/`, `__pycache__/`, `.gradle/`, `.venv/`, `venv/`, `*.class`, `*.pyc`, `*.o`, `*.so`, `*.dylib`, `*.jar`, `*.war`, `*.ear` |
| `local-files` | warn | `.DS_Store`, `Thumbs.db`, `desktop.ini`, `*.swp`, `*~`, `.idea/`, `*.iml`, `*.local.*`, `*.log`, `*.bak`, `*.orig`, `*.rej` |
| `custom` | error | `forbiddenPatterns` |
| `file-size` | error | above `maxFileSize` |

Default allowed patterns: `*.pub`, `**/gradle/wrapper/gradle-wrapper.jar`,
`**/.mvn/wrapper/maven-wrapper.jar`.

- Built-in patterns are fixed in code; a rule can be lowered or turned off,
  and a path allowed.
- `allowedPatterns` does not exempt from `file-size`.
- Settings are validated on save.

## Consequences

- A changed default ships with a release and its changelog.
