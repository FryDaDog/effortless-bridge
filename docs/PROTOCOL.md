# Protocol

What Effortless Building 4.4 and 4.4.1 send and expect.

All channels are in the `effortlessbuilding` namespace and used in the play phase. The layout is the same in every
supported version, and there is no version number in it. Enums are VarInt ordinals, positions are packed 64-bit
longs (x 26 bits, z 26, y 12), strings are UTF-8 with a VarInt length.

| Client to server | Payload |
|---|---|
| `place_build_mode` | VarInt mode, position first, position second, boolean + optional position third, VarInt face, 3 doubles hit location, options, VarInt replace mode, boolean protect block entities, long randomizer seed |
| `break_build_mode` | VarInt mode, position first, position second, boolean + optional position third, options, boolean protect block entities |
| `undo`, `redo`, `build_mode_hint` | empty |
| `update_modifiers` | string, JSON array |
| `update_server_config` | string, JSON object |
| `query_ae2_count` | string, item id |

| Server to client | Payload |
|---|---|
| `sync_modifiers` | string, JSON array |
| `sync_server_config` | string, JSON object |
| `sync_ae2_count` | string item id, VarInt count |

*Options* are five VarInts from one shared enum: fill, cube fill, raised edge, circle start, orientation.
Modes: disabled, single, line, wall, floor, cube, diagonal line, diagonal wall, slope floor, circle, cylinder, cone, sphere.
Replace modes: only air, blocks and air, only blocks, filtered by offhand.

The client sends the clicked corners, not a list of blocks. The server works out the shape itself, in the same order.

## Telling players apart

- A player counts as a mod user once their client has registered one of the mod's channels. Only they are ever sent
  the mod's packets, and requests from anyone else are ignored.
- Bedrock players are recognised through Floodgate or Geyser and are never registered or sent anything.
- Fabric clients announce their channels after joining.
- NeoForge clients that have the mod refuse to join a server that does not negotiate channels, so the server asks every
  Java client for its NeoForge channels while it connects. Vanilla and Fabric clients ignore that question.
