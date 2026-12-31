package dev.effortlessbridge.build;

import dev.effortlessbridge.compat.Internals;
import dev.effortlessbridge.config.BridgeConfig;
import dev.effortlessbridge.config.Limits;
import dev.effortlessbridge.config.Setting;
import dev.effortlessbridge.config.Settings;
import dev.effortlessbridge.modifier.Modifier;
import dev.effortlessbridge.modifier.ModifierStore;
import dev.effortlessbridge.net.BuildRequest;
import dev.effortlessbridge.net.BuildRequest.Placement;
import dev.effortlessbridge.net.BuildRequest.ReplaceMode;
import dev.effortlessbridge.shape.Pos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;

public final class BuildService {
    // players can walk between clicks, so be a bit lenient with the reach
    private static final int REACH_TOLERANCE = 8;
    private static final int MAX_BREAK_EFFECTS = 64;
    private static final int BLOCK_BREAK_EFFECT = 2001;

    private final BridgeConfig config;
    private final ModifierStore modifiers;
    private final PlacedBlockTracker tracker;
    private final History history = new History();
    // blocks of the current build that a plugin or spawn protection refused, main thread only
    private int refused;

    public BuildService(BridgeConfig config, ModifierStore modifiers, PlacedBlockTracker tracker) {
        this.config = config;
        this.modifiers = modifiers;
        this.tracker = tracker;
    }

    public void forget(UUID player) {
        history.clear(player);
        tracker.clear(player);
    }

    public void place(Player bukkitPlayer, BuildRequest request) {
        ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
        if (!player.mayBuild()) return;
        Settings settings = config.settingsFor(bukkitPlayer);
        List<PlannedBlock> blocks = plan(player, settings, request);
        if (blocks == null) return;
        BuildPlan.sortByDistance(blocks, request.first());

        refused = 0;
        ItemStack held = player.getMainHandItem();
        List<Change> changes = switch (held.getItem()) {
            case SolidBucketItem ignored -> List.of();
            case BlockItem item -> placeBlocks(player, settings, request, blocks, item, held);
            case BucketItem bucket when bucket != Items.BUCKET ->
                    pourFluid(player, settings, request, blocks, bucket, held);
            default -> held.has(DataComponents.TOOL) ? useTool(player, request, blocks, held) : List.of();
        };
        finish(player, changes);
        for (Change change : changes) tracker.add(player.getUUID(), Internals.levelOf(player), change.pos());
    }

