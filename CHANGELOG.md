# Changelog

All notable changes to **Harvest & Replant** (`harvestreplant`) are documented in this file.

## [1.0.0+mc26.x] - 2027-01-01
### Added
- Server-authoritative right-click crop harvesting and automatic replanting for vanilla `CropBlock` crops (Wheat, Carrots, Potatoes, Beetroots), modded `CropBlock` subclasses, Nether Wart, and Cocoa Beans (preserving facing direction).
- Preserved vanilla left-click crop breaking, immature crop interactions (including bone meal), and sneak right-click bypass (`ignoreWhenSneaking: true`).
- Vanilla loot-table drop generation (respecting Fortune enchantments) with anti-duplication 1-seed deduction from drops (or player inventory fallback), optional hoe requirement/durability handling, and optional auto-pickup.
- Versioned JSON config (`config/harvestreplant.json`, `configVersion: 1`) with validated `.bak` backup, atomic writes, boot-time recovery, and block exclusion support.
- OP-only `/harvestreplant [status|reload]` commands with English fallback text (`translatableWithFallback`) and `en_us` / `ja_jp` translations.
- Automated `verifyLogic` verification suite and cross-version compatibility verified on Minecraft `26.3` and `26.4.1` (`>=26.3 <27.0`).
