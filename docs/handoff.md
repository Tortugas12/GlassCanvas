# Handoff

Read this first. Keep it short and current: replace old content, do not pile it up.

Last green commit: fa876888001cd3a04d9ed2b4b693977fc5d44a59

## Current branch
`chore-agent-rules`: adds the shared rules and checks. No pull request yet.

## Next step
Not recorded yet. Ask the owner.

## Known problems and what was not tested
- The rule guard and the release workflow do not run until they are on `main`.
- CI passed on the commit above.
- Releases now start only when a merge changes `VERSION` (`chore-release-on-version-change`).
