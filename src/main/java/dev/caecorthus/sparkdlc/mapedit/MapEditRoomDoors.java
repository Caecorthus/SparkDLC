package dev.caecorthus.sparkdlc.mapedit;

import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.TrainDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;

/** Edits the original Wathe door entities, preserving their state and native key checks. */
final class MapEditRoomDoors {
    enum Result { BOUND, UNBOUND, UNCHANGED, INVALID_ROOM, DUPLICATE_KEY, INVALID_DOOR, OTHER_ROOM }

    private MapEditRoomDoors() { }

    static Result change(ServerPlayerEntity player, NbtCompound config, int roomIndex, BlockPos hit, boolean bind) {
        var rooms = MapEditConfig.rooms(config);
        if (roomIndex < 0 || roomIndex >= rooms.size() || blankName(rooms.get(roomIndex))) return Result.INVALID_ROOM;
        String key = rooms.get(roomIndex).displayName(roomIndex);
        for (int i = 0; i < rooms.size(); i++) {
            if (i != roomIndex && !blankName(rooms.get(i)) && key.equals(rooms.get(i).displayName(i))) {
                return Result.DUPLICATE_KEY;
            }
        }

        var world = player.getServerWorld();
        if (!player.canInteractWithBlockAt(hit, 0.0) || !world.getWorldBorder().contains(hit)
                || world.isOutOfHeightLimit(hit) || !world.isChunkLoaded(hit)) return Result.INVALID_DOOR;
        BlockState clicked = world.getBlockState(hit);
        if (!roomDoor(clicked)) return Result.INVALID_DOOR;
        BlockPos lower = clicked.get(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? hit : hit.down();
        BlockState state = world.getBlockState(lower);
        if (!roomDoor(state) || !state.isOf(clicked.getBlock()) || state.get(SmallDoorBlock.HALF) != DoubleBlockHalf.LOWER
                || !(world.getBlockEntity(lower) instanceof SmallDoorBlockEntity door)) return Result.INVALID_DOOR;

        // Wathe opens both leaves together. Keep their locks in sync without loading adjacent chunks.
        BlockPos side = lower.offset(state.get(SmallDoorBlock.FACING).rotateYCounterclockwise());
        if (!world.isChunkLoaded(side)) return Result.INVALID_DOOR;
        var neighbor = SmallDoorBlock.getNeighborDoorEntity(state, world, lower);
        List<SmallDoorBlockEntity> leaves = neighbor == null ? List.of(door) : List.of(door, neighbor);
        if (!bind && leaves.stream().anyMatch(leaf -> !leaf.getKeyName().isEmpty() && !leaf.getKeyName().equals(key))) {
            return Result.OTHER_ROOM;
        }
        String nextKey = bind ? key : "";
        if (leaves.stream().allMatch(leaf -> leaf.getKeyName().equals(nextKey))) return Result.UNCHANGED;
        try (var ignored = MapEditChangeLedger.begin(player)) {
            for (var leaf : leaves) {
                if (leaf.getKeyName().equals(nextKey)) continue;
                MapEditChangeLedger.beforeBlockWrite(world, leaf.getPos());
                leaf.setKeyName(nextKey);
                leaf.markDirty();
                world.getChunkManager().markForUpdate(leaf.getPos());
            }
        }
        return bind ? Result.BOUND : Result.UNBOUND;
    }

    private static boolean blankName(MapEditConfig.Room room) {
        return room.name() != null && room.name().isBlank();
    }

    private static boolean roomDoor(BlockState state) {
        return state.getBlock() instanceof SmallDoorBlock && !(state.getBlock() instanceof TrainDoorBlock);
    }
}
