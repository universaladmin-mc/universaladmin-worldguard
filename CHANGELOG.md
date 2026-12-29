# Changelog

Format follows [Keep a Changelog](https://keepachangelog.com/).

## [1.0.0] - 2026-12-29

First release. Needs UniversalAdmin 2.3 or newer and WorldGuard 7.0.14 or
newer.

### Added

- **Regions** on the player profile: which regions are where the player is
  standing, or where they left, what they are in each, and whether they may
  break and place blocks, open chests, use doors and fight there - with the
  region and the flag that decide, as WorldGuard sees it.
- **Regions** in `/admin`: every world, its regions with search, and a page for
  each region with size, corners, priority, parent, owners, members and flags.
- Changing flags in forms that fit their type, with the group they count for,
  also flags of other plugins; changing the priority, owners and members;
  deleting a region.
- Teleporting into a region: to the place of its `teleport` flag, otherwise to
  a safe place inside.
- `/admin region [here [player] | tp <region> [world] | <region> [world]]`, also
  for the console.
- Every change is in the audit log with the value before and after, a deleted
  region with all that it was.
- Permissions `universaladmin.worldguard.view`, `.teleport`, `.members`,
  `.flags`, `.priority` and `.delete`, all for operators by default.
- English and German.
