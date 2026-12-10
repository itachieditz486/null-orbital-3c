# Null Orbital  (VexBot addon for Minecraft 1.21.11)

A single-use "orbital rod". Aim, right-click: the addon picks a safe spot, then calls **VexBot's own
Null Portal spawn routine** (`/vexbot nullportalspawn` internals). VexBot builds the portal, applies its
Commander / Special / Jamatop logic and kits, respects its spawn limits, and optionally breaks the portal.
This addon contains **no Null spawning engine** and does not modify or bundle VexBot.

> **Status, stated plainly:** this source was written against VexBot's real bytecode (see
> *Verified against VexBot*), but it has **not been compiled against Minecraft and has not been run in
> the game.** The environment it was written in could not reach Fabric's/Mojang's Maven servers. Build it
> with the included GitHub Actions workflow, then test in-game (checklist below).

## Requirements
Minecraft 1.21.11 · Fabric Loader ≥ 0.19.3 · Fabric API · Java 21 · **VexBot 3.1.15+mc1.21.11**
(`vexbot` ≥ 3.1.15 and < 3.2.0). Install Null Orbital on the server **and** on clients (it adds an item).

## Install
1. Put `null-orbital-1.0.0.jar` next to `vexbot-3_1_15mc1_21_11.jar` in `mods/`.
2. Start the game once; `config/nullorbital.json` is created.
3. `/nullorbital give @p`  (needs the same permission as `/vexbot nullportalspawn`: gamemaster/op).
4. Aim at open ground and right-click.

## Build (GitHub Actions only)
Push the project to GitHub. The **build** workflow (Java 21) runs automatically; when it is green, open the run and
download the **null-orbital-jar** artifact. It contains only the playable `null-orbital-<version>.jar`
(the `-sources` jar is never uploaded). The workflow also fails if the JAR lacks `fabric.mod.json` or contains VexBot classes.

Versions are pinned for Java 21: Loom **1.17.4** (newest Loom built for Java 21; Loom 1.18+ needs Java 25), Gradle 9.8.2 (wrapper),
Fabric Loader 0.20.1, Fabric API 0.141.7+1.21.11. The build has **no dependency on the VexBot JAR**.

