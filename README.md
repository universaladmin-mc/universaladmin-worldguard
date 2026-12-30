<img src="assets/icon.png" alt="UniversalAdmin WorldGuard" width="96" align="right">

# UniversalAdmin WorldGuard

[![Build](https://github.com/universaladmin-mc/universaladmin-worldguard/actions/workflows/build.yml/badge.svg)](https://github.com/universaladmin-mc/universaladmin-worldguard/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/universaladmin-mc/universaladmin-worldguard?label=release)](https://github.com/universaladmin-mc/universaladmin-worldguard/releases/latest)

The regions of [WorldGuard](https://enginehub.org/worldguard) in
UniversalAdmin's menu, and an answer to "why can't I build here?".

An official extension for
[UniversalAdmin](https://github.com/universaladmin-mc/UniversalAdmin), the free
all-in-one admin plugin for Paper.

## What it does

- **On the profile:** the regions where a player is standing, by priority,
  whether they are owner, member or neither, and whether they may break and
  place blocks, open chests, use doors and fight there. Every answer names the
  region and the flag behind it.
- **All regions:** of every world, with search, also with many thousands of
  them. Size, corners, priority, parent, owners, members and flags, and a
  teleport to a safe place inside.
- **Changes with forms:** flags, priority, owners and members, each with a
  permission of its own. The audit log has the value before and after.

## Requirements

| | Supported versions |
|---|---|
| Paper | 1.21.7 - 1.21.11, 26.1.1 - 26.4.1 |
| Java | the one your Paper version needs (21 or newer) |
| UniversalAdmin | 2.3 or newer |
| WorldGuard | 7.0.14 or newer, in the version for your Paper, with the WorldEdit it needs |

Tried on Paper 1.21.11 with WorldGuard 7.0.17 and on 26.4.1 with 7.0.22. Purpur
is built on Paper and can run it, too, but is not tested. Spigot, CraftBukkit
and Folia are not supported.

## Installation

1. Put `universaladmin-worldguard-<version>.jar` from the
   [releases](https://github.com/universaladmin-mc/universaladmin-worldguard/releases)
   next to UniversalAdmin, WorldGuard and WorldEdit into `plugins/`.
2. Restart the server. `/admin modules` lists the extension.

There is nothing to set up. UniversalAdmin looks for new versions of the
extension along with its own.

## Menu

**Regions** in `/admin` lists the worlds, then the regions of a world. A
region's page shows what it is, who belongs to it and which flags are set;
"All flags" has the others as well, also those that other plugins have added.
**The whole world** is WorldGuard's region `__global__`.

**Region** on a player's profile (`/admin` → Players) shows the region they are
in and whether they may build. A click opens the details:

`Place blocks: no` - `Region shop: flag block-place is deny`

For players who are offline it is the place where they left. Vanished staff are
offline here, too, for everybody who cannot see them, and so is somebody with a
nick who is looked up by their own name, for everybody who may not look behind
nicks. For them, the page of a region only counts owners and members who wear a
nick right now instead of naming them, and only somebody who may look behind
nicks can remove them there.

## Commands

| Command | What it does |
|---|---|
| `/admin region` | Opens the menu; the console gets the number of regions in each world |
| `/admin region here [player]` | Which regions are there, and who may do what and why |
| `/admin region <region> [world]` | Opens the region; the console gets it as text |
| `/admin region tp <region> [world]` | Teleports you into it |

`/admin regions` does the same. Without a world, yours is searched first, then
all others. `/rg` stays WorldGuard's.

## Permissions

| Permission | Default | Allows |
|---|---|---|
| `universaladmin.worldguard.view` | operators | Seeing regions, who may do what in them, and where any player is or left the server |
| `universaladmin.worldguard.teleport` | operators | Teleporting into a region |
| `universaladmin.worldguard.members` | operators | Adding and removing owners and members |
| `universaladmin.worldguard.flags` | operators | Setting and removing flags |
| `universaladmin.worldguard.priority` | operators | Changing the priority |
| `universaladmin.worldguard.delete` | operators | Deleting regions |

With UniversalAdmin 2.6 or newer the
[staff ranks](https://universaladmin-mc.github.io/UniversalAdmin/user/team/#in-the-extensions)
bring them along: helpers look, moderators also teleport, admins also change
members and priority and delete regions, owners also set flags. On an updated
server that starts once `ranks.rights-version` is `"2.6"`. Before that, give
them out with your permission plugin.

Looking needs only the first, and every change needs it too. They are not
WorldGuard's own permissions: whoever has `universaladmin.worldguard.flags` may
set every flag of every region, whatever `worldguard.region.flag.*` says. Give
it only to people you trust like an operator - plugins can add flags that run
commands from the console.

## Good to know

- **The answers are WorldGuard's.** The extension asks it the same question that
  it answers when somebody really places a block. To find out which region is
  behind the answer it asks again with fewer regions - it does not know the
  rules itself.
- **The bypass** (`worldguard.region.bypass`, which operators have) is named
  where it makes the difference. Offline nobody can tell whether a player has
  it, and the page says so.
- **Groups of offline players:** whether WorldGuard knows them depends on the
  permissions plugin - with Vault it usually does. If a group belongs to a
  region and WorldGuard does not know, the answers are for the player's name
  alone, and the page and the command say that the groups are unknown.
- **What it cannot see:** other plugins that forbid something on their own, and
  WorldGuard settings outside of regions such as the block blacklist.
- **Saving is up to WorldGuard.** It writes changes to its files on its own,
  within half a minute and when the server stops. If it cannot, the list of
  worlds says so.
- **Deleting** asks first and says how many other regions inherit from the
  region. They stay, without what they had from it. There is no undo, but shape,
  corners, priority, parent, owners, members, flags and the regions that
  inherited from it are in the audit log; of a list with more than 10,000
  characters only the beginning. `__global__` cannot be deleted.
- **Two at once:** if somebody else has changed a region since you opened its
  page or a form, your change is refused and the menu shows how it is now.
- **`__global__`:** a flag there counts for the whole world, so the menu asks
  again and shows the flag and its new value. The first owner or member of it
  protects the whole world against everybody else, and without the last one
  everybody may build again where no region and no flag says otherwise; the menu
  warns about both.
- **The flags `teleport` and `spawn`** need you to be in the region's world:
  WorldGuard takes the world from whoever sets them.
- **Without WorldGuard** or WorldEdit the extension disables itself, also when
  one of them is switched off while the server runs.
- **Left out on purpose:** creating regions, moving them and changing what they
  inherit from. That needs a selection and a look at the place, and WorldEdit's
  wand with `/rg define` and `/rg redefine` is the better tool.

## Support

- Documentation:
  [UniversalAdmin WorldGuard](https://universaladmin-mc.github.io/UniversalAdmin/extensions/worldguard/)
- Bugs and ideas:
  [issues of UniversalAdmin](https://github.com/universaladmin-mc/UniversalAdmin/issues),
  the one place for all extensions

## Building

```bash
./gradlew build   # build/libs/universaladmin-worldguard-<version>.jar
```

It compiles against the UniversalAdmin release named in `gradle.properties`
(from Modrinth's Maven repository) and WorldGuard and WorldEdit (from
EngineHub's); `-PuniversaladminJar=<path>` builds against a local
UniversalAdmin build instead. The build also checks the jar against the oldest
and newest supported Paper, UniversalAdmin and WorldGuard
(`binaryCompatibility`). Releases: bump `version` in `build.gradle.kts`, add a
`CHANGELOG.md` section, tag `v<version>` - the release workflow publishes to
GitHub.

## License

[GNU GPL v3.0 or later](LICENSE).
