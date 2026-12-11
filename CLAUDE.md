# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Upgrades is a BentoBox addon (Paper/Bukkit plugin) that lets island players buy upgrades from a shop panel. Admins build the upgrades in-game: each upgrade has tiers, and each tier has prices (money, island level, items, permission) and rewards (island range, Limits offsets, commands, spawner and crop-growth boosts). It hooks into BentoBox GameMode addons (BSkyBlock, AcidIsland, CaveBlock, SkyGrid, AOneBlock) and optionally integrates with Level, Limits and Vault.

### Relation to other addons for BentoBox

Upgrades runs within the BentoBox system as a plugin/addon to it. For coding, testing, and other patterns, it can and should draw on what other addons and BentoBox itself does. So the wider code base should be utilized when needed. This can be found at https://bentobox.world (GitHub) and the CI system is in https://ci.bentobox.world (CodeMC).

## Build & Test Commands

```bash
# Build (produces JAR in target/)
mvn clean package

# Run all tests
mvn test

# Run a single test class
mvn test -Dtest=UpgradesAddonTest

# Run a specific test method
mvn test -Dtest=UpgradesAddonTest#testOnEnable
```

Java 25 is required. The surefire plugin is configured with `--add-opens` flags so tests work with MockBukkit.

`mvn test` rewrites the tracked `database_backup/UpgradeData/*.json` files as a side effect. Run `git checkout -- database_backup` before committing.

## Architecture

Upgrades are data, not classes. Admins create them in the admin panel and they are stored in the BentoBox database. One generic class, `DatabaseUpgrade`, turns each stored upgrade into a shop item.

### Data model (`dataobjects/`)

- **`UpgradeData`** (table `UpgradeData`): one upgrade. It has a unique id, the game mode name (`world`), a display name, a description, an icon, an order and an `active` flag.
- **`UpgradeTier`** (table `UpgradeTier`): a level range of one upgrade. `upgrade` holds the `UpgradeData` id, and `startLevel`/`endLevel` give the inclusive range of *current* levels the tier sells. It holds a `List<PriceDB>` and a `List<RewardDB>`. These lists are polymorphic, and `PriceDBAdapter`/`RewardDBAdapter` store each entry as `{"class": <simple name>, "parameters": {...}}`. The class must live in the `prices`/`rewards` package.
- **`UpgradesData`** (table `UpgradesData`): per-island progress, a `Map<String, Integer>` from upgrade id to the number of levels bought. The id is the island's unique id. Levels start at **0**: `getUpgradeLevel` inserts 0 with `putIfAbsent`.
- **Prices and rewards** come in pairs. The `Price`/`Reward` singleton holds the behaviour, admin panel and display text. Its `PriceDB`/`RewardDB` subclass holds the stored settings, which are `@Expose` fields, often formula strings.
  - Prices: `IslandLevelPrice`, `MoneyPrice` (Vault), `ItemPrice`, `PermissionPrice`.
  - Rewards: `RangeReward`, `LimitsReward` (BLOCK / ENTITY / ENTITY_GROUP offsets in the Limits addon), `CommandReward`, `SpawnerReward`, `CropGrowthReward`.
- **`FormulaVariables`**: builds the variables a formula can use, `[level]`, `[islandLevel]` and `[numberPlayer]`. `Settings.evaluate(equation, vars)` evaluates the formula and throws `FormulaParseException` if it can't be parsed.

### Core components

**`UpgradesAddon`**: the entry point.
- `onLoad` reads `config.yml` into `Settings`.
- `onEnable`, for every game mode not listed in `disabled-gamemodes`:
  - adds `PlayerUpgradeCommand` (`/<gamemode> upgrade`) and `AdminCommand` (`/<gamemode>admin upgrade`)
  - creates `UpgradesManager`, `UpgradesDataManager` and `ChatInput`
  - looks for the optional Level, Limits and Vault hooks
  - registers the built-in prices and rewards
  - runs `DefaultUpgradeSeeder`
  - wraps every active `UpgradeData` in a `DatabaseUpgrade`
  - registers the listeners and the `UPGRADES_RANK_RIGHT` flag
- `onDisable` saves the cached `UpgradesData` asynchronously.
- `onReload` reloads settings and data, then rebuilds the `DatabaseUpgrade`s with `refreshDatabaseUpgrades()`.
- It also caches each island's `UpgradesData` (`getUpgradesLevels`, `uncacheIsland`).

**`UpgradesDataManager`**: loads, caches, validates, creates, saves and deletes `UpgradeData` and `UpgradeTier`. Look them up with `getUpgradeDataByGameMode`, `getUpgradeTierByUpgradeData` and `getUpgradeTierById`. Call `saveUpgradeTier(tier)` after changing a tier's prices or rewards.