## Commands (`/nullorbital`, separate root; VexBot's commands are untouched)
| Command | What it does |
|---|---|
| `give <players> [item]` | Gives a Null Orbital (`null_rod`). `/nullorbital give @p` works. |
| `reload` | Re-reads `config/nullorbital.json`; the **next** Orbital use applies it. |
| `config` / `config show` | Shows every value, split into **ADDON-OWNED** and **VEXBOT-OWNED** (with VexBot's current live value). |
| `config set <key> <value>` | Edits and saves the file. Tab-complete the keys. |
| `config unset <key>` | Returns a VexBot-owned override to "inherit VexBot's value". |
| `status` | Reports whether the VexBot bridge is working. |

The config file is also re-read automatically whenever its modification time changes, on every use.

## Configuration (`config/nullorbital.json`)
**Addon-owned** (this addon is the source of truth)
| Key | Default | Meaning |
|---|---|---|
| `spawnCount` | 10 | Nulls requested per use (1–50, VexBot's own command limit). |
| `uses` | 1 | Uses for items made by `/nullorbital give` (1 = exactly one use). Items from the creative tab / vanilla `/give` always have 1. |
| `requireVexBotPermission` | true | Player must pass VexBot's *own* gamemaster check (read from VexBot, not re-implemented). |
| `useCooldownTicks` | 20 | Double-activation guard. |
| `consumeInCreative` | true | Creative players also use it up. |
| `maxTargetDistance` / `minDistanceFromPlayer` / `searchRadius` | 64 / 3 / 4 | Aim range, minimum distance from you, how far to search for a valid spot. |
| `blockPolicy` | AIR_ONLY | `AIR_ONLY` never destroys terrain; `CLEAR_TERRAIN` may replace ordinary blocks (never chests/block entities/bedrock). |
| `requireFloor` | true | Needs solid ground under the spawn spot. |
| `particles`, `particleType`, `particleCount`, `sound`, `chatMessage` | on | Cosmetics played after a successful spawn. |

**VexBot-owned, optional per-use overrides** (`vexbotOverrides`; `null` = **inherit VexBot's own value**, the default)
| Key | Meaning |
|---|---|
| `commanderChancePercent`, `specialChancePercent`, `jamatopChancePercent` | 0–100 (VexBot's unit; 0.01 % resolution). |
| `soldierKit` | Kit for regular Nulls. A parameter of VexBot's spawn call, not a global VexBot setting. |
| `commanderKit`, `specialKit`, `spokeKit` | A saved VexBot kit **name**, or a `VBK…` share code. `""` = VexBot's built-in default. `spokeKit` only matters if VexBot's null leader is `spoke`. |
| `breakPortalAfterSpawn` | Portal disappears after spawning. |

An override is applied **only for the duration of one activation and then VexBot's value is put back**; VexBot's saved
settings are not changed. Prefer leaving these `null` and managing chances/kits with `/vexbot nullportalconfig`.

### What your example really does (10 Nulls, Commander 50 %, Special 30 %, Jamatop 20 %)
VexBot rolls **per Null slot, in this order**: Jamatop (only if none yet) → Commander (only if none yet) → Special →
otherwise a regular Null. VexBot also caps a single portal at **1 Jamatop, 1 Commander and 7 Specials**. So "50 %" is the
chance per slot while the cap is open, **not** 50 % of the group; expect at most one Commander and one Jamatop, a
few Specials, and the rest regular Nulls. Results vary every use. If VexBot's spawn limit or name blocking stops
some spawns, fewer than `spawnCount` appear.

## How it works / safety
* **Bridge:** `VexBotBridge` reflects the **private** `VexBotCommand.nullPortalSpawn(CommandSourceStack, Vec3, int, String)`
  (no public VexBot API exists for this). Reflection was chosen over a Mixin/access widener because a Mixin on a changed VexBot would
  crash the game at boot; reflection is verified at startup and instead disables the addon with a clear message.
* **Missing / changed VexBot:** `fabric.mod.json` requires `vexbot`; if internals differ, activation is refused with
  an in-game explanation and the item is **not** consumed.
* **Not consumed on failure:** the item is used up only after VexBot reports ≥ 1 Null spawned. If 0 spawned, the portal footprint is restored.
* **No duplicate activation:** one activation at a time (server-thread guard + cooldown); the item is consumed immediately on success.
* **Respects VexBot:** spawn limits, blocked names, team-join, break-after-spawn and kits are all VexBot's own code paths.
* **Known VexBot detail handled:** VexBot saves its config *inside* the spawn call when team-join is on; the addon re-saves after restoring
  values so a temporary override can never end up in VexBot's file.
* **Portal shape/appearance** (4×5 obsidian frame, 2×3 portal) is fixed by VexBot and not configurable here; `effects` only add particles/sound.

## Verified against VexBot 3.1.15+mc1.21.11 (javap on the uploaded JAR)
* `vexbot.command.VexBotCommand`: `private static int nullPortalSpawn(CommandSourceStack, Vec3, int, String)`; returns the number spawned.
  Builds the portal itself (`buildNetherPortal`), then loops `count` times. 4th arg = soldier kit share code (blank = built-in default).
* The command `/vexbot nullportalspawn <pos> <count 1..50> [kitId]` requires `REQUIRES_GAMEMASTER`; the private method does **no** permission or bounds checks (this addon applies them).
* `vexbot.BotSettings` public static volatile: `nullPortalJamatopChance`, `nullPortalCommanderChance`, `nullPortalSpecialChance` (double, percent),
  `nullPortalCommanderKit`, `nullPortalSpecialKit`, `nullPortalSpokeKit`, `nullPortalLeader` (String), `nullPortalBreakAfterSpawn`, `nullPortalJoinTeam`, `nullPortalTeam`, `nullPortalSkin`.
* Caps in the method: 1 Jamatop, `NULL_MAX_COMMANDERS = 1`, `NULL_MAX_SPECIALS = 7`.
* Public helpers used: `KitShareCodec.encode(MinecraftServer, String)` (saved kit name → share code), `SettingsPersistence.save(MinecraftServer)`.

## In-game test checklist (not yet performed)
1. Start with VexBot + addon: log shows "VexBot … bridge ready"; `/nullorbital status` OK.
2. Remove VexBot: game starts? (Fabric will refuse due to the dependency, by design.)
3. `/nullorbital give @p`, aim at flat ground, right-click → portal, Nulls, item gone.
4. Aim at the sky / a tiny gap → clear message, item kept.
5. `config set spawnCount 3`, no restart → next Orbital spawns 3. Then edit the JSON by hand and `reload`.
6. Set `commanderChance 100` → exactly one Commander; then `/vexbot nullportalconfig` list shows **VexBot's chance unchanged**.
7. With team-join on, confirm VexBot's saved config file still holds its own chances.
