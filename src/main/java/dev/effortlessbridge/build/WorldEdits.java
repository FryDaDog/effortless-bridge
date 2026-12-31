package dev.effortlessbridge.build;

import dev.effortlessbridge.compat.Internals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;

final class WorldEdits {
    // no neighbour updates, another block follows
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private WorldEdits() {}

    static boolean mayTouch(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && Internals.mayInteract(level, player, pos);
    }

    enum Result { PLACED, UNCHANGED, REFUSED }

    record Verdict(boolean allowed, boolean dropsItems) {}

    static Verdict askToBreak(ServerPlayer player, ServerLevel level, BlockPos pos, boolean askPlugins) {
        if (!askPlugins) return new Verdict(true, true);
        BlockBreakEvent event = new BlockBreakEvent(CraftBlock.at(level, pos), player.getBukkitEntity());
        return new Verdict(event.callEvent(), event.isDropItems());
    }

    static void clear(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    // call settle() if nothing gets placed after all
    static void clearQuietly(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
    }

    static void settle(ServerLevel level, BlockPos pos, BlockState before) {
        level.notifyAndUpdatePhysics(pos, null, before, level.getBlockState(pos), level.getBlockState(pos),
                Block.UPDATE_ALL, Block.UPDATE_LIMIT);
    }

    // Same steps as ItemStack.useOn in Paper: capture, fire the event, then revert or finish.
    static Result place(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack item,
                        boolean askPlugins) {
        List<ItemEntity> outerDrops = level.captureDrops;
        List<ItemEntity> drops = new ArrayList<>();
        List<CraftBlockState> replaced;
        List<BlockEntity> blockEntities;
        level.captureDrops = drops;
        level.captureBlockStates = true;
        try {
            level.setBlock(pos, state, Block.UPDATE_ALL);
        } finally {
            level.captureBlockStates = false;
            level.captureDrops = outerDrops;
            replaced = new ArrayList<>(level.capturedBlockStates.values());
            blockEntities = new ArrayList<>(Internals.capturedBlockEntities(level).values());
            level.capturedBlockStates.clear();
            Internals.capturedBlockEntities(level).clear();
        }
        if (replaced.isEmpty()) return Result.UNCHANGED;

        if (askPlugins) {
            org.bukkit.block.Block placed = CraftBlock.at(level, pos);
            // hand may already be empty here, so pass a copy
            BlockPlaceEvent event = new BlockPlaceEvent(placed, replaced.getFirst(), placed,
                    Internals.asBukkitCopy(item), player.getBukkitEntity(), true, EquipmentSlot.HAND);
            event.callEvent();
            if (event.isCancelled() || !event.canBuild()) {
                for (CraftBlockState before : replaced) Internals.revertPlacement(level, before);
                return Result.REFUSED;
            }
        }

        blockEntities.forEach(level::setBlockEntity);
        drops.forEach(level::addFreshEntity);
        for (CraftBlockState before : replaced) {
            BlockPos changed = before.getPosition();
            BlockState now = level.getBlockState(changed);
            if (!(now.getBlock() instanceof BaseEntityBlock)) now.onPlace(level, changed, before.getHandle(), true);
            level.notifyAndUpdatePhysics(changed, null, before.getHandle(), now, level.getBlockState(changed),
                    Block.UPDATE_ALL, Block.UPDATE_LIMIT);
        }
        copyItemData(player, level, pos, state, item);
        return Result.PLACED;
    }

    private static void copyItemData(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack item) {
        if (!(item.getItem() instanceof BlockItem blockItem) || state.getBlock() != blockItem.getBlock()) return;
        BlockState placed = level.getBlockState(pos);
        if (placed.getBlock() != state.getBlock()) return; // turned into something else, such as concrete in water
        BlockItem.updateCustomBlockEntityTag(level, player, pos, item);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity != null) {
            blockEntity.applyComponentsFromItemStack(item);
            blockEntity.setChanged();
        }
        placed.getBlock().setPlacedBy(level, pos, placed, player, item);
    }
}
