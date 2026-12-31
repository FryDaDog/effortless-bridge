# Testing checklist

Things to try in game before a release.

**a) Java with the mod**, once with Fabric and once with NeoForge
- [ ] Joining works, and the console says "joined with Effortless Building"
- [ ] The radial menu opens, and a line, floor, cube and sphere match their previews
- [ ] Survival: items are used up one per block, and building stops when they run out
- [ ] Survival: breaking works on your own blocks only, and the drops go to the inventory
- [ ] Undo gives the items back, redo takes them again
- [ ] Mirror, array and radial mirror work, and are still there after rejoining
- [ ] Building into a protected region leaves the blocks inside it out, and says "... blocks were protected"
- [ ] Creative: taking the Randomizer Tool shows a message instead of disconnecting you
- [ ] NeoForge: fall from a few blocks high near another player; both stay connected
- [ ] NeoForge on 1.21 or 1.21.1: hold a potion with custom effects; you stay connected

**b) Java without mods**
- [ ] Joining and ordinary building work, also while a mod user builds next to you
- [ ] `/effortlessbridge status` does not count this player

**c) Bedrock through Geyser**, with Floodgate
- [ ] Joining and ordinary building work, also while a mod user builds next to you
- [ ] `/effortlessbridge status` does not count this player
