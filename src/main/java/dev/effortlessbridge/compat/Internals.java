package dev.effortlessbridge.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.jspecify.annotations.Nullable;

// NMS that differs between 1.21 and 26.4. Everything else has to exist in all versions!
public final class Internals {
    private static final Field CAPTURED_BLOCK_ENTITIES = findCapturedBlockEntities();
    private static final @Nullable Method REVERT_PLACE = findRevertPlace();
    // parameter types got wider in newer versions, so calling these directly breaks on the old ones
    private static final Method MAY_INTERACT = method(ServerLevel.class, "mayInteract", ServerPlayer.class, BlockPos.class);
    private static final Method GET_DROPS = method(Block.class, "getDrops",
            BlockState.class, ServerLevel.class, BlockPos.class, BlockEntity.class, ServerPlayer.class, ItemStack.class);
    private static final Method EMPTY_CONTENTS = method(BucketItem.class, "emptyContents",
            ServerPlayer.class, ServerLevel.class, BlockPos.class, BlockHitResult.class, Direction.class, BlockPos.class,
            ItemStack.class, InteractionHand.class);
    private static final Method AS_BUKKIT_COPY = method(CraftItemStack.class, "asBukkitCopy", ItemStack.class);
    private static final Method CHECK_EXTRA_CONTENT = method(BucketItem.class, "checkExtraContent",
            ServerPlayer.class, ServerLevel.class, ItemStack.class, BlockPos.class);

    private Internals() {}

    public static void check() {
        // just loads the class so the lookups above run
    }

    public static boolean isAtLeast(String version) {
        return compareVersions(Bukkit.getMinecraftVersion(), version) >= 0;
    }

    static int compareVersions(String a, String b) {
        String[] left = a.split("[^0-9]+");
        String[] right = b.split("[^0-9]+");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int difference = Integer.compare(i < left.length ? Integer.parseInt(left[i]) : 0,
                    i < right.length ? Integer.parseInt(right[i]) : 0);
            if (difference != 0) return difference;
        }
        return 0;
    }

    // ServerPlayer.level() returns Level before 1.21.6
    public static ServerLevel levelOf(ServerPlayer player) {
        Entity entity = player;
        return (ServerLevel) entity.level();
    }

    public static boolean mayInteract(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return (boolean) call(MAY_INTERACT, level, player, pos);
    }

    @SuppressWarnings("unchecked")
    public static List<ItemStack> getDrops(BlockState state, ServerLevel level, BlockPos pos,
                                           @Nullable BlockEntity blockEntity, ServerPlayer player, ItemStack tool) {
        return (List<ItemStack>) call(GET_DROPS, null, state, level, pos, blockEntity, player, tool);
    }

    public static boolean emptyBucket(BucketItem bucket, ServerPlayer player, ServerLevel level, BlockPos pos,
                                      Direction face, ItemStack stack) {
        return (boolean) call(EMPTY_CONTENTS, bucket, player, level, pos, null, face, pos, stack, InteractionHand.MAIN_HAND);
    }

    public static org.bukkit.inventory.ItemStack asBukkitCopy(ItemStack stack) {
        return (org.bukkit.inventory.ItemStack) call(AS_BUKKIT_COPY, null, stack);
    }

    public static void emptyExtraContent(BucketItem bucket, ServerPlayer player, ServerLevel level, ItemStack stack, BlockPos pos) {
        call(CHECK_EXTRA_CONTENT, bucket, player, level, stack, pos);
    }

    private static Method method(Class<?> owner, String name, Class<?>... arguments) {
        for (Method method : owner.getMethods()) {
            if (method.getName().equals(name) && !method.isBridge() && accepts(method.getParameterTypes(), arguments)) {
                return method;
            }
        }
        throw new IllegalStateException("This version of Paper is not supported: " + owner.getSimpleName() + "." + name);
    }

    private static boolean accepts(Class<?>[] parameters, Class<?>[] arguments) {
        if (parameters.length != arguments.length) return false;
        for (int i = 0; i < parameters.length; i++) {
            if (!parameters[i].isAssignableFrom(arguments[i])) return false;
        }
        return true;
    }

    private static Object call(Method method, @Nullable Object target, @Nullable Object... arguments) {
        try {
            return method.invoke(target, arguments);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException cause) throw cause;
            throw new IllegalStateException(e.getCause());
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<BlockPos, BlockEntity> capturedBlockEntities(ServerLevel level) {
        try {
            return (Map<BlockPos, BlockEntity>) CAPTURED_BLOCK_ENTITIES.get(level);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void revertPlacement(ServerLevel level, CraftBlockState before) {
        if (REVERT_PLACE == null) {
            LegacyRevert.revert(level, before);
            return;
        }
        if (REVERT_PLACE.getParameterCount() == 0) call(REVERT_PLACE, before);
        else call(REVERT_PLACE, before, true);
    }

    private static Field findCapturedBlockEntities() {
        for (String name : new String[] {"capturedBlockEntities", "capturedTileEntities"}) {
            try {
                return Level.class.getField(name);
            } catch (NoSuchFieldException e) {
                // renamed in 26.2, because why not
            }
        }
        throw new IllegalStateException("This version of Paper is not supported");
    }

    // has a boolean parameter since 26.2. see above
    private static @Nullable Method findRevertPlace() {
        for (Method method : CraftBlockState.class.getMethods()) {
            if (method.getName().equals("revertPlace")) return method;
        }
        return null;
    }

    // 1.21.4 and older
    private static final class LegacyRevert {
        private static final Field PREVENT_POI_UPDATED = field("preventPoiUpdated");
        private static final Field IS_PLACE_CANCELLED = field("isBlockPlaceCancelled");

        static void revert(ServerLevel level, CraftBlockState before) {
            try {
                PREVENT_POI_UPDATED.setBoolean(level, true);
                IS_PLACE_CANCELLED.setBoolean(level, true);
                try {
                    before.update(true, false);
                } finally {
                    IS_PLACE_CANCELLED.setBoolean(level, false);
                    PREVENT_POI_UPDATED.setBoolean(level, false);
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        private static Field field(String name) {
            try {
                return ServerLevel.class.getField(name);
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException("This version of Paper is not supported", e);
            }
        }
    }
}
