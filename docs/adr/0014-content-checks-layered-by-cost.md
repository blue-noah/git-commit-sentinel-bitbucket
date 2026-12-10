# 14. Content checks, layered by cost

## Status

Proposed

## Context

Some unwanted files can only be recognised by their content: a secret in a
file with an ordinary name, an unexpected binary, conflict markers left in a
file. Reading content byte by byte, or hashing it, on every push is not
compatible with a near-real-time push path ([ADR 0002](0002-no-bundled-dependencies-no-io.md)).

Bitbucket 9.4's API offers information at increasing cost:

| Layer | What | From | Cost |
|---|---|---|---|
| 0. Path | path, change type, node type, executable bit | `CommitService.streamChanges` | no content read |
| 1. Size | size in bytes | `ContentService.getSize` | object header only |
| 2. Binary | whether git considers the file binary | `DiffContentCallback.onBinary` in `CommitService.streamDiff` | git reads at most the first 8000 bytes of the file, looking for a NUL byte |
| 3. Content | added lines, matched against patterns | `CommitService.streamDiff`, no context lines | proportional to the diff |

The binary verdict is git's own (the one behind "Binary files differ"): the
plugin receives the verdict, it computes nothing itself.

What Bitbucket does natively: Bitbucket Data Center has its own secret
scanning, which, as far as we know, notifies rather than blocks the push. What
9.4 covers, and how, is to be checked before layer 3 is built.

## Decision

- Layers 0 and 1 are adopted by the files hook
  ([ADR 0011](0011-files-hook-forbidden-paths-and-size.md)).
- Layer 2 is the next candidate: a `binary` rule reporting binary files not
  covered by `allowedPatterns`, to be adopted by its own ADR after measuring
  its cost on large pushes.
- Layer 3 is not adopted. If it is, it reads only added lines, with no
  library: secret patterns are written in `core` (private key headers, cloud
  and SCM token formats), bounded by a limit on the lines read per push, under
  the limits and failure mode of [ADR 0012](0012-scope-limits-and-failure-mode-per-hook.md).
- No layer computes hashes or reads whole files.

## Consequences

- The first release of the files hook catches what names and sizes reveal; a
  secret in an innocuously named file is out of its reach.
- Each layer is adopted by its own ADR, with a cost measured on real pushes,
  not estimated.
