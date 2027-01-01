# Effortless Bridge

This plugin allows people with a modded client to use the [Effortless Building](https://modrinth.com/mod/effortless-building) mod on a Paper server.

I originally made this plugin for my SMP server with friends. Most of them used Bedrock, so I couldn't force them to use a modded client.

If you have a Paper server and want to use this mod while still allowing non-modded clients to join, then this plugin is for you.

![The same wall built on a server without and with Effortless Bridge](art/gallery/1-before-and-after.png)

## Features

- Compatible with non-modded clients
- Works like the mod (except for the Randomizer Tool)
- Compatible with claims plugins

## Screenshots

A tower built with the mod on a Paper server:

![A tower, with Effortless Bridge in the plugin list](art/gallery/2-on-a-paper-server.png)

The same tower seen by a player who doesn't have the mod:

![The tower seen by a player without the mod](art/gallery/3-seen-without-the-mod.png)

A wall going through spawn. The protected blocks get skipped:

![A wall with a gap around the protected spawn](art/gallery/4-protected-spawn.png)

## Installation

Drag it into your `plugins` folder, restart the server, and that's it!

Players who want to build with it need the mod in their own game (Fabric or NeoForge):

- Minecraft 1.21 - 1.21.11: Effortless Building 4.4
- Minecraft 26.1 - 26.4.1: Effortless Building 4.4.1

NeoForge might have some connection issues. If you find any, please let me know on the [GitHub issue tracker](https://github.com/FryDaDog/effortless-bridge/issues).

## Config

The config is in `plugins/EffortlessBridge/config.yml`. Run `/effortlessbridge reload` after changing it.

| Setting | Default | What it does |
|---|---|---|
| `max-reach` | 32 | How far away survival players can build |
| `anchor-distance` | 64 | How much further away players can be when placing an anchored preview |
| `max-blocks-placed` | 2000 | Most blocks a survival player can place or break at once |
| `allow-survival-break` | true | Allow breaking with build modes in survival |
| `require-items-in-survival` | true | Blocks come out of your inventory |
| `respect-protection-plugins` | true | Don't build in claims and protected regions |
| `ignore-geyser-players` | true | Never treat Bedrock players as mod users |
| `neoforge-handshake` | true | Let NeoForge players with the mod join |

There are more settings in the file, like separate limits for creative. Most of them have a comment that explains what they do.

## Permissions

- `effortlessbridge.use` - build with the mod (everyone has this by default)
- `effortlessbridge.bypasslimits` - creative limits in survival, and you can mass-break blocks you didn't place. Still uses items.
- `effortlessbridge.admin` - `/effortlessbridge reload` and `/effortlessbridge status`, and changing settings from the mod's menu (ops by default)

## Things that don't work

- The Randomizer Tool. It's an item from the mod, so Paper doesn't know it. If you take it from the creative menu it
  just disappears again.
- Placing doors, beds and tall plants with build modes.
- Counting items in an Applied Energistics network, it always says 0.
- NeoForge 21.4.0 - 21.4.27. Those are old betas, update to a newer 21.4.

If you anchor a preview and walk too far away, it won't place until you come closer. `anchor-distance` in the config sets
how far you can go.

The preview doesn't know about claims or protected regions. Those blocks get skipped, and you'll see how many above
your hotbar.

If someone on NeoForge crashes with "Cannot get config value before config is loaded", another mod of theirs is waiting
for a config from the server. Add its id to `neoforge-config-mods` in the config.

## Building

You need JDK 25.

```
./gradlew build
```

The jar ends up in `build/libs`. Use `effortless-bridge-1.0.0.jar`, not the `-plain` one.

If you want to add support for a new Minecraft version, start with `compat/Internals.java`, that's where most of the
version specific stuff is. The rest is in the NeoForge classes in `net`. Test on the oldest and newest version, because
code that compiles fine can still break on the others.

There's more in [docs/PROTOCOL.md](docs/PROTOCOL.md) (the packets) and [docs/TESTING.md](docs/TESTING.md) (what to
check before a release).

## Credit

Credit to Requios for making the [Effortless Building](https://modrinth.com/mod/effortless-building) mod.

## Licence

Licensed under LGPL-3.0, see [LICENSE](LICENSE) and [COPYING](COPYING). The shapes and survival rules are based on the mod's
source code, which has the same licence.
