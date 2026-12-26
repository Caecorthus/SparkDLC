package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorDoorControlService;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The part of the Moment outside player inventories: loose guns and pried doors in the play area.
 * 孤行时刻中背包以外的快照：游玩区内的落地枪和被撬的门。 */
final class LoneWalkerWorldSnapshot {
    private final Map<UUID, NbtCompound> guns = new HashMap<>();
    private final Map<BlockPos, Door> intactDoors = new HashMap<>();

    private record Door(boolean open, int closeCountdown) {
    }

    void capture(ServerWorld world) {
        for (ItemEntity gun : groundGuns(world)) {
            guns.put(gun.getUuid(), gun.writeNbt(new NbtCompound()));
        }
        for (SmallDoorBlockEntity door : ConductorDoorControlService.doors(world)) {
            if (!door.isBlasted()) {
                intactDoors.put(door.getPos(), new Door(door.isOpen(), door.getCloseCountdown()));
            }
        }
    }

    void restore(ServerWorld world) {
        // A picked-up gun can drop again under a fresh UUID. Undo those drops before putting the originals back.
        // 捡起的枪再次掉落时会换 UUID。先撤销时刻内的掉落，再还原原来的枪。
        for (ItemEntity gun : groundGuns(world)) {
            if (!guns.containsKey(gun.getUuid())) {
                gun.discard();
            }
        }
        guns.forEach((id, data) -> {
            if (world.getEntity(id) == null) {
                ItemEntity gun = new ItemEntity(EntityType.ITEM, world);
                gun.readNbt(data);
                world.spawnEntity(gun);
            }
        });
        intactDoors.forEach((pos, before) -> {
            if (world.isChunkLoaded(pos) && world.getBlockEntity(pos) instanceof SmallDoorBlockEntity door
                    && door.isBlasted()) {
                door.setBlasted(false);
                if (door.isOpen() != before.open()) {
                    door.toggle(true);
                }
                door.setCloseCountdown(before.closeCountdown());
                door.sync();
            }
        });
    }

    void clear() {
        guns.clear();
        intactDoors.clear();
    }

    private static List<? extends ItemEntity> groundGuns(ServerWorld world) {
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        return world.getEntitiesByType(EntityType.ITEM,
                item -> area.contains(item.getPos()) && item.getStack().isIn(WatheItemTags.GUNS));
    }
}
