# AI MOD Creator

[English](README.md) | [日本語](README.ja.md)

[![CI](https://github.com/LIAR0309/minecraft-ai-mod-creator/actions/workflows/ci.yml/badge.svg)](https://github.com/LIAR0309/minecraft-ai-mod-creator/actions/workflows/ci.yml)

**Turn a natural-language request into a validated, persistent Minecraft item—without executing model-generated code.**

Status: **Functional local release.** Automated Python and Java verification is included; a recorded real-game acceptance run is still required before calling it production-ready.

## Problem

Minecraft mod development normally requires Java, resource-pack structure, item registration, textures, and a game restart. Letting an LLM generate and execute arbitrary mod code would shorten that process, but introduces unacceptable crash, path traversal, persistence, and save-integrity risks.

## Solution

AI MOD Creator narrows generation to a strict `ItemSpec`. The localhost sidecar uses AI only to propose structured item data and a texture. Both pass schema, semantic, balance, image, size, ID, and path validation before the Fabric mod can stage them. Persistence is committed only after the client successfully reloads the generated resource pack.

```mermaid
flowchart LR
    A[Minecraft command] --> B[Local FastAPI sidecar]
    B --> C[LLM structured output]
    C --> D[Schema + semantic + balance validation]
    D --> E[Texture generation + safe image processing]
    E --> F[Fabric staging]
    F --> G[Client resource-pack reload]
    G -->|acknowledged| H[Atomic commit + history]
    G -->|failed| I[Rollback]
```

## AI-assisted engineering

AI is an implementation and content-generation component, not the authority for safety or release decisions. The developer defines the schema and trust boundaries, chooses provider interfaces, reviews behavior, runs tests, and owns validation, persistence, rollback, and troubleshooting.

AI MOD Creator is a single-player Fabric mod plus a localhost FastAPI sidecar. A command such as
`/ai カレーを追加して` becomes a strict, validated `ItemSpec`, a generated 32×32 texture, and a
real persistent Minecraft item without restarting the game.

## Features

- Minecraft Java 26.2, Java 25, Fabric Loader 0.19.3, Fabric API 0.158.0+26.2.
- `/ai <natural language>` with Japanese and whitespace support.
- OpenAI Responses Structured Outputs (`gpt-5.6-luna`) behind `LLMProvider`.
- OpenAI image generation (`gpt-image-2`) behind `TextureProvider`.
- Deterministic schema, semantic, ID, and rarity-based balance validation.
- Safe Pillow conversion to centered RGBA 32×32 nearest-neighbor PNG.
- Generic base items, per-stack data components, and live generated resource-pack reload.
- World-specific registry/history, atomic writes, two-phase commit, rollback, backups, and undo.
- `/aic list`, `info`, `delete`, `undo`, `cancel`, and `status`.

## Architecture

The Fabric server opens a versioned WebSocket to the localhost sidecar. The sidecar stages the
validated spec and texture. Fabric sends the texture to the client, which writes and reloads a
directory resource pack. Only a successful reload acknowledgement commits registry, history, and
asset files. See [architecture](docs/architecture.md), [pipeline](docs/generation-pipeline.md),
[persistence](docs/persistence.md), and [protocol](docs/protocol.md).

## Requirements

- Minecraft Java Edition 26.2
- Java 25
- Python 3.11 or newer (development/source installation)
- An OpenAI API key for the production providers

## Installation

1. Build the mod with `cd minecraft-mod` then `./gradlew build` (`gradlew.bat build` on Windows).
2. Put `minecraft-mod/build/libs/aimodcreator-0.1.0.jar` in the instance `mods` directory with
   Fabric API.
3. Install the sidecar: `python -m pip install ./ai-server`.
4. Set `OPENAI_API_KEY` in the environment that launches Minecraft.

The mod health-checks `127.0.0.1:8765`. If unavailable, it starts `python -m ai_mod_creator.main`.
For a Python-free install, run `scripts/build-sidecar.ps1` and copy the resulting `ai-server.exe`
to `.minecraft/config/aimodcreator/ai-server.exe`. Only a process started by the mod is stopped by
the mod.

## Development setup

```powershell
cd ai-server
python -m venv .venv
.venv\Scripts\python -m pip install -e ".[dev,bundle]"
.venv\Scripts\python -m pytest
cd ..\minecraft-mod
.\gradlew.bat build
```

Run every offline verification gate with `scripts/verify.ps1`.

For an API-free development acceptance run, start
`ai-server/.venv/Scripts/python.exe ai-server/scripts/fake_acceptance_server.py`. It uses injected
test providers but exercises the production HTTP/WebSocket, staging, resource-reload, commit,
delete, and undo paths. It is never selected by production configuration.

## API key setup

Set `OPENAI_API_KEY`; never put it in source control or `config.json`. Copy `.env.example` to
`.env` only for local sidecar development. The health response reports readiness but never returns
the key.

## Running

Launch a Fabric 26.2 client and enter `/aic status`. Then try:

```text
/ai カレーを追加して
/aic list
/aic info curry_a41e67
/aic delete curry_a41e67
/aic undo
```

IDs contain a random suffix; use the ID printed by `/aic list`.

## Commands

| Command | Purpose |
| --- | --- |
| `/ai <prompt>` | Generate a food or generic item |
| `/aic list` | List this world's generated items |
| `/aic info <id>` | Show a generated spec summary |
| `/aic delete <id>` | Delete the registry entry and live asset |
| `/aic undo` | Undo the latest generation or deletion |
| `/aic cancel` | Cancel the active generation |
| `/aic status` | Show backend and provider readiness |

## Troubleshooting

- `Backend: offline`: inspect `.minecraft/config/aimodcreator/ai-server.log` and confirm Python or
  the bundled executable is available.
- `API Key...必要`: export `OPENAI_API_KEY` before starting the launcher.
- Texture reload failure: verify the game can write its `resourcepacks` directory and that
  `file/aimodcreator-generated` is enabled.
- Corrupt or future-version JSON is rejected; restore a timestamped file from the world's
  `backups` directory.

## Security

The sidecar validates localhost-only binding, never executes model-generated code, uses strict
Pydantic models, validates IDs and paths, caps network payloads and image dimensions, and does not
log or return API keys. The MVP is deliberately single-player only. See
[security](docs/security.md).

## Roadmap

Recipes and natural-language edits follow MVP; weapons, blocks, multiplayer, and mobs remain later
phases and are rejected safely today.

## License

MIT. See [LICENSE](LICENSE).
