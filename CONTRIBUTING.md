# Contributing — OSLC 2020 Reference Implementation

Thanks for contributing! Normal development and testing of this repo use the tagged
Lyo release 7.0.0.Beta5, pinned via `version.lyo` in the Maven POMs and `lyoVersion`
in `model/toolchain.xml`. Do not switch these to SNAPSHOT versions.

To test against Lyo HEAD instead (a SNAPSHOT build from a chosen Lyo branch or fork),
use the manual "Acceptance test (Lyo HEAD)" workflow
(`.github/workflows/maven-acceptance-manual.yml`, run via `workflow_dispatch`). It
builds the selected Lyo branch locally and overrides `-Dversion.lyo` with the detected
Lyo version, so the tagged default above stays untouched.

## Before you submit

- Quick check (no Docker): `cd src && mvn test`.
- Full acceptance suite (needs Docker): `cd src && mvn clean verify -Pacceptance`.
- Keep `DEVELOPMENT.md` and `AGENTS.md` in sync whenever the test setup changes
  (the `acceptance` profile, Testcontainers / `docker-compose.yml` config, the
  `server-rm` `*IT` tests, etc.).
- Keep `DEVELOPMENT.md` and CI configuration in sync when CI config changes significantly.

## Updating docs

- User-facing docs should go to the README.md
- Dev-facing docs (useful for both devs and agents) should go to the DEVELOPMENT.md
- Universal contribution docs go here (CONTRIBUTING.md)
- Agent-specific docs go to AGENTS.md

## Generated code — Lyo Designer guard blocks

Most Java source files under `src/server-*/` are **generated** by
[Lyo Designer](https://github.com/eclipse/lyo.designer). The generator
overwrites everything **outside** the guard comments on each regeneration:

```
// Start of user code <blockName>
// End of user code
```

**Only modify code that sits between these two comments.**
Never change initialisation statements, method signatures, field declarations,
imports, or any other generated boilerplate outside a `// user code` block —
those changes will be silently lost the next time someone runs the generator.

If you need a new import required by your user-code changes, place it inside
the `// Start of user code imports` … `// End of user code` block near the
top of the file.