    private List<Change> placeBlocks(ServerPlayer player, Settings settings, BuildRequest request,
                                     List<PlannedBlock> blocks, BlockItem item, ItemStack held) {
        Block block = item.getBlock();
        if (BlockStates.spansTwoBlocks(block)) return List.of();
        if (block instanceof GameMasterBlock && !player.canUseGameMasterBlocks()) return List.of();

        ServerLevel level = Internals.levelOf(player);
        Placement placement = request.placement();
        boolean pays = paysWithItems(player);
        // has data (shulker etc), so don't top it up with plain ones
        boolean unique = !held.getComponentsPatch().isEmpty();
        int available = !pays ? Integer.MAX_VALUE : unique ? held.getCount() : Inventories.count(player, item);
        // the hand can run empty while placing
        ItemStack template = held.copyWithCount(1);
        double heightInBlock = placement.hitY() - Math.floor(placement.hitY());

        List<Change> changes = new ArrayList<>();
        for (PlannedBlock planned : blocks) {
            if (available <= 0) break;
            BlockPos pos = toBlockPos(planned.pos());
            if (!level.isLoaded(pos)) continue;
            BlockState before = level.getBlockState(pos);
            if (!mayReplace(before, placement.replaceMode(), player.getOffhandItem())) continue;
            if (isSpawnProtected(player, level, pos)) continue;

            Vec3 hit = new Vec3(placement.hitX(), pos.getY() + heightInBlock, placement.hitZ());
            BlockPlaceContext context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, template,
                    new BlockHitResult(hit, Direction.values()[placement.face()], pos, false));
            BlockState state = block.getStateForPlacement(context);
            if (state == null) state = block.defaultBlockState();
            state = BlockStates.transform(state, planned);
            if (state == before || !state.canSurvive(level, pos)) continue;

            boolean displaces = !before.canBeReplaced();
            // snow layers, slabs: only pay the difference
            int price = Inventories.itemsIn(state);
            if (!displaces && before.getBlock() == block) price -= Inventories.itemsIn(before);
            price = Math.max(1, price);
            if (pays && price > available) continue;

            if (displaces && !displace(player, settings, level, pos, before)) continue;
            WorldEdits.Result result = WorldEdits.place(player, level, pos, state, template, config.respectProtection());
            if (result != WorldEdits.Result.PLACED) {
                if (result == WorldEdits.Result.REFUSED) refused++;
                if (displaces) {
                    WorldEdits.settle(level, pos, before);
                    changes.add(new Change(pos, before, level.getBlockState(pos), false, false));
                }
                continue;
            }
            if (pays) {
                if (unique) held.shrink(price);
                else Inventories.take(player, item, price);
                available -= price;
            }
            changes.add(new Change(pos, before, state, pays, false));
        }
        return changes;
    }

    private List<Change> pourFluid(ServerPlayer player, Settings settings, BuildRequest request,
                                   List<PlannedBlock> blocks, BucketItem bucket, ItemStack held) {
        ServerLevel level = Internals.levelOf(player);
        Direction face = Direction.values()[request.placement().face()];
        ItemStack emptied = held;
        List<Change> changes = new ArrayList<>();
        for (PlannedBlock planned : blocks) {
            BlockPos pos = toBlockPos(planned.pos());
            if (!level.isLoaded(pos)) continue;
            BlockState before = level.getBlockState(pos);
            if (!mayReplace(before, request.placement().replaceMode(), player.getOffhandItem())) continue;
            if (isSpawnProtected(player, level, pos)) continue;
            boolean displaces = !before.canBeReplaced();
            if (displaces && !displace(player, settings, level, pos, before)) continue;

            // fires PlayerBucketEmptyEvent
            boolean poured = Internals.emptyBucket(bucket, player, level, pos, face, held);
            if (displaces && !poured) WorldEdits.settle(level, pos, before);
            BlockState after = level.getBlockState(pos);
            if (after != before) changes.add(new Change(pos, before, after, false, false));
            if (!poured) {
                refused++;
                continue;
            }
            if (changes.size() <= 1) Internals.emptyExtraContent(bucket, player, level, held, pos);
            emptied = BucketItem.getEmptySuccessItem(held, player);
            if (!player.isCreative()) break;
        }
        if (!player.isCreative() && emptied != held) player.setItemInHand(InteractionHand.MAIN_HAND, emptied);
        return changes;
    }

    private List<Change> useTool(ServerPlayer player, BuildRequest request, List<PlannedBlock> blocks, ItemStack held) {
        ServerLevel level = Internals.levelOf(player);
        Direction face = Direction.values()[request.placement().face()];
        List<Change> changes = new ArrayList<>();
        for (PlannedBlock planned : blocks) {
            if (held.isEmpty()) break;
            BlockPos pos = toBlockPos(planned.pos());
            if (!level.isLoaded(pos)) continue;
            BlockState before = level.getBlockState(pos);
            if (before.isAir()) continue;
            if (isSpawnProtected(player, level, pos)) continue;
            if (config.respectProtection()) {
                PlayerInteractEvent event = CraftEventFactory.callPlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                        pos, face, held, InteractionHand.MAIN_HAND);
                if (event.useItemInHand() == Event.Result.DENY || event.useInteractedBlock() == Event.Result.DENY) {
                    refused++;
                    continue;
                }
            }
            Vec3 top = new Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            UseOnContext context = new UseOnContext(level, player, InteractionHand.MAIN_HAND, held,
                    new BlockHitResult(top, face, pos, false));
            held.getItem().useOn(context);
            BlockState after = level.getBlockState(pos);
            // rooted dirt drops hanging roots, undo would dupe them. infinite roots, the economy would never recover
            if (after != before && before.getBlock() != Blocks.ROOTED_DIRT) {
                changes.add(new Change(pos, before, after, false, true));
            }
        }
        return changes;
    }

    private boolean displace(ServerPlayer player, Settings settings, ServerLevel level, BlockPos pos, BlockState state) {
        if (!mayMine(player, settings, level, pos, state)) return false;
        WorldEdits.Verdict verdict = WorldEdits.askToBreak(player, level, pos, config.respectProtection());
        if (!verdict.allowed()) {
            refused++;
            return false;
        }
        List<ItemStack> drops = player.isCreative() || !verdict.dropsItems()
                ? List.of() : drops(player, settings, level, pos, state);
        WorldEdits.clearQuietly(level, pos);
        collect(player, settings, state, drops);
        return true;
    }

    private static boolean mayReplace(BlockState existing, ReplaceMode mode, ItemStack offhand) {
        return switch (mode) {
            case ONLY_AIR -> existing.canBeReplaced();
            case BLOCKS_AND_AIR -> true;
            case ONLY_BLOCKS -> !existing.isAir();
            case FILTERED_BY_OFFHAND -> existing.canBeReplaced()
                    || !offhand.isEmpty() && offhand.getItem() == existing.getBlock().asItem();
        };
    }

    public void breakBlocks(Player bukkitPlayer, BuildRequest request) {
        ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
        if (!player.mayBuild()) return;
        Settings settings = config.settingsFor(bukkitPlayer);
        boolean creative = player.isCreative();
        if (!creative && !settings.flag(Setting.SURVIVAL_ALLOW_BREAKING)) {
            message(player, "breaking_disabled", "Breaking blocks with build modes is disabled in survival");
            return;
        }
        List<PlannedBlock> blocks = plan(player, settings, request);
        if (blocks == null) return;

        refused = 0;
        ServerLevel level = Internals.levelOf(player);
        List<Change> changes = new ArrayList<>();
        for (PlannedBlock planned : blocks) {
            BlockPos pos = toBlockPos(planned.pos());
            if (!level.isLoaded(pos)) continue;
            BlockState before = level.getBlockState(pos);
            if (before.isAir() || !mayMine(player, settings, level, pos, before)) continue;
            if (isSpawnProtected(player, level, pos)) continue;
            WorldEdits.Verdict verdict = WorldEdits.askToBreak(player, level, pos, config.respectProtection());
            if (!verdict.allowed()) {
                refused++;
                continue;
            }

            List<ItemStack> drops = creative || !verdict.dropsItems()
                    ? List.of() : drops(player, settings, level, pos, before);
            if (changes.size() < MAX_BREAK_EFFECTS) level.levelEvent(BLOCK_BREAK_EFFECT, pos, Block.getId(before));
            WorldEdits.clear(level, pos);
            if (!creative) collect(player, settings, before, drops);
            changes.add(new Change(pos, before, Blocks.AIR.defaultBlockState(), !creative, false));
        }
        finish(player, changes);
    }

    private boolean mayMine(ServerPlayer player, Settings settings, ServerLevel level, BlockPos pos, BlockState state) {
        if (player.isCreative()) return true;
        if (settings.flag(Setting.SURVIVAL_ONLY_PLACED) && !tracker.contains(player.getUUID(), level, pos)) return false;
        float hardness = state.getDestroySpeed(level, pos);
        float maxHardness = settings.decimal(Setting.SURVIVAL_MAX_HARDNESS);
        if (hardness < 0 || maxHardness >= 0 && hardness > maxHardness) return false;
        return !settings.flag(Setting.SURVIVAL_REQUIRE_TOOLS) || Inventories.canHarvest(player, state);
    }

    private static List<ItemStack> drops(ServerPlayer player, Settings settings, ServerLevel level, BlockPos pos, BlockState state) {
        ItemStack tool = settings.flag(Setting.SURVIVAL_REQUIRE_TOOLS)
                ? Inventories.toolFor(player, state) : player.getMainHandItem();
        return Internals.getDrops(state, level, pos, level.getBlockEntity(pos), player, tool);
    }

    private static void collect(ServerPlayer player, Settings settings, BlockState state, List<ItemStack> drops) {
        for (ItemStack drop : drops) Inventories.give(player, drop);
        if (!player.isCreative() && settings.flag(Setting.SURVIVAL_USE_DURABILITY)) Inventories.wearTool(player, state);
    }

    public void undo(Player bukkitPlayer) {
        ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
        History.Operation operation = player.mayBuild() ? history.takeUndo(player.getUUID()) : null;
        if (operation == null) {
            message(player, "nothing_to_undo", "Nothing to undo");
            return;
        }
        List<Change> done = swapAll(player, operation, true);
        history.pushRedo(player.getUUID(), new History.Operation(operation.dimension(), done));
        message(player, "undo", "Undo: restored %s blocks", done.size());
    }

    public void redo(Player bukkitPlayer) {
        ServerPlayer player = ((CraftPlayer) bukkitPlayer).getHandle();
        History.Operation operation = player.mayBuild() ? history.takeRedo(player.getUUID()) : null;
        if (operation == null) {
            message(player, "nothing_to_redo", "Nothing to redo");
            return;
        }
        List<Change> done = swapAll(player, operation, false);
        history.pushUndo(player.getUUID(), new History.Operation(operation.dimension(), done));
        message(player, "redo", "Redo: re-applied %s blocks", done.size());
    }

    private List<Change> swapAll(ServerPlayer player, History.Operation operation, boolean undoing) {
        ServerLevel level = MinecraftServer.getServer().getLevel(operation.dimension());
        if (level == null) return List.of();
        // reverse order so torches go before the wall, nobody likes a floating torch
        List<Change> changes = undoing ? operation.changes().reversed() : operation.changes();
        List<Change> done = new ArrayList<>();
        for (Change change : changes) {
            Change swapped = swap(player, level, change, undoing);
            if (swapped != null) done.add(swapped);
        }
        Inventories.sync(player);
        return undoing ? done.reversed() : done;
    }

    // Undo or redo of one block. In survival the player pays for the new block and gets the old one back.
    // Returns null if nothing was changed.
    private @Nullable Change swap(ServerPlayer player, ServerLevel level, Change change, boolean undoing) {
        BlockPos pos = change.pos();
        BlockState from = undoing ? change.after() : change.before();
        BlockState to = undoing ? change.before() : change.after();
        if (!WorldEdits.mayTouch(player, level, pos)) return null;

        // compare blocks, not states. fences etc change when a neighbour is placed
        BlockState current = level.getBlockState(pos);
        boolean untouched = from.canBeReplaced() ? current.canBeReplaced() : current.getBlock() == from.getBlock();
        if (!untouched) return null;

        boolean pays = paysWithItems(player);
        ItemStack payment = ItemStack.EMPTY;
        ItemStack refund = ItemStack.EMPTY;
        if (!change.transformed()) {
            boolean fluid = to.getBlock() instanceof LiquidBlock;
            // would be a free refill, this is not a fast food place
            if (fluid && !undoing && !player.isCreative()) return null;
            // replaced water/grass was free, but a block broken on purpose already gave its drops
            boolean toIsFree = to.isAir() || fluid || undoing && to.canBeReplaced() && !from.isAir();
            if (pays && !toIsFree) {
                int price = Inventories.itemsIn(to);
                if (current.canBeReplaced() && current.getBlock() == to.getBlock()) price -= Inventories.itemsIn(current);
                if (price > 0) {
                    payment = Inventories.takeForPlacement(player, to.getBlock().asItem(), price);
                    if (payment.isEmpty()) return null;
                }
            }
            boolean fromWasFree = !undoing && from.canBeReplaced() && !to.isAir();
            if (pays && change.paid() && !fromWasFree) refund = pickUp(player, level, pos, current, toIsFree ? to : null);
        }

        if (!replace(player, level, pos, current, to, payment)) {
            Inventories.give(player, payment);
            return null;
        }
        Inventories.give(player, refund);
        if (!payment.isEmpty()) tracker.add(player.getUUID(), level, pos);
        return undoing
                ? new Change(pos, to, current, pays, change.transformed())
                : new Change(pos, current, to, pays, change.transformed());
    }

    private boolean replace(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState current, BlockState to,
                            ItemStack item) {
        if (current == to) return false;
        boolean solid = !current.canBeReplaced();
        if (solid && !WorldEdits.askToBreak(player, level, pos, config.respectProtection()).allowed()) return false;
        if (to.isAir()) {
            WorldEdits.clear(level, pos);
            return true;
        }
        // don't clear first, a plugin can still cancel
        return WorldEdits.place(player, level, pos, to, item, config.respectProtection()) == WorldEdits.Result.PLACED;
    }

    // remains = what stays behind for free, e.g. a lower snow layer
    private static ItemStack pickUp(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state,
                                    @Nullable BlockState remains) {
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) return ItemStack.EMPTY;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity != null) {
            for (ItemStack drop : Internals.getDrops(state, level, pos, blockEntity, player, player.getMainHandItem())) {
                if (drop.getItem() == item) return drop;
            }
        }
        int count = Inventories.itemsIn(state);
        if (remains != null && remains.getBlock() == state.getBlock()) count -= Inventories.itemsIn(remains);
        return count > 0 ? new ItemStack(item, count) : ItemStack.EMPTY;
    }

    private @Nullable List<PlannedBlock> plan(ServerPlayer player, Settings settings, BuildRequest request) {
        Limits limits = settings.limits(player.isCreative());
        // the mod doesn't tell us if a preview was anchored, so this has to apply to every build
        if (!isWithinReach(player, request, limits.reach() + REACH_TOLERANCE + config.anchorDistance())) {
            player.getBukkitEntity().sendActionBar(Component.text("Too far away to build here"));
            return null;
        }
        ServerLevel level = Internals.levelOf(player);
        String dimension = level.getWorld().getKey().toString();
        List<Modifier> active = modifiers.get(player.getUUID()).stream().filter(m -> m.isActiveIn(dimension)).toList();
        Predicate<Pos> insideWorld = pos -> !level.isOutsideBuildHeight(pos.y())
                && level.getWorldBorder().isWithinBounds(toBlockPos(pos));
        List<PlannedBlock> blocks = BuildPlan.create(request.mode(), request.first(), request.second(), request.third(),
                request.options(), active, limits, insideWorld);
        if (blocks != null && request.protectTileEntities()) {
            blocks.removeIf(block -> {
                BlockPos pos = toBlockPos(block.pos());
                return level.isLoaded(pos) && level.getBlockEntity(pos) != null;
            });
        }
        return blocks;
    }

    private static boolean isWithinReach(ServerPlayer player, BuildRequest request, double reach) {
        AABB clicked = new AABB(toBlockPos(request.first())).minmax(new AABB(toBlockPos(request.second())));
        if (request.third() != null) clicked = clicked.minmax(new AABB(toBlockPos(request.third())));
        return clicked.distanceToSqr(player.getEyePosition()) <= reach * reach;
    }

    private boolean isSpawnProtected(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (Internals.mayInteract(level, player, pos)) return false;
        refused++;
        return true;
    }

    private void finish(ServerPlayer player, List<Change> changes) {
        history.record(player.getUUID(), new History.Operation(Internals.levelOf(player).dimension(), changes));
        Inventories.sync(player);
        // the preview can't know about claims, so say why there are holes
        if (refused > 0) {
            player.getBukkitEntity().sendActionBar(
                    Component.text(refused == 1 ? "1 block was protected" : refused + " blocks were protected"));
        }
    }

    private boolean paysWithItems(ServerPlayer player) {
        return !player.isCreative() && config.requireItems();
    }

    private static BlockPos toBlockPos(Pos pos) {
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    private static void message(ServerPlayer player, String key, String fallback, Object... args) {
        Component[] values = new Component[args.length];
        for (int i = 0; i < args.length; i++) values[i] = Component.text(String.valueOf(args[i]));
        player.getBukkitEntity().sendActionBar(
                Component.translatable("effortlessbuilding.message." + key, fallback, values));
    }
}
