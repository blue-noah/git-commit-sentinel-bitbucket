# 22. Commits made in the web editor are checked

## Status

Accepted

## Context

[ADR 0006](0006-scope-push-only-skip-merges.md) checked only `git push` (the `REPO_PUSH` trigger), and noted that
commits created through the Bitbucket UI were left unchecked until that became a gap. It is one: a file edited or
created in the web editor reaches a feature branch with any commit message and any file, `.env` included.

Bitbucket raises a `FILE_EDIT` request for a save in the web editor, and streams the commit it is about to create to
the same commit callbacks as a push; a rejection cancels the save, and Bitbucket shows its details.

## Decision

- Both hooks check `FILE_EDIT` like `REPO_PUSH`: same settings, same branches, same rules, same bypass users. It
  amends ADR 0006.
- A web edit has no terminal: the findings are kept and put in the details of the rejection, followed by advice for
  the editor (how to write the message; that the file was not saved and where it belongs) instead of git commands.
- Pull request merges (`PULL_REQUEST_MERGE`), and every other trigger, stay unchecked: the commits a merge brings
  were checked when they were pushed to their branch, and the merge commit's message is written by Bitbucket.

## Consequences

- A team that enables a hook gets the web editor checked at once, with no new setting.
- The end-to-end tests save files through the REST endpoint the web editor uses
  (`PUT /rest/api/1.0/projects/{key}/repos/{slug}/browse/{path}`).
