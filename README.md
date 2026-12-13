# RedeemedGem (Season 3)

The reworked Redeemed Gem: a soulbound gem with **4 powers, 4 passives, a trust list and an in-game config menu**.
Built the same way as the Dragon Gem plugin (same item, HUD, config and build process).

Needs **Paper 1.21.7 or newer** (the config menu uses Paper's dialog API) and Java 21.

## Controls

| Slot | Input | Power |
|---|---|---|
| **Left** | Hit a player, gem in main hand | **Cleave** |
| **Left** | Hit the air, gem in main hand (needs all charges) | **Dismantle** |
| **Middle** | Double right click, gem in **offhand** | **Boogie Woogie** |
| **Right** | Right click, gem in main hand | **Ice Formation** |

The Left slot works with **charges**, the other two with a normal cooldown. The names are all in `config.yml`.

### The Left slot: charges
You have 3 charges. One charge comes back every 10 seconds, so after using all of them, 10 seconds later you are
at 1/3. The action bar shows it like **2/3 24s** (charges, then the time until the next one) and **Ready!** when full.

**Cleave** (hit a player): hit them once and it slashes by itself, **one slash every 2 seconds, 2 hearts of true
damage each**, spending a charge per slash until you are at 0/3. With 2 charges you get 2 slashes. True damage
ignores armor, absorption, resistance and totems. It stops if the target gets 30 blocks away (you keep the charges
you didn't use).

**Dismantle** (hit the air): needs **all 3 charges** and spends them. Then every time you hit the air, a slash flies
out the way you're looking and cuts every untrusted player in its path for **0.5 hearts**. 6 slashes in total
(the bar counts them down: 6/6, 5/6...). Walls stop a slash. If you wait more than 6 seconds between slashes
the rest are lost.

### Boogie Woogie (middle)
Swap places with an untrusted player within **10 blocks**: whoever you're looking at, otherwise the nearest.
A burst of particles shows it was used, with a clap. If nobody is in range nothing is used and there is no cooldown.

### Ice Formation (right)
A 5 block circle of ice and snow appears where you stand. Every untrusted player inside is **frozen in place for
the duration (5 seconds)** and gets **frost around their screen**. You and trusted players are not affected.

## Passives
- **Random double crit**: a chance on each fully charged hit to do double damage
- **Fall damage immunity**
- **15 permanent hearts** (30 health points) for as long as you own the gem
- **Permanent Hero of the Village**

## Trust
`/redeemed trust <player>`, `/redeemed untrust <player>` (or `trust remove <player>`), `/redeemed trusted`.
**Trusted players are immune to everything the gem does** (Cleave, Dismantle, Boogie Woogie, Ice Formation and the
bonus crit damage). Everyone else is a normal target. Each holder has their own list.

## Config menu
`/redeemed config` (admins) opens a menu with a page for each area: the left powers (charges, damage, range...),
Boogie Woogie, Ice Formation, the passives, and general / HUD / particles. Every number is on a slider.
Pressing **Save** writes `config.yml` and applies it right away.

## Commands
| Command | Who | What |
|---|---|---|
| `/redeemed trust \| untrust \| trusted` | everyone | the trust list |
| `/redeemed give [player] [amount]` | admin | give the gem |
| `/redeemed take <player>` | admin | take the gem, their hearts and Hero effect with it |
| `/redeemed config` | admin | the config menu |
| `/redeemed status [player]` | admin | gem, charges, cooldowns, max health |
| `/redeemed cooldown reset [player]` | admin | refill charges, clear cooldowns (handy for testing) |
| `/redeemed reload` | admin | reload config.yml |

`/rdg` also works. To limit the admin commands to certain names, fill in `give-restricted-to` in `config.yml`.

## Building
Same as the Dragon Gem: push this folder to a GitHub repo, open the **Actions** tab, click the latest run and
download the **RedeemedGem-plugin** artifact (the jar) and **RedeemedGem-ResourcePack**. You can also run
`mvn package` locally.

Put the jar in `plugins/`, **delete `plugins/RedeemedGem/config.yml` if you change the defaults** (the server never
overwrites an existing one), and restart. Don't use `/reload`.

## Resource pack
`resourcepack/` holds the item model, the gem texture (128x128), the three icons (`gem_left`, `gem_middle`,
`gem_right`, font characters U+E000 to U+E002), the **clap** sound, and the **frost screen**.

- The **frost screen** replaces Minecraft's `textures/misc/powder_snow_outline.png`, the picture shown when you
  freeze. Ice Formation turns that effect on for frozen players, so the pack changes it for real powder snow too.
  It is a 256x144 image, so swap in your own image of the same kind if you have a better one.
- The **clap** is `sounds/clap.ogg` (mono). Players without the pack hear a vanilla snare instead.
- The gem uses the normal Minecraft item model, so its sides are the ridged ones, with the Fire Gem's hand settings.

## Event idea: The Redemption Trial
The earlier seasons hunted one person. This one flips it: **the most violent players become the hunted.**

1. **Judgment**: a vanilla scoreboard (`playerKillCount`) counts kills. At the start, the 3 players with the most
   kills are named the **Condemned**: glowing, announced in chat.
2. **The Trial (45 minutes)**: each Condemned carries a **Gilded Chain** (a named, soulbound item). Everyone else is
   a **Judge** and hunts them. When a Condemned dies, their killer takes the chain.
3. **The Shrine**: at minute 45 a beacon lights at spawn. Anyone holding chains has 5 minutes to deposit them there.
4. **The Verdict**: every chain deposited is one ticket in a draw. The winner gets the gem (`/redeemed give`), so a
   Judge who hunted well can win, and a Condemned who survived can too. The winner's kill count is wiped.
