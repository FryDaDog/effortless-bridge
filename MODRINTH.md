# Effortless Bridge

This plugin allows people with a modded client to use the [Effortless Building](https://modrinth.com/mod/effortless-building) mod on a Paper server.

I originally made this plugin for my SMP server with friends. Most of them used Bedrock, so I couldn't force them to use a modded client.

If you have a Paper server and want to use this mod while still allowing non-modded clients to join, then this plugin is for you.

## Features

- Compatible with non-modded clients
- Works like the mod (except for the Randomizer Tool)
- Compatible with claims plugins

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

## Credit

Credit to Requios for making the [Effortless Building](https://modrinth.com/mod/effortless-building) mod.

## Licence

Licensed under LGPL-3.0.
