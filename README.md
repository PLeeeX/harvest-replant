# Harvest & Replant (`harvestreplant`)

> **日本語の解説・使い方ドキュメント**: [README.ja.md](README.ja.md)

A server-authoritative Fabric mod for **Minecraft 26.x** (Java 25) that lets you **right-click mature crops to harvest and instantly replant them**, while keeping all vanilla interactions (left-click breaking, bone-mealing immature crops, and sneaking to place blocks) completely intact.

## Key Features
- **Instant Right-Click Harvest & Replant**: Right-click fully grown Wheat, Carrots, Potatoes, Beetroots, Nether Wart, Cocoa Beans, and modded `CropBlock` crops to drop their harvest and automatically reset them to age `0` (preserving Cocoa facing direction).
- **Vanilla Behavior Preserved**:
  - Left-clicking breaks crops normally without replanting.
  - Right-clicking immature crops passes through to vanilla (so bone meal still works).
  - Sneaking while right-clicking bypasses harvesting by default (`ignoreWhenSneaking: true`) so you can still place blocks or use items normally.
- **Anti-Duplication Seed Deduction & Fortune Support**: Uses vanilla loot tables (respecting Fortune enchantments on held tools/hoes) and deducts 1 seed from the drops (or player inventory if none dropped) before replanting.
- **Optional Hoe & Pickup Controls**: Optionally require a hoe (`requireHoe`), damage hoes (`damageHoe` with optional `preventToolBreak`), or auto-collect drops directly into the player inventory (`autoPickupDrops`).
- **Server-Side Ready**: Works cleanly on dedicated servers even with vanilla clients (all command responses include English fallbacks alongside full `en_us` / `ja_jp` translations).

## Requirements
- **Minecraft**: `26.3` – `26.x` (`>=26.3 <27.0`; verified on `26.3` and `26.4.1`)
- **Mod Loader**: Fabric Loader `>=0.18.4`
- **Dependencies**: Fabric API
- **Java**: Java 25+

## Commands (OP / Gamemaster Required)
- `/harvestreplant` or `/harvestreplant status` — Displays active crop, tool, seed/drop, and exclusion settings.
- `/harvestreplant reload` — Validates and reloads `config/harvestreplant.json`.

## Configuration
Generated automatically at `config/harvestreplant.json` (`configVersion: 1`) with validated `.bak` backup (`config/harvestreplant.json.bak`), atomic writes, boot-time backup recovery, and configurable crop toggles and block exclusions.

## Building & Verification
```bash
./gradlew clean build
```
Runs compilation, `verifyLogic` (config sanitization, crop maturity & replant state resolution, seed deduction, Brigadier command & permission checks, language parity, and version range verification), and builds `build/libs/harvestreplant-<version>+mc26.x.jar`.

## AI Assistance Disclosure
This mod was designed, specified, reviewed, and tested by **yatztaki** with coding, documentation, and icon generation assistance from AI tools. All gameplay requirements, MC 26.3+ cross-version bytecode audits, and in-game verification were directed and validated by the author.

## License
MIT License — see [LICENSE](LICENSE).
