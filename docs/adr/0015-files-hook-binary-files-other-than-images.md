# 15. Files hook: binary files other than images

## Status

Accepted. The end-to-end test of [ADR 0011](0011-files-hook-forbidden-paths-and-size.md)
shows that `ContentService.streamFile` reads the pushed files during
pre-receive, and that stopping after 8000 bytes logs no error and adds no
measurable time, even on a 200 MiB file.

## Context

Binary files other than images rarely belong in the repository; images do.

## Decision

- New rule `binary` in the files hook, default `error`. It replaces layer 2 of
  [ADR 0014](0014-content-checks-layered-by-cost.md).
- For each added, copied or moved file that no path rule already rejects, the
  hook reads its first 8000 bytes with `streamFile`, then stops.
- Binary: those bytes contain a NUL byte (git's own rule).
- Image: those bytes start with a known signature:

| Format | Starts with |
|---|---|
| PNG | `89 50 4E 47` |
| JPEG | `FF D8 FF` |
| GIF | `GIF8` |
| WebP | `RIFF`, then `WEBP` at byte 8 |
| ICO | `00 00 01 00` |
| BMP | `BM` |

- A binary file that is not an image is reported, unless it matches
  `allowedPatterns`; on a modified file, at most a warning (ADR 0011).
- The message suggests Git LFS.

## Consequences

- Images are recognised by content: renaming a file to `.png` does not get it
  through.
- Text formats (SVG) and files tracked with Git LFS are never binary.
- Other legitimate binaries (fonts, PDFs, test fixtures) need
  `allowedPatterns`.
- Cost: one read of at most 8000 bytes per added file, within `maxFiles`.
