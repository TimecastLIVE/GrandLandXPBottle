# GrandLandXPBottle (`v1.0.0`)

Lightweight Paper plugin (pure Java 17 / Paper API, zero NMS) allowing **Enchanter+** players to bottle exact amounts of their own experience into tradeable XP Bottles using Empty Glass Bottles.

## Features
- **Exact 1:1 XP Math:** Uses Minecraft's exact quadratic XP curve (avoiding Bukkit's out-of-sync `getTotalExperience`), storing and returning the exact XP amount with 0% loss.
- **Requires Empty Glass Bottles:** Consumes 1 `GLASS_BOTTLE` per XP bottle created.
- **Instant Right-Click Redemption:** Right-click to redeem immediately (Shift+Right-Click to redeem a stack) with sound & particles — cancels vanilla Bottle o' Enchanting throw and blocks dispensers so zero XP is ever lost to random 3–11 splashes, lag, or Mending.
- **Economy-Safe Trading:** Tagged with PersistentDataContainer (`grandlandxpbottle:xp_amount`), so `EconomyShopGUI` (`/vendor`) refuses to buy them while players can freely trade them or list them on the Flea Market (`/flea`) and Player Chest Shops (`/pshop`). Anyone can redeem an XP Bottle; bottling requires `grandlandxpbottle.use` (`enchanter`+).

## Commands & Permissions
| Command | Permission | Description |
| :--- | :--- | :--- |
| `/xpbottle <xp\|NL\|all>` | `grandlandxpbottle.use` | Bottle exact XP, `N` levels' worth (e.g. `30L`), or `all` XP |
| `/xpbottle check` | `grandlandxpbottle.use` | Check your exact current XP points |
| `/xpbottle reload` | `grandlandxpbottle.admin` | Reload `config.yml` |

Aliases: `/bottlexp`, `/xpb`.

## Build
```bash
node build.mjs
```
Produces `dist/GrandLandXPBottle-1.0.0.jar`.
