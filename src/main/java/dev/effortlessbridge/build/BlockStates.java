package dev.effortlessbridge.build;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;

final class BlockStates {

    private BlockStates() {}

    static BlockState transform(BlockState state, PlannedBlock block) {
        if (block.mirrorX()) state = state.mirror(Mirror.FRONT_BACK);
        if (block.mirrorZ()) state = state.mirror(Mirror.LEFT_RIGHT);
        if (block.mirrorY()) state = flipVertically(state);
        return switch (block.quarterTurns()) {
            case 1 -> state.rotate(Rotation.CLOCKWISE_90);
            case 2 -> state.rotate(Rotation.CLOCKWISE_180);
            case 3 -> state.rotate(Rotation.COUNTERCLOCKWISE_90);
            default -> state;
        };
    }

    // vanilla has no vertical mirror
    private static BlockState flipVertically(BlockState state) {
        if (state.hasProperty(BlockStateProperties.HALF)) {
            Half half = state.getValue(BlockStateProperties.HALF);
            state = state.setValue(BlockStateProperties.HALF, half == Half.TOP ? Half.BOTTOM : Half.TOP);
        }
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals("facing")) return flipFacing(state, property);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState flipFacing(BlockState state, Property<T> property) {
        if (!(state.getValue(property) instanceof Direction facing) || facing.getAxis() != Direction.Axis.Y) return state;
        return property.getValue(facing.getOpposite().getSerializedName())
                .map(opposite -> state.setValue(property, opposite)).orElse(state);
    }

    // these need a second block, which we don't place
    static boolean spansTwoBlocks(Block block) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART);
    }
}
