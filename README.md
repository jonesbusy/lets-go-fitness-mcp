<div align="center">

# Lets Go Fitness MCP

[![Build](https://github.com/jonesbusy/lets-go-fitness-mcp/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/jonesbusy/lets-go-fitness-mcp/actions/workflows/build.yml)
[![Java](https://img.shields.io/badge/Java-21%2B-blue?logo=openjdk)](https://adoptium.net)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

Ask your AI assistant which group classes a [Lets Go Fitness](https://www.letsgofitness.ch) club offers today, tomorrow or on any day this week.

[Overview](#overview) • [Disclaimer](#disclaimer) • [Tools](#tools) • [Getting started](#getting-started) • [Test with MCP Inspector](#test-with-mcp-inspector) • [How it works](#how-it-works) • [Configuration](#configuration) • [Development](#development)

</div>

## Overview

Lets Go Fitness MCP is a read-only [Model Context Protocol](https://modelcontextprotocol.io) server. It runs over stdio and answers questions such as:

- Which classes are there in Préverenges tomorrow?
- What is on at Lausanne Flon on Wednesday evening?
- Which clubs are there around Lausanne?

It is built with [Quarkus](https://quarkus.io) and the [Quarkus MCP server](https://github.com/quarkiverse/quarkus-mcp-server), and it runs with [jbang](https://www.jbang.dev).

Key features:

- **Read-only.** Every tool is annotated `readOnlyHint`. The server only reads public pages and holds no credentials.
- **Structured output.** Every tool publishes an output schema and returns `structuredContent`.
- **Forgiving input.** Club names are matched without regard to case or accents. Days can be a date, `today`, `tomorrow` or a weekday name in English, French or German.
- **Few tools.** There are three, because every tool description costs the agent context on every turn.

## Disclaimer

**This is an independent, unofficial project. It is not affiliated with, endorsed by or sponsored by Lets Go Fitness or its operator.** "Lets Go Fitness" and related names and logos are trademarks of their respective owners.

The server reads data that the public website already serves to every visitor. It uses no private API, no login and no credentials, and it does not book, cancel or change anything. The data format is not documented or guaranteed, so the server may stop working without notice. The schedule can also change at short notice, so check the club or the official website before you travel. Please keep the load on the website low: the server caches each club schedule for five minutes.

## Tools

| Tool | What it answers |
|---|---|
| `list_clubs` | The clubs (name, slug, city, canton, address, page URL). `query` filters on name, city or slug. |
| `list_courses` | The classes of one `club`, sorted by start time, each with title, date, weekday, start, end and whether it is bookable. `day` is optional. |
| `find_course` | Where a `course` takes place. `course` is an enum (`ZUMBA`, `BODYPUMP`, `PILATES`, ...) built from the site's course catalog; club titles are mapped to it whatever their spelling (`BODY PUMP HEAVY` is `BODYPUMP`). It: searches `club` and the nearby clubs the site lists for it (usually three), optionally on one `day`. Returns the matching clubs nearest first, with their distance in km and the classes. |

`club` accepts a club name, a city or a slug (`Préverenges`, `nyon`, `lausanne-flon`). If a value matches several clubs, the tool returns an error that lists the candidate slugs. Use `list_clubs` to browse them.

### Days

| `day` | Meaning |
|---|---|
| omitted | Every published class, in chronological order |
| `yyyy-MM-dd` | That date |
| `today`, `tomorrow` | Relative to Europe/Zurich time (`demain`, `heute`, `morgen` also work) |
| `monday` … `sunday` | That weekday **of the current Monday to Sunday week**, even if it has already passed (also in French and German) |

The server answers for the **current week and up to one week ahead** only. Earlier or later dates are refused with an explanatory error. Classes recur weekly, so a day that the club has not published yet is derived from the same weekday of the current week. The result then carries a `note` that says so.

Failures come back as tool errors (`isError: true`) with an actionable message: unknown or ambiguous club, invalid or out-of-range day, or website unreachable.

### Skill

The server also ships an [Agent Skill](https://agentskills.io/) that tells the agent which tool to pick and how to read the results. It is served with the MCP [Skills extension](https://modelcontextprotocol.io/extensions/skills/overview) (`io.modelcontextprotocol/skills`, SEP-2640): the server advertises the extension in its capabilities, answers `skills/list` and `skills/get` (with the SHA-256 digest and size of the file), and serves the file as the resource `skill://lets-go-fitness/SKILL.md`. Clients without Skills support still see it as an ordinary resource. The source is [`src/main/resources/skills/lets-go-fitness/SKILL.md`](src/main/resources/skills/lets-go-fitness/SKILL.md).

## Getting started

### Prerequisites

- [jbang](https://www.jbang.dev/download/). It downloads a JDK if none is found. Java 21 or later is required.

### Run it

The runner jar is attached to each [GitHub release](https://github.com/jonesbusy/lets-go-fitness-mcp/releases). It is not published on Maven Central. With the [jbang catalog](https://github.com/jonesbusy/jbang-catalog):

```sh
jbang --quiet lets-go-fitness-mcp@jonesbusy
```

Or straight from the release URL:

```sh
jbang --quiet https://github.com/jonesbusy/lets-go-fitness-mcp/releases/download/<version>/lets-go-fitness-mcp-<version>-runner.jar
```

Or build it yourself:

```sh
mvn verify
java -jar target/lets-go-fitness-mcp-0.0.1-SNAPSHOT-runner.jar
```

### Add the server to your MCP client

**Claude Code**

```sh
claude mcp add letsgo -- jbang --quiet lets-go-fitness-mcp@jonesbusy
```

**VS Code, Claude Desktop and other clients**

```json
{
  "mcpServers": {
    "letsgo": {
      "command": "jbang",
      "args": ["--quiet", "lets-go-fitness-mcp@jonesbusy"]
    }
  }
}
```

## Test with MCP Inspector

[MCP Inspector](https://github.com/modelcontextprotocol/inspector) 2.x lets you call the tools by hand. It needs Node.js. Use the `@2` tag, since `latest` and `next` may point to other lines.

**Web UI.** Opens in the browser. Choose the stdio transport, then enter the command and arguments if the UI does not prefill them.

```sh
npx @modelcontextprotocol/inspector@2 java -jar target/lets-go-fitness-mcp-0.0.1-SNAPSHOT-runner.jar
# or, with the released jar through jbang
npx @modelcontextprotocol/inspector@2 jbang --quiet lets-go-fitness-mcp@jonesbusy
```

**CLI.** Handy for scripts and quick checks:

```sh
JAR=target/lets-go-fitness-mcp-0.0.1-SNAPSHOT-runner.jar

npx @modelcontextprotocol/inspector@2 --cli java -jar $JAR --method tools/list

npx @modelcontextprotocol/inspector@2 --cli java -jar $JAR \
  --method tools/call --tool-name list_clubs --tool-arg query=nyon

npx @modelcontextprotocol/inspector@2 --cli java -jar $JAR \
  --method tools/call --tool-name list_courses --tool-arg club=preverenges --tool-arg day=tomorrow
```

There is also a terminal UI with `--tui`. To test against a local fixture instead of the live website, pass `-e LETSGO_BASE_URL=http://127.0.0.1:<port>` to the inspector.

## How it works

The website is a Gatsby site, and every club page has a public JSON companion, for example `https://www.letsgofitness.ch/page-data/fr/club/preverenges/page-data.json`. It contains:

- `result.data.allStrapiClub.nodes`: the directory of all clubs (name, slug, address, `virtuagymId`).
- `result.serverData.planning.events`: the live [Virtuagym](https://virtuagym.com) schedule of the club (`start`, `end`, `title`, `activity_id`, `club_id`, `bookable`). It starts on the Monday of the current week and ends one week from today.

The server reads these pages, drops malformed or duplicate events, and answers from them. Requests time out after 20 seconds and a server error (5xx) is retried once. Responses are capped at 8 MiB. Schedules are cached for five minutes, and the club directory is cached for the lifetime of the process.

## Configuration

| Environment variable | Default | Purpose |
|---|---|---|
| `LETSGO_BASE_URL` | `https://www.letsgofitness.ch` | Website to read from. The tests point it at a local fixture server. |

stdout carries the MCP protocol, so logs go to stderr.

## Development

Versions are pinned in `.sdkmanrc` (`sdk env install`, then `sdk env`).

```sh
mvn spotless:apply   # format Java and sort the POM: run after every edit
mvn verify           # unit tests, runner jar, stdio integration test, format check
```

The tests need no network and no container. They run against page-data captured from Préverenges, Nyon and Lausanne Flon (plus the schedule of Morges, a club near Préverenges) and served by a local HTTP server. `LetsGoToolsTest` covers club resolution, days, the one-week window, the recurring fallback, upstream failures, odd data and caching. `McpServerIT` runs the packaged jar over stdio.

Renovate keeps dependencies and GitHub Actions up to date. See [AGENTS.md](AGENTS.md) for the contribution rules.

## License

[Apache License 2.0](LICENSE)
