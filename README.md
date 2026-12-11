# git-commit-sentinel-bitbucket

[![ci](https://github.com/blue-noah/git-commit-sentinel-bitbucket/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/blue-noah/git-commit-sentinel-bitbucket/actions/workflows/ci.yml)
[![codeql](https://github.com/blue-noah/git-commit-sentinel-bitbucket/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/blue-noah/git-commit-sentinel-bitbucket/actions/workflows/codeql.yml)
[![release](https://img.shields.io/github/v/release/blue-noah/git-commit-sentinel-bitbucket?sort=semver)](https://github.com/blue-noah/git-commit-sentinel-bitbucket/releases)
[![license](https://img.shields.io/github/license/blue-noah/git-commit-sentinel-bitbucket)](LICENSE)
[![quality gate](https://sonarcloud.io/api/project_badges/measure?project=blue-noah_git-commit-sentinel-bitbucket&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=blue-noah_git-commit-sentinel-bitbucket)
[![coverage](https://sonarcloud.io/api/project_badges/measure?project=blue-noah_git-commit-sentinel-bitbucket&metric=coverage)](https://sonarcloud.io/component_measures?id=blue-noah_git-commit-sentinel-bitbucket&metric=coverage)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/blue-noah/git-commit-sentinel-bitbucket/badge)](https://scorecard.dev/viewer/?uri=github.com/blue-noah/git-commit-sentinel-bitbucket)
![Java 17](https://img.shields.io/badge/Java-17-informational)
![Bitbucket Data Center 9.4](https://img.shields.io/badge/Bitbucket%20Data%20Center-9.4-informational)

A Bitbucket Data Center 9.4 plugin that checks what is pushed to feature
branches, with independently configurable `off`/`warn`/`error` levels per rule.
It has two hooks, enabled one at a time as needed
([ADR 0010](docs/adr/0010-one-plugin-one-hook-per-concern.md)):

- **Git Commit Sentinel for Bitbucket** checks commit messages against
  [Conventional Commits](https://www.conventionalcommits.org/).
- **Git Commit Sentinel for Bitbucket: files** rejects files that must never
  reach the repository: secrets, dumps, build output, oversized files and
  binary files that are not images ([files hook](#files-hook)).

The commit messages hook is the server-side twin of
[git-commit-sentinel](https://github.com/blue-noah/git-commit-sentinel) (a
client-side `commit-msg` hook): same rules, same names, same defaults. The
client hook gives feedback at commit time; this plugin enforces on push.

- **Download**: the plugin jar is attached to each [release](https://github.com/blue-noah/git-commit-sentinel-bitbucket/releases).
- **Docs site**: https://blue-noah.github.io/git-commit-sentinel-bitbucket/ — the essentials, as a short static page.
- **Design decisions**: [docs/adr](docs/adr).
- **Messages**: [docs/messages.md](docs/messages.md) — every warning, error and rejection shown to developers and
  administrators.
- **Contributing**: [CONTRIBUTING.md](CONTRIBUTING.md) — code and test conventions.
- **Security**: [SECURITY.md](SECURITY.md) — how to report a vulnerability privately.
- **Is it for you?** [Use cases](#is-it-for-you) and [FAQ](#faq).

## Is it for you?

Developers send their work to Bitbucket with `git push`, or edit a file in Bitbucket's web editor. This plugin looks
at each change before Bitbucket accepts it, and turns away the ones that break your team's rules, with a message that
says what to fix.

It fits if you run **Bitbucket Data Center 9.4** and want:

- **Commit messages everyone can read, and tools can use.** Each change carries a short message. The plugin makes
  sure it follows [Conventional Commits](https://www.conventionalcommits.org/) (`feat: add login`,
  `fix: wrong total`), so that tools such as semantic-release, release-please or commitizen can write the release
  notes and pick the next version number. It works on the server: nobody has to install anything on their computer.
- **No passwords or keys in the code.** Private keys, `.env` files, cloud and package-registry credentials, Terraform
  state: the push is refused before they reach Bitbucket. Once a secret is in git it stays in the history, and it has
  to be changed everywhere it is used. Bitbucket's own secret scanning finds secrets only after the push.
- **Build results out of the repository.** What a build makes (compiled classes, `target/`, `node_modules/`,
  executables, native libraries) is made again from the source by every build. Committed, it only weighs the
  repository down and goes out of date.
- **Packages and images in the artifact repository, not in git.** Jars, wars, Python wheels, NuGet, npm and Ruby
  packages, zip and tar archives, rpm and deb packages, installers, ISO and virtual machine disks, saved container
  images: they belong in Artifactory, Nexus or a container registry, which keep each version, its checksum and who
  may download it. Git keeps every version of every file forever, so each one committed makes every clone slower.
- **No big or binary files by mistake.** Heap and database dumps, files above a size limit (10 MiB by default),
  binary files that are not images (a Go program built for Linux, a local SQLite database), and the `.DS_Store` files
  that macOS leaves in every folder.
- **A gradual rollout across many repositories.** Turn it on once for a whole project and adjust it per repository.
  Start with warnings only, and make them errors later. All of it from the Bitbucket screens, or by script (REST).
- **Automation left alone.** Pushes from CI and release accounts are never checked (`bypassUsers`).
- **Existing work never blocked.** Only what a push adds can be refused; a file already in the repository is at most
  a warning when someone edits it.

It does not fit if you need:

- **Bitbucket Cloud**, or Bitbucket Server or Data Center before 9.4.
- **Secrets found inside any file.** A file is recognised by its name, its size and its first 8,000 bytes; the plugin
  never reads whole files looking for passwords
  ([ADR 0014](docs/adr/0014-content-checks-layered-by-cost.md)).
- **Another commit message convention**, such as a required Jira issue key: the commit messages hook checks
  Conventional Commits only.

A file edited or created in Bitbucket's web editor is checked like a push, by both hooks: if it breaks a rule,
Bitbucket refuses to save it and shows why ([ADR 0022](docs/adr/0022-web-editor-commits-are-checked.md)).

Merges are never checked, by design. Merging a pull request, or merging `main` into a branch to keep it up to date,
brings in commits that were already checked when they were pushed to their own branch; the merge commit itself has a
message that Bitbucket or git writes, not the developer
([ADR 0006](docs/adr/0006-scope-push-only-skip-merges.md)).

## What it does

On every `git push`, and on every save in Bitbucket's web editor, for each feature branch created or updated (by
default `feature/.+`, configurable), every commit **new to the repository** is checked:

```text
remote: git-commit-sentinel-bitbucket: 1a2b3c4 on feature/login: "wip: stuff"
remote: git-commit-sentinel-bitbucket:   error: [type] type "wip" is not in the allowed list: feat, fix, ...
remote: git-commit-sentinel-bitbucket: 5d6e7f8 on feature/login: "fix: the bug."
remote: git-commit-sentinel-bitbucket:   warning: [description-period] description must not end with a period
```

- Any `error` finding rejects the push; `warning`s are shown and the push proceeds. In the web editor, an `error`
  refuses the save and the rejection lists the findings. Every message is listed in [docs/messages.md](docs/messages.md).
- Merge commits, tags, branch deletions and non-feature branches are never checked.
- Bypass users (e.g. CI or release accounts) are never checked.
- Commit messages and branch names are shown as written, except for characters that could attack
  or deceive the reader (terminal escape sequences, carriage returns, bidirectional overrides,
  invisible characters): those are printed as a visible `\u{...}`.
- If the hook itself fails, the push is accepted with a warning and the error logged; set `onFailure`
  to `closed` to reject it instead ([ADR 0012](docs/adr/0012-branches-limits-and-failure-mode-per-hook.md)).

| Rule | Checks | Default |
|---|---|---|
| `format` | header matches `<type>(<scope>)!: <description>` | error |
| `type` | type is one of the allowed types | error |
| `description-empty` | description is not empty | error |
| `description-period` | description does not end with `.` | warn |
| `header-length` | header ≤ max length (default 100 characters) | warn |
| `body-blank-line` | blank line between header and body | warn |

## Configuration

The hook is **Git Commit Sentinel for Bitbucket** in *Settings → Hooks*
([ADR 0004](docs/adr/0004-project-and-repository-configuration.md)):

- **Project**: enable it once, every repository of the project (present and
  future) is checked.
- **Repository**: override the project settings, or disable the hook.

Changes apply to the next push. Blank fields and `default` levels use the
built-in defaults. A repository override replaces the project settings as a
whole: its blank fields mean the built-in defaults, not the project's values.

| Field (key) | Meaning |
|---|---|
| Feature branch regex (`branchPattern`) | Java regex matched against the whole branch name, without `refs/heads/` |
| Allowed types (`types`) | comma-separated |
| Header max length (`headerMaxLength`) | in characters |
| Rule levels (`rule-<name>`) | `default` / `off` / `warn` / `error` |
| Bypass users (`bypassUsers`) | usernames, one per line (or comma-separated); never checked |
| On failure (`onFailure`) | `default` / `open` (accept the push with a warning) / `closed` (reject it); default `open` |

### Exempting CI pushes made with an HTTP access token

A push authenticated with a project or repository HTTP access token is made by a Bitbucket *bot user*
(type `SERVICE`), e.g. `access-token-user/1/3`, shared by every token of that project or repository. Put
that name in `bypassUsers`. To find it:

```sh
curl -s -u admin "$BB/rest/access-tokens/latest/projects/PAY" | jq -r '.values[].user.name'
```

### REST (e.g. from a project-provisioning pipeline)

```sh
HOOK=com.github.bluenoah.git-commit-sentinel-bitbucket:git-commit-sentinel-bitbucket-hook

# enable on a project, with settings (omit the body's fields to use the defaults)
curl -X PUT "$BB/rest/api/1.0/projects/PAY/settings/hooks/$HOOK/enabled" \
     -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
     -d '{"types":"feat,fix,chore","rule-description-period":"error","bypassUsers":"ci-bot"}'
```

| Action | Call |
|---|---|
| Change settings | `PUT …/settings/hooks/$HOOK/settings` with the full JSON |
| Read state | `GET …/settings/hooks/$HOOK` |
| Disable | `DELETE …/settings/hooks/$HOOK/enabled` |
| Repository back to "inherit from project" | `DELETE …/repos/{slug}/settings/hooks/$HOOK` |

`…` is `/rest/api/1.0/projects/{key}` or `/rest/api/1.0/projects/{key}/repos/{slug}`.
Values can be JSON strings, numbers or booleans (`"headerMaxLength": 72` works); Bitbucket
rejects arrays, so lists are comma-separated strings (`"bypassUsers": "ci-bot,release-bot"`).
Invalid settings are rejected with `400` and the offending fields, from the UI
and from REST alike.

## Files hook

The hook is **Git Commit Sentinel for Bitbucket: files** in *Settings → Hooks*, key
`com.github.bluenoah.git-commit-sentinel-bitbucket:git-commit-sentinel-bitbucket-files-hook`; it is
configured like the commit messages hook, on the project or the repository, from the UI or REST.
On every `git push`, the files changed by every commit new to the repository on a checked branch are
checked ([ADR 0011](docs/adr/0011-files-hook-forbidden-paths-and-size.md)):

```text
remote: git-commit-sentinel-bitbucket: 1a2b3c4 on feature/login: "feat: add config"
remote: git-commit-sentinel-bitbucket:   error: [secrets] .env matches ".env"
remote: git-commit-sentinel-bitbucket:   error: [binary] lib/tool.bin is a binary file, not an image
```

- A file **added** (or copied, renamed) takes the rule's level. A file **modified** is at most a
  warning, so files already in the repository never block a push. A file **deleted** is never reported.
- A file added and deleted in the same push is still rejected: it would stay in the history. Squash
  the commit that deletes it into the one that adds it.
- When several rules match a file, the highest level is reported.
- Merge commits, submodules, tags, branch deletions and other branches are never checked.

| Rule | Checks | Default |
|---|---|---|
| `secrets` | private keys, keystores, `.env`, `.env.local`, `.env.*.local`, credential files, Terraform state | error |
| `dumps` | heap, core and database dumps | error |
| `build-output` | `target/`, `node_modules/`, `__pycache__/`, compiled files, executables, native libraries | error |
| `artifacts` | packages, archives and disk images that belong in an artifact repository: jars, wars, wheels, NuGet, npm and Ruby packages, zip, tar and 7z archives, rpm, deb and other installers, ISO and virtual machine disks | error |
| `os-files` | `.DS_Store`, `Thumbs.db`, `desktop.ini` | error |
| `local-files` | IDE and editor files, logs, backups, merge leftovers | warn |
| `custom` | the forbidden patterns you set | error |
| `file-size` | files above the max file size | error |
| `binary` | binary files (with a NUL byte in their first 8000 bytes) that are not PNG, JPEG, GIF, WebP, ICO or BMP images, recognised by their signature | error |

The files hook adds a few milliseconds per added file to a push (about 6 ms on a laptop, 30 s at the default limit
of 5,000 files); the commit messages hook adds nothing measurable. CI measures it on every commit to main: see the
[performance page](https://blue-noah.github.io/git-commit-sentinel-bitbucket/performance.html), and `e2e/perf.sh` to
measure it on your own server. With many developers pushing at once (up to 150 in CI), see the
[concurrent pushes page](https://blue-noah.github.io/git-commit-sentinel-bitbucket/concurrency.html) and `e2e/load.sh`.

The built-in patterns are listed in [ADR 0013](docs/adr/0013-files-hook-configuration.md),
[ADR 0016](docs/adr/0016-files-hook-os-files-rule.md) and [ADR 0020](docs/adr/0020-files-hook-artifacts-rule.md).
Patterns are gitignore-style globs, case-insensitive: a name without `/` matches at any depth,
a trailing `/` matches a directory at any depth, any other `/` anchors the pattern at the root,
`**/` matches any depth. `*.pub` and the Gradle and Maven wrapper jars are always allowed.

| Field (key) | Meaning |
|---|---|
| Checked branch regex (`branchPattern`) | as for the commit messages hook; default `feature/.+` |
| Rule levels (`rule-<name>`) | `default` / `off` / `warn` / `error` |
| Modified files (`modifiedFiles`) | `default` / `off` / `warn`: the level of edits to a file that breaks a rule; default `warn` |
| Forbidden patterns (`forbiddenPatterns`) | globs, one per line, reported by the `custom` rule |
| Allowed patterns (`allowedPatterns`) | globs, one per line, exempt from every rule but `file-size`; added to the built-in ones |
| Max file size (`maxFileSize`) | MiB; default 10 |
| Max commits / files per push (`maxCommits`, `maxFiles`) | past either, or past the changes Bitbucket lists per commit (`page.max.changes`, default 1000), the push is not all checked and is handled as a failure (see `onFailure`); errors found before still reject; defaults 500 and 5000 |
| Max seconds per push (`maxSeconds`) | the time spent checking a push; past it, the rest is not checked and the push is handled as a failure, as above, so that a slow push never holds one of Bitbucket's git operations for long; default 30 |
| Bypass users (`bypassUsers`) | usernames, one per line (or comma-separated); never checked |
| On failure (`onFailure`) | `default` / `open` / `closed`; default `open` |

Only the size and the first 8000 bytes of an added file are read, never the whole file
([ADR 0015](docs/adr/0015-files-hook-binary-files-other-than-images.md)).

## FAQ

**Are commits already in the repository checked?**
No. Only commits new to the repository, pushed to a checked branch. Enabling the hook never blocks work already
pushed.

**A push was rejected: how does the developer fix it?**
Rewrite the offending commits (`git commit --amend`, or `git rebase -i` to reword a message or drop a file) and push
again; a branch already pushed needs `git push --force-with-lease`. Deleting the file in a new commit is not enough:
it would stay in the history.

**Which branches are checked?**
`feature/.+` by default. `branchPattern` is a Java regex on the whole branch name: `(feature|bugfix|hotfix)/.+` for
several prefixes, `.+` for every branch. Tags, merge commits and branch deletions are never checked.

**The build needs a jar, a zip or another package: how do I commit it?**
Publish it to the artifact repository (Artifactory, Nexus, a registry) and let the build download it: that is what the
`artifacts` rule asks for. If it must stay in git, add it to `allowedPatterns`, or set `rule-artifacts` to `warn`.

**A legitimate file is rejected (a test keystore, a vendored jar): what do I do?**
Add it to `allowedPatterns` (gitignore-style globs, one per line) on the project or the repository: it is exempt from
every rule but `file-size`. Or set that rule to `warn` or `off` where it does not apply.

**How do I let CI or release pushes through?**
Put their usernames in `bypassUsers`. Pushes made with an HTTP access token come from a bot user: see
[Exempting CI pushes](#exempting-ci-pushes-made-with-an-http-access-token).

**How much does it slow a push down?**
The commit messages hook, nothing measurable. The files hook, a few milliseconds per added file. Measured on every
commit to main, for one push and for up to 150 developers pushing at once:
[one push](https://blue-noah.github.io/git-commit-sentinel-bitbucket/performance.html),
[concurrent pushes](https://blue-noah.github.io/git-commit-sentinel-bitbucket/concurrency.html).

**What happens if the hook fails, or a push is too large to check?**
The push is accepted with a warning and the error is logged (`onFailure: open`, the default); with
`onFailure: closed` it is rejected. A push past `maxCommits` (500), `maxFiles` (5,000) or `maxSeconds` (30) is
handled the same way; errors found before the limit still reject it.

**Can a slow push freeze Bitbucket?**
No. Bitbucket runs a limited number of git operations at once, and a push holds one while the hooks run. The files
hook stops checking after `maxSeconds` (30 by default), whatever the size of the push or the load of the server
([ADR 0021](docs/adr/0021-files-hook-time-limit.md)); it never interrupts a read in progress, so it can go past
the limit by one read at most.

**Does it read file contents, or send anything anywhere?**
It reads only the size and the first 8000 bytes of added files, never a whole file. It stores nothing and makes no
network call: it uses only Bitbucket's own APIs, with no third-party library.

**Does it work on a Data Center cluster?**
It is declared Data Center compatible, and its settings are Bitbucket's own hook settings, the same on every node.
Its end-to-end tests run on a single node.

**Do developers need the client hook?**
No. [git-commit-sentinel](https://github.com/blue-noah/git-commit-sentinel), the client-side `commit-msg` hook with the
same rules, only gives earlier feedback: at commit time instead of at push time.

**How do I turn it off quickly?**
Disable the hook on the project or the repository (*Settings → Hooks*, or `DELETE …/settings/hooks/$HOOK/enabled`), or
disable the app in *Administration → Manage apps*. Nothing else changes in the repositories.

## Build & test

Requires JDK 17 or 21 (`sdk env` picks it up from `.sdkmanrc`) and Maven; no
Atlassian SDK needed.

Two Maven modules, built in parallel (`-T1C` in `.mvn/maven.config`):

- `core/`: the rules and the push check, plain Java with no dependencies, independent of the Bitbucket version.
- `bitbucket-dc-9/`: the Bitbucket Data Center 9 plugin: its adapters, embedding `core`.

```sh
mvn spotless:apply                                  # format the code (palantir-java-format)
mvn verify                                          # format check, tests, JaCoCo coverage check, plugin jar
mvn verify org.pitest:pitest-maven:mutationCoverage # the same, plus mutation testing
```

The plugin jar is `bitbucket-dc-9/target/git-commit-sentinel-bitbucket-dc-9-<version>.jar`.

Formatting is [palantir-java-format](https://github.com/palantir/palantir-java-format), applied by
[Spotless](https://github.com/diffplug/spotless): `verify` fails on unformatted code, `spotless:apply`
fixes it.

Both test quality gates are at **100%** and fail the build below it (CI runs both):

- **Coverage** (JaCoCo): instructions, lines and branches, per module: each module's own tests cover
  it all. Report: `<module>/target/site/jacoco/index.html`.
- **Mutation score** (PIT, `STRONGER` mutators): every mutant must be killed by an assertion.
  Report: `<module>/target/pit-reports/index.html`.

### End-to-end tests, on a real Bitbucket

```sh
mvn package -DskipTests && e2e/run.sh   # Bitbucket 9.4.13, the version the plugin is built against
BITBUCKET_VERSION=9.4.26 e2e/run.sh     # any other release
KEEP=1 e2e/run.sh                       # leave it running: http://localhost:7990 (admin/admin)
```

`e2e/run.sh` starts Atlassian's official image (`atlassian/bitbucket`, which ships its own JDK and a
git that release supports: 2.47.3 in 9.4.13) as a pod (`podman kube play e2e/bitbucket-pod.yaml`),
installs the plugin through the REST API as an admin would, runs `e2e/e2e.sh` and removes the pod.

- Needs Podman, with at least **4 GiB** of memory for its machine on macOS
  (`podman machine set --memory 4096`).
- The license is Atlassian's public [timebomb license](https://developer.atlassian.com/platform/marketplace/timebomb-licenses-for-testing-server-apps/)
  for Bitbucket Data Center (`e2e/timebomb-license.yaml`): it expires 3 hours after *each* Bitbucket
  start, so every run gets a fresh one. Nothing to renew.
- The bundled code search (OpenSearch) is off: the tests don't need it, and it doesn't fit in 4 GiB.
- CI runs them on 9.4.13 (production) and on 9.4.26 (latest 9.4 patch), to catch a patch that
  changes behaviour before upgrading.

## Install

Upload `git-commit-sentinel-bitbucket-dc-9-<version>.jar`, from the [latest
release](https://github.com/blue-noah/git-commit-sentinel-bitbucket/releases) (checksum in `SHA256SUMS.txt`),
from *Administration → Manage apps → Upload app*. Recent Bitbucket releases disable uploading apps by default ("Plugins cannot be
installed via upload"): start Bitbucket with `-Dupm.plugin.upload.enabled=true` (e.g. in
`JVM_SUPPORT_RECOMMENDED_ARGS`) to allow it, as `e2e/bitbucket-pod.yaml` does.

## Release

Push a tag `vX.Y.Z`: CI sets the version, runs every check (format, tests, coverage, mutation testing) and
publishes a GitHub release with the jar and its SHA-256.

## Design

- [docs/adr](docs/adr) — why it's built this way.
Hexagonal architecture ([ADR 0007](docs/adr/0007-hexagonal-architecture.md)), dependencies pointing inwards only,
split into Maven modules ([ADR 0008](docs/adr/0008-core-and-bitbucket-plugin-modules.md)):

- `core/`
  - `domain` — the rules, plain Java.
  - `application` — the push check use cases, the `PushReport` port they tell the developer through, and the
    `RepositoryFiles` port the files check reads changed files through.
- `bitbucket-dc-9/`
  - `adapter.inbound` — where Bitbucket calls in: the repository hooks, the stream of pushed commits, the hook settings.
  - `adapter.outbound` — where the application calls out: the pusher's terminal, implementing `PushReport`, and the
    repository's files, implementing `RepositoryFiles`.
  - `adapter.text` — untrusted text on its way out (terminal, log, form), its control characters made visible.

No third-party libraries bundled: the plugin jar embeds only `core`, and uses the APIs Bitbucket provides.

## License

[MIT](LICENSE)