**`UpgradesManager`**: the registry of `Price` and `Reward` singletons (`addPrice`/`searchPrice`, `addReward`/`searchReward`, where search takes the class a `PriceDB`/`RewardDB` names). It also provides `getIslandLevel(island)`, which reads the Level addon, and `canOperateInWorld`.

**`UpgradeAPI`** (`api/`): the abstract shop item.
- `updateUpgradeValue(user, island)` runs every time the panel opens and fills the per-user cache through `setOwnDescription` and `setUpgradeValues`.
- `canUpgrade`, `doUpgrade` and `isShowed` decide whether the player can buy it, buy it, and whether it appears.
- `getMaxLevel` returns the top level for the "Level: x / y" lore line.

Its own `canUpgrade`/`doUpgrade` and `UpgradeValues` (island level, money cost) are the old fixed-price model. `DatabaseUpgrade` overrides all of them and never sets `UpgradeValues`.

**`DatabaseUpgrade`** (`upgrades/`): the only `UpgradeAPI` the addon registers. The upgrade name is the `UpgradeData` id. `findNextTier(currentLevel)` finds the tier whose range contains the current level.
- `canUpgrade` asks each price `canPay`, then each reward `canApply`.
- `doUpgrade` checks `canApply` again before paying, then `pay`s every price, `apply`s every reward and adds one to the level.
- `isShowed` hides upgrades that are inactive, have no tiers, or belong to another game mode.

**`DefaultUpgradeSeeder`**: on first run, adds example upgrades to each game mode that has none. It records which game modes it has seeded in `.seeded-gamemodes` in the data folder, so examples an admin deletes don't come back.

**UI (`ui/`)**
- **Player shop:** `Panel` builds the shop from the `panels/upgrades_panel.yml` template with `TemplatedPanelBuilder`, using the item types `UPGRADE`, `NEXT` and `PREVIOUS`. `PanelClick` handles a click: `canUpgrade`, then `doUpgrade`.
- **Admin editor:** `ui/admin/` contains `AdminPanel`, `EditUpgradePanel`, `EditTierPanel`, the list panels and `YesNoPanel`, all built on `ui/utils/AbPanel`. Each `Price`/`Reward` supplies its own settings panel through `getAdminPanel(...)`.
- **Text input:** `ChatInput` asks for text through BentoBox's prompts API (BentoBox 3.25.0+). That is a dialog where the server supports it, and chat otherwise. The consumer gets `null` when the admin cancels. The `chat-input-escape` setting also cancels.

**Listeners (`listeners/`)**
- `IslandChangeListener` drops the island's `UpgradesData` from the cache and the database when the island is deleted.
- `SpawnerUpgradeListener` and `CropGrowthListener` apply the bonuses that `BonusCalculator` adds up from the island's bought tiers.
- `JoinPermCheckListener` (only when Limits is present) cancels Limits' permission-based limit for anything listed in the legacy `*-limits-upgrade` sections of `config.yml`.
- `LimitsPermCheckListener` is never registered.

**`Settings`**: `config.yml` settings: `disabled-gamemodes`, `chat-input-escape`, and the legacy block/entity/entity-group limit tier maps, which only `JoinPermCheckListener` still reads through `UpgradesManager.getAll*LimitsUpgradeTiers`. It also contains the formula parser (`parse`/`evaluate`).

### Data flow for a purchase

1. A player runs `/<gamemode> upgrade`. `PlayerUpgradeCommand` checks that they are on their island and have the rank set by the `UPGRADES_RANK_RIGHT` flag, then opens `Panel`.
2. `Panel` calls `updateUpgradeValue` on each upgrade that `isShowed`. `DatabaseUpgrade` describes the next tier's prices and rewards, filling in their formulas.
3. A click calls `PanelClick` → `canUpgrade` → `doUpgrade`. `doUpgrade` checks every reward can apply before taking any price, pays, applies the rewards, adds one to the island's level in `UpgradesData`, and saves it asynchronously.

### Key design notes

- `Reward.apply` runs once per purchase and adds to what earlier tiers gave (e.g. `LimitsReward` adds its amount to the current offset). A reward must save its own side effects: `LimitsReward` calls Limits' `BlockLimitsListener.setIsland(...)` so the offset is saved.
- `Reward.canApply` (default `true`) is the guard against charging for a reward that can't work. Override it whenever a reward depends on settings, targets or an optional addon.
- Soft dependencies are checked with `isLevelProvided()`, `isLimitsProvided()` and `isVaultProvided()`. A price or reward that needs one must handle its absence.
- Per-user shop state in `UpgradeAPI` (description, values) is only refreshed when the panel opens.
- Admin-panel strings in prices and rewards are partly hard-coded English. Player-facing text comes from the locale files.

