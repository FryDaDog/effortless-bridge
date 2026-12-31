package dev.effortlessbridge.build;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

// paid: items were used, so undo has to refund. Otherwise creative blocks could be undone into survival items.
// transformed: changed by a tool (stripped log), no items involved
record Change(BlockPos pos, BlockState before, BlockState after, boolean paid, boolean transformed) {}
