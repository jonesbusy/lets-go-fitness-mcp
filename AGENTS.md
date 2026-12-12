# AGENTS.md

## Project overview

A read-only stdio MCP server for the Lets Go Fitness (Switzerland) class schedule. Single-module Quarkus app using `quarkus-mcp-server-stdio`, packaged as an uber jar (`target/lets-go-fitness-mcp-<version>-runner.jar`).

Package `io.github.jonesbusy.letsgo.mcp`:

| File | Role |
|---|---|
| `LetsGoTools.java` | `@Tool` methods (`list_clubs`, `list_courses`), club resolution, day parsing, error mapping to `ToolCallException` |
| `LetsGoClient.java` | Fetches and parses `/page-data/fr/club/<slug>/page-data.json` (club directory + `serverData.planning.events`) |
| `Results.java` | Records returned as structured content (the output schema) |
| `CourseType.java` | Course enum for `find_course` and the mapping of club schedule titles to it |
| `SkillsExtension.java` | MCP Skills extension (`skills/list`, `skills/get`, `skill://` resource) serving `src/main/resources/skills/lets-go-fitness/SKILL.md` |
| `src/test/.../LocalSite.java` | Local HTTP server serving `src/test/resources/preverenges-page-data.json` |

## Build and test

```sh
mvn spotless:apply   # run after every edit
mvn verify           # unit tests, runner jar, stdio IT, spotless check
```

Tests are offline: `LocalSite` serves captured page-data (`src/test/resources/{preverenges,nyon,lausanne-flon}.json`, captured Saturday 2026-12-12) via `letsgo.base-url` / `LETSGO_BASE_URL`. Unit tests use a fixed clock on that date. Add new behavior tests to `LetsGoToolsTest`.

Days: only the current Mon-Sun week up to today+7 is answered; weekday names mean that weekday of the current week; unpublished days are derived from the recurring week.

## Rules

- Not affiliated with Lets Go Fitness: keep the README disclaimer.
- Read-only tools only (`readOnlyHint`, `openWorldHint`), structured output, `snake_case` names, few tools.
- stdout is the MCP protocol: never write to `System.out`.  `Main` forces UTF-8 on stdout (POSIX locales otherwise turn accents into `?`): keep it.
- The data source is an undocumented public Gatsby JSON. Never add credentials. Keep requests minimal (the directory is cached per process).
- Keep `README.md`, `quarkus.mcp.server.server-info.instructions` and the skill's `SKILL.md` in sync with the tools.
- Java 21 runtime (`maven.compiler.release`). Commits use author `Valentin Delaye <jonesbusy@users.noreply.github.com>`.

## CI and release

- `build.yml` runs on pushes and PRs to `main`: pre-commit, then `mvn verify`, then upload of the runner jar.
- `release.yml` runs on an `x.y.z` tag: builds with `-Drevision=<tag> -Dchangelist=`, publishes the release-drafter draft (or creates the release) and attaches `lets-go-fitness-mcp-<tag>-runner.jar` and `SHA256SUMS`. Nothing is published to Maven Central.
- Versioning is CI-friendly (`${revision}${changelist}`). Don't hard-code a version in `pom.xml`.
- After a release, bump the alias in `jonesbusy/jbang-catalog/jbang-catalog.json`.
- PR labels (`feature`, `bug`, `dependencies`, ...) feed the release-drafter categories.