### Adding a new price or reward

1. Create `XxxPrice extends Price` (implement `canPay`, `pay`, `getAdminPanel` and the name and description methods) with `XxxPriceDB extends PriceDB` (`@Expose` fields, `getPriceType`, `isValid`). Put both in `dataobjects/prices/`, because the JSON adapter finds classes by name in that package. Rewards follow the same pattern in `dataobjects/rewards/`, implementing `apply` and, when it can fail, `canApply`.
2. Register the singleton in `UpgradesAddon.onEnable()` with `upgradesManager.addPrice(...)` or `addReward(...)`.
3. If it's an ongoing bonus rather than a one-off, add a listener that sums it with `BonusCalculator`.
4. Add locale keys under `upgrades.prices.<name>` or `upgrades.rewards.<name>` in `en-US.yml`, then add them to **every** other locale file. The addon ships every language BentoBox core ships.

## Dependency Source Lookup

When you need to inspect source code for a dependency (e.g., BentoBox, addons):

1. **Check local Maven repo first**: `~/.m2/repository/` — sources jars are named `*-sources.jar`
2. **Check the workspace**: Look for sibling directories or Git submodules that may contain the dependency as a local project (e.g., `../bentoBox`, `../addon-*`)
3. **Check Maven local cache for already-extracted sources** before downloading anything
4. Only download a jar or fetch from the internet if the above steps yield nothing useful

Prefer reading `.java` source files directly from a local Git clone over decompiling or extracting a jar.

In general, the latest version of BentoBox should be targeted.

## Project Layout

Related projects are checked out as siblings under `~/git/`:

**Core:**
- `bentobox/` — core BentoBox framework

**Game modes:**
- `addon-acidisland/` — AcidIsland game mode
- `addon-bskyblock/` — BSkyBlock game mode
- `Boxed/` — Boxed game mode (expandable box area)
- `CaveBlock/` — CaveBlock game mode
- `OneBlock/` — AOneBlock game mode
- `SkyGrid/` — SkyGrid game mode
- `RaftMode/` — Raft survival game mode
- `StrangerRealms/` — StrangerRealms game mode
- `Brix/` — plot game mode
- `parkour/` — Parkour game mode
- `poseidon/` — Poseidon game mode
- `gg/` — gg game mode

**Addons:**
- `addon-level/` — island level calculation
- `addon-challenges/` — challenges system
- `addon-welcomewarpsigns/` — warp signs
- `addon-limits/` — block/entity limits
- `addon-invSwitcher/` / `invSwitcher/` — inventory switcher
- `addon-biomes/` / `Biomes/` — biomes management
- `Bank/` — island bank
- `Border/` — world border for islands
- `Chat/` — island chat
- `CheckMeOut/` — island submission/voting
- `ControlPanel/` — game mode control panel
- `Converter/` — ASkyBlock to BSkyBlock converter
- `DimensionalTrees/` — dimension-specific trees
- `discordwebhook/` — Discord integration
- `Downloads/` — BentoBox downloads site
- `DragonFights/` — per-island ender dragon fights
- `ExtraMobs/` — additional mob spawning rules
- `FarmersDance/` — twerking crop growth
- `GravityFlux/` — gravity addon
- `Greenhouses-addon/` — greenhouse biomes
- `IslandFly/` — island flight permission
- `IslandRankup/` — island rankup system
- `Likes/` — island likes/dislikes
- `Limits/` — block/entity limits
- `lost-sheep/` — lost sheep adventure
- `MagicCobblestoneGenerator/` — custom cobblestone generator
- `PortalStart/` — portal-based island start
- `pp/` — pp addon
- `Regionerator/` — region management
- `Residence/` — residence addon
- `TopBlock/` — top ten for OneBlock
- `TwerkingForTrees/` — twerking tree growth
- `Upgrades/` — island upgrades (Vault)
- `Visit/` — island visiting
- `weblink/` — web link addon
- `CrowdBound/` — CrowdBound addon

**Data packs:**
- `BoxedDataPack/` — advancement datapack for Boxed

**Documentation & tools:**
- `docs/` — main documentation site
- `docs-chinese/` — Chinese documentation
- `docs-french/` — French documentation
- `BentoBoxWorld.github.io/` — GitHub Pages site
- `website/` — website
- `translation-tool/` — translation tool

Check these for source before any network fetch.

## Key Dependencies (source locations)

- `world.bentobox:bentobox` → `~/git/bentobox/src/`
