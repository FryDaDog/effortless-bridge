package dev.effortlessbridge.build;

import dev.effortlessbridge.compat.Internals;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

final class Inventories {
    // by name, segment_amount is 1.21.5+
    private static final Set<String> AMOUNTS =
            Set.of("candles", "pickles", "layers", "flower_amount", "segment_amount", "eggs");

    private Inventories() {}

    // don't use up named blocks or filled shulkers as material. nobody wants their life savings in a wall
    private static boolean isPlain(ItemStack stack, Item item) {
        return stack.getItem() == item && stack.getComponentsPatch().isEmpty();
    }

    static int count(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (isPlain(stack, item)) total += stack.getCount();
        }
        return total;
    }

    // main hand last, plugins look at it during BlockPlaceEvent
    static void take(ServerPlayer player, Item item, int count) {
        Inventory inventory = player.getInventory();
        ItemStack held = player.getMainHandItem();
        int remaining = count;
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack != held) remaining -= takeFrom(stack, item, remaining);
        }
        if (remaining > 0) takeFrom(held, item, remaining);
    }

    private static int takeFrom(ItemStack stack, Item item, int count) {
        if (!isPlain(stack, item)) return 0;
        int taken = Math.min(count, stack.getCount());
        stack.shrink(taken);
        return taken;
    }

    // empty stack = not enough items, nothing taken
    static ItemStack takeForPlacement(ServerPlayer player, Item item, int count) {
        if (count(player, item) >= count) {
            take(player, item, count);
            return new ItemStack(item, count);
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() == item && !isPlain(stack, item) && stack.getCount() >= count) return stack.split(count);
        }
        return ItemStack.EMPTY;
    }

    static void give(ServerPlayer player, ItemStack items) {
        ServerLevel level = Internals.levelOf(player);
        ItemStack remaining = items.copy();
        while (!remaining.isEmpty()) {
            ItemStack stack = remaining.split(remaining.getMaxStackSize());
            player.getInventory().add(stack);
            if (stack.isEmpty()) continue;
            ItemEntity dropped = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack);
            dropped.setNoPickUpDelay();
            level.addFreshEntity(dropped);
        }
    }

    static ItemStack toolFor(ServerPlayer player, BlockState state) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.isCorrectToolForDrops(state)) return stack;
        }
        return player.getMainHandItem();
    }

    static boolean canHarvest(ServerPlayer player, BlockState state) {
        return !state.requiresCorrectToolForDrops() || toolFor(player, state).isCorrectToolForDrops(state);
    }

    static void wearTool(ServerPlayer player, BlockState state) {
        ItemStack tool = toolFor(player, state);
        if (tool.isDamageableItem()) tool.hurtAndBreak(1, Internals.levelOf(player), player, item -> {});
    }

    static int itemsIn(BlockState state) {
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            return state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE ? 2 : 1;
        }
        for (Property<?> property : state.getProperties()) {
            if (AMOUNTS.contains(property.getName()) && property instanceof IntegerProperty amount) {
                return state.getValue(amount);
            }
        }
        return 1;
    }

    static void sync(ServerPlayer player) {
        player.containerMenu.broadcastChanges();
    }
}
