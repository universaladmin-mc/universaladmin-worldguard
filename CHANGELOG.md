# Changelog

Format follows [Keep a Changelog](https://keepachangelog.com/).

## [1.0.2] - 2026-12-30

### Fixed

- The question before a flag of the whole world had the flag and its value in
  the title of the window, and a longer text ran far out of it. The title is
  short now; the flag and its new value are in the lines below.
- Long names of regions and worlds no longer run out of the window either. What
  does not fit is left out in the middle of the name, and the icon at the top of
  the page has all of it. Before a region is deleted, its name and its world are
  in the lines below as well.
- Staff who may look at regions but not change owners and members were told to
  "add members below on the right", where they have no such button.

## [1.0.1] - 2026-12-30

### Fixed

- Staff who may not look behind nicks could find out who wears one: a player
  looked up by their own name was "now at x, y, z" on the profile, on the
  regions page and in `/admin region here`. They get the same answer now as for
  somebody who is not on the server. Before UniversalAdmin 2.5 looking up the
  own name leads to the nick anyway.
- The page of a region told them, too: from the regions of a nick it was one
  click to the owner's own name. For staff who may not look behind nicks, owners
  and members who wear a nick are only counted now - "someone who wears a nick" -
  and cannot be removed there by accident. Whoever may look behind nicks sees
  everybody as before.
- With Vault, but without a permission plugin that has groups, every look at the
  regions of an offline player wrote a stack trace into the console ("SuperPerms
  no group permissions"). One line says it now, once.
- Whoever has one of the region pages open and loses `universaladmin.worldguard.view`
  can no longer go on using it: the menu closes with the next click or update
  (UniversalAdmin 2.5 or newer).

## [1.0.0] - 2026-12-29

First release. Needs UniversalAdmin 2.3 or newer and WorldGuard 7.0.14 or
newer.

### Added

- **Regions** on the player profile: which regions are where the player is
  standing, or where they left, what they are in each, and whether they may
  break and place blocks, open chests, use doors and fight there - with the
  region and the flag that decide, as WorldGuard sees it. Vanished staff are
  offline there for everybody who cannot see them.
- **Regions** in `/admin`: every world, its regions with search, and a page for
  each region with size, corners, priority, parent, owners, members and flags.
- Changing flags in forms that fit their type, with the group they count for,
  also flags of other plugins; changing the priority, owners and members;
  deleting a region.
- Teleporting into a region: to the place of its `teleport` flag, otherwise to
  a safe place inside.
- `/admin region [here [player] | tp <region> [world] | <region> [world]]`, also
  for the console.
- A change is refused if somebody else has changed the region in the meantime.
- Every change is in the audit log with the value before and after, a deleted
  region with its shape, corners, priority, parent, owners, members, flags and
  the regions that inherited from it.
- Permissions `universaladmin.worldguard.view`, `.teleport`, `.members`,
  `.flags`, `.priority` and `.delete`, all for operators by default.
- English and German.
