<div align="center">
  <img width="112" height="112" src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Legado Sandbox" />

# Legado Sandbox

**A personal fork of Legado, focused on rebuilding the UI layer and architecture.**

[gedoor/legado](https://github.com/gedoor/legado) → [Legado Sigma](https://github.com/Luoyacheng/legado-E) → [Legado Max](https://github.com/Suml-1/Legado_Max) → **this repository**

Standalone package ID `io.legado.app.sandbox` — can be installed alongside the official and Max builds.

![min Android 10 (API 29)](https://img.shields.io/badge/min-Android%2010%20%28API%2029%29-blue)
![target Android 17 (API 37)](https://img.shields.io/badge/target-Android%2017%20%28API%2037%29-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.10-7f52ff)
![Compose](https://img.shields.io/badge/Compose-BOM%202026.08.00-4285f4)
![License](https://img.shields.io/badge/License-GPL%203.0-green)

</div>

---

## What Is This

Legado Sandbox is an Android ebook reader that inherits the core features of the Legado family (custom book sources, RSS subscriptions, local TXT/EPUB, WebDAV backup, script-based TTS playback, source switching, offline caching, a built-in HTTP/WebSocket and MCP service, and more) and **rebuilds the UI layer** on top of it.

The UI layer is built on **native Material 3 Compose**: business screens use `androidx.compose.material3` primitives directly, taking colors from `MaterialTheme.colorScheme`, typography from `MaterialTheme.typography`, shapes from `MaterialTheme.shapes`, and icons from `Icons.*`.

Screens follow the **Activity host + Screen + Controller + Actions** structure: the Activity keeps only what must happen on the platform side (launchers, `setResult`, system callbacks), with everything else in Compose. A few controls with no Compose equivalent (the `CodeView` editor, `WebView`, `PhotoView`, the image-crop overlay) reuse instances via `AndroidView(factory = { container })`; only the host, top bar, menus and dialogs are migrated to Compose.

> Chinese version: [README.md](README.md).

## What This Branch Is Doing

### 1. Native Material 3 UI

- **Direct M3 usage**: new screens and components depend on Material 3 directly. Custom drawing is used only where M3 has no equivalent.
- **Container layering**: containers that M3 cannot express directly but that carry project theme behavior live in `ui/widget/components/` (`M3Card`, `M3Dialog`, `M3TopBar`, `M3Select`, `ScrollArea`, etc.); business assemblies live in `ui/shwidget/`. Components never depend back on screens.
- **Full use of M3**: role-color tiers, `Surface` state layers, semantic typography and shapes, `TopAppBar` scroll behavior, `SnackbarHost`, `ModalBottomSheet`, and `NavigationBar` / `NavigationRail` / `ModalNavigationDrawer` switching by window size.

### 2. Themes and Tokens

- `MaterialTheme.colorScheme` is generated from the active theme's M3 role colors via the official `lightColorScheme()` / `darkColorScheme()`; system dynamic color is not read. The theme editor's role colors drive both Compose and the remaining View screens from the same source.
- All Compose content lives inside `LegadoTheme`; screens never create their own `MaterialTheme(colorScheme = ...)`.
- Fonts are injected through `rememberAppTypography()` into M3 typography tiers (heading / body / monospace); spacing uses `AppSpacing` (4dp grid) and `AppDimens` tokens rather than magic numbers in Composables.

### 3. MCP Service

The native MCP (Model Context Protocol) service is inherited from upstream: the JSON-RPC 2.0 protocol core is separated from module tools; bookshelf, tags, explore, RSS source and settings tools are gated by module switches. A foreground service hosts the HTTP server with a keep-alive floating ball, and the management screen is under Fine-grained Management.

- API details: [MCP_API.md](docs/MCP_API.md). Layering and data flow: [MCP服务架构.md](docs/architecture/MCP服务架构.md).

### 4. Script TTS Engine

Read-aloud is an intentional replacement in this branch: upstream HTTP online read-aloud rules and the system TTS entry are removed, and playback goes through the script TTS engine. Scripts decide how requests are made, which voices are available and how audio is delivered. `options()` / `voices()` / `synthesize()` provide the configuration form, voice catalog and synthesis request respectively; audio can be a direct URL, JSON/base64, an SSE stream or a WebSocket session.

- **Entry**: Me → Service & system → Voice configuration. You can also open it from the engine chip on the read-aloud screen or from "Read-aloud settings → Read-aloud engine".
- **Engine sources**: built-in scripts under `assets/defaultData/tts/`; custom engines are described by header fields such as `@uuid`, `@name` and `@url`, with no UI import entry yet.
- **Configuration**: enable or disable an engine, fill in API parameters using the text fields, selects and switches generated from `options()`, and pick a voice from the list returned by `voices()`.
- **Saving**: changes stay in the form until you tap Confirm; Cancel or Back discards them.
- **Storage**: the selected engine and its parameters live in app preferences and the local database; they are not written to the legacy `httpTTS.json` backup file.

### 5. Engineering Gates

The following run automatically at commit time:

- `prettier` (Markdown) + `commitlint` (Conventional Commits);
- `scripts/help-doc-sync.mjs` — blocks a commit that changes managed code regions without syncing the corresponding help docs;
- CI runs unit tests, Android Lint and a debug build.

The mandatory rules to read before writing code are in [docs/project-rules/](docs/project-rules/README.md) (coroutines, data layer, event bus, Compose structure / state / theme / performance / navigation / accessibility / testing / migration review, API compatibility levels, changelog rules, and more). Check the index before starting work.

## Key Features

The following features are inherited from upstream, with the read-aloud pipeline being the only replacement (now using the script TTS engine):

- **Custom book sources**: Jsoup selectors + Rhino JS rules evaluated at runtime, with debugging and import/export support;
- **Subscriptions (RSS)**: subscription sources, reading and full-text fetching;
- **Local reading**: TXT / EPUB, local book scanning and caching;
- **Reading experience**: source switching, TOC rules, content purification and replacement rules, paragraph bubbles, highlight rules, script-based TTS playback, audiobooks;
- **Bookshelf and data**: groups, tags, reading records, bookmarks, WebDAV / local backup and restore;
- **Built-in service**: HTTP / WebSocket service + Vue 3 front end for transferring books, editing sources and browsing the bookshelf from a desktop browser; MCP service inherited from upstream, exposing bookshelf / RSS / settings tools by module;
- **Themes**: M3 role colors, corner radii, font sizes, background images, top and navigation bar styles, all importable and exportable as complete packs.

## Building

Requires **JDK 17** and Android SDK 37. The only flavor is `appSandbox`.

```bash
# Download the Cronet native library before the first build, or the network layer will lack its .so
./gradlew app:downloadCronet

./gradlew assembleDebug              # build the debug APK
./gradlew installAppSandboxDebug     # install on a connected device
./gradlew test                       # unit tests
./gradlew lint                       # Android Lint (the last local gate)
```

> On Windows use `gradlew.bat`; the full build matrix and notes are in [docs/project-rules/build-commands.md](docs/project-rules/build-commands.md).

The built-in web service's front end is in `modules/web/` (Vue 3 + Vite, a standalone pnpm project, not a Gradle module) and needs **Node ≥ 20 and pnpm ≥ 9** to build separately:

```bash
cd modules/web && pnpm install && pnpm build
```

## Project Structure

```
app/                   Main module: Kotlin + Compose + Room (KSP)
  src/main/java/io/legado/app/
    ui/widget/components/  shared M3 wrappers and containers
    ui/shwidget/           reusable pieces assembled by screen shape
    ui/<feature>/          screens (Activity host + Screen + Controller)
    model/                 domain logic: source parsing, rule engine, reading state singleton
    data/                  Room database, DAOs, entities
    help/                  infrastructure: themes / config / network / coroutines
    help/tts/              script TTS engine: store, protocol clients, streaming audio
    web/ api/              built-in HTTP/WebSocket service and routes
    web/mcp/               MCP protocol core, tool catalog and module tools
    service/               McpService and other foreground services
modules/book/          EPUB parsing (epublib fork, package me.ag2s.epublib)
modules/rhino/         HtmlUnit core-js (Rhino fork) for runtime book-source rule evaluation
modules/web/           built-in web service front end (Vue 3 + Vite, standalone pnpm project)
docs/                  rules (project-rules), architecture, ADRs, archive
scripts/               commit gates and doc-sync scripts
Structure/             architecture notes: startup, source parsing, database, event bus…
```

## Document Map

| Want to know                                                                                   | See                                                                                |
| ---------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| Engineering rules, build commands, coding conventions (including AI collaboration rules)       | [CLAUDE.md](CLAUDE.md)                                                             |
| Mandatory rule library (coroutines / data layer / event bus / Compose / testing / API compat…) | [docs/project-rules/README.md](docs/project-rules/README.md)                       |
| Current Compose / Material 3 UI conventions                                                    | [compose/material3.md](docs/project-rules/compose/material3.md)                    |
| How a module is designed today                                                                 | [docs/architecture/README.md](docs/architecture/README.md)                         |
| Built-in MCP service architecture and API                                                      | [MCP服务架构.md](docs/architecture/MCP服务架构.md) · [MCP_API.md](docs/MCP_API.md) |
| Architecture notes (startup, book sources, database, event bus)                                | [Structure/](Structure/)                                                           |
| Script TTS entry, protocol and configuration storage                                           | [ttsEngineHelp.md](app/src/main/assets/web/help/md/ttsEngineHelp.md)               |
| Built-in web service API                                                                       | [api.md](api.md)                                                                   |
| User-visible changelog                                                                         | [updateLog.md](app/src/main/assets/web/help/md/updateLog.md)                       |
| How to contribute                                                                              | [CONTRIBUTING.md](CONTRIBUTING.md)                                                 |

Documentation captures the state at a point in time; **the code is always more accurate than the docs**. If you find a mismatch, follow the code and fix the docs along the way.

## ⚠️ Important Notice

1. **This software provides no content** — it is only a reading tool. Book sources and subscription sources must be imported by you; content sources are unrelated to this project.
2. **Development background**: this branch was built with the assistance of AI programming tools. The developer has no computer science background and has not formally studied Kotlin, Java, computer organization or similar fundamentals.
3. **Code quality**: given that background, there may be deficiencies in architecture, standardization and performance optimization. Please be aware of this.
4. **Usage**: this is a personal reading tool, open-sourced solely for learning and technical exchange. The developer makes no warranties about user experience, data security or device compatibility. If you have high expectations for code quality, or are concerned about the above, please evaluate carefully before use.
5. **Back up before upgrading**: this is a fork, and cross-version upgrades may break data-format compatibility. **Back up your bookshelf and book sources first** (WebDAV or local backup).

## License and Acknowledgments

Licensed under [GPL-3.0](LICENSE), same as upstream.

Thanks to [gedoor](https://github.com/gedoor/legado) for the original Legado, [Luoyacheng](https://github.com/Luoyacheng/legado-E) for Sigma, [Suml-1](https://github.com/Suml-1/Legado_Max) and [youfengknight](https://github.com/youfengknight/Legado_Max) for the Max builds, and to epublib, Rhino, NanoHTTPD and other open-source projects. This project uses its IDE under the [JetBrains Open Source License](https://jb.gg/OpenSourceSupport).
