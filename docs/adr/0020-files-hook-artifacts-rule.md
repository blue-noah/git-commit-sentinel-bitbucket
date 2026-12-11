# 20. Files hook: packages and images belong in an artifact repository

## Status

Accepted

## Context

Jars, wars and ears were `build-output` ([ADR 0013](0013-files-hook-configuration.md)), and every other package,
archive or disk image was caught, if at all, by the `binary` rule
([ADR 0015](0015-files-hook-binary-files-other-than-images.md)), whose message, "a binary file, not an image", does
not say where the file should go. These files have a home: Artifactory, Nexus or a container registry, which keep each
version, its checksum and who may download it. In git each version stays in every clone forever.

`build-output` also knew only Java, Python, C on Unix and macOS: not Windows executables and libraries, static
libraries, WebAssembly or Next.js output.

## Decision

- New rule `artifacts`, default `error`, after `build-output`:
  - Java and Android: `*.jar`, `*.war`, `*.ear` (moved from `build-output`), `*.aar`, `*.apk`, `*.aab`, `*.ipa`;
  - language packages: `*.whl`, `*.egg`, `*.nupkg`, `*.snupkg`, `*.gem`, `*.tgz` (what `npm pack` writes);
  - archives: `*.zip`, `*.tar`, `*.tar.gz`, `*.tar.bz2`, `*.tar.xz`, `*.tar.zst`, `*.7z`, `*.rar`;
  - system packages and installers: `*.rpm`, `*.deb`, `*.msi`, `*.dmg`, `*.snap`, `*.appimage`;
  - disk and virtual machine images: `*.iso`, `*.img`, `*.vmdk`, `*.vdi`, `*.vhd`, `*.vhdx`, `*.qcow2`, `*.ova`.
- `build-output` adds `*.exe`, `*.dll`, `*.pdb`, `*.obj`, `*.a`, `*.lib`, `*.wasm`, `*.pyo`, `*.egg-info/`, `.next/`.
- A file in a build output directory (`target/app.jar`) stays `build-output`: the first rule that matches at the
  highest level is reported.
- Bare compressed files (`*.gz`, `*.bz2`, `*.xz`) are not in any list: compressed test data is common, and the
  `binary` rule still catches them unless allowed.
- An executable with no extension (a Go or Rust program built for Linux or macOS) has no pattern: the `binary` rule
  rejects it.
- `e2e/fixtures.py` writes each kind of file the way its tool does; the end-to-end tests push them all at once and
  check the rule that rejects each one.

## Consequences

- A team that lowered `build-output` to keep committing jars now sets `rule-artifacts` too, or adds the jars to
  `allowedPatterns`. The Gradle and Maven wrapper jars stay allowed.
- A docker image saved with `docker save` is a `.tar`: rejected by `artifacts`.
