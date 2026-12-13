/*
 * Port of the payload of StarRailExpress's
 * io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity, licensed GPL-3.0 by
 * its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The trigger runtime — pass-through
 * teleports, force kills, blackout redstone — is owned by the scene signals of a live round,
 * which parse the same archived document this entity round-trips; the entity itself keeps the
 * data exactly as the archive stores it.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * The entity-interaction payload registered under the legacy
 * {@code trainmurdermystery:entity_interaction_block} type and shared by both the block and the
 * panel variants, exactly like the source mod. Every key round-trips verbatim: the
 * {@code Conditions}/{@code Actions} trigger lists as raw compounds (their inner schema is the
 * source mod's own and this port never edits it), the teleport-point pair
 * {@code IsTeleportPoint}/{@code TeleportPointId}, the collision pair, both cooldown counters
 * and the task-marker fields. {@code BlockCooldownEndGameTime} is deliberately not persisted —
 * the original itself drops it as cross-round garbage.
 * <p>
 * 实体交互载荷，注册在旧 trainmurdermystery:entity_interaction_block 类型下，与源模组一致由方块与
 * 镶板两种变体共用。每个键逐字往返：Conditions/Actions 触发表为原始复合（其内部模式属于源模组自身，
 * 本移植从不编辑）、传送点对 IsTeleportPoint/TeleportPointId、碰撞对、两个冷却计数与任务路标字段。
 * BlockCooldownEndGameTime 刻意不持久化——原作自身也将它作为跨局垃圾丢弃。
 */
public class OriginalEntityInteractionBlockEntity extends BlockEntity {
    private NbtList conditions = new NbtList();
    private NbtList actions = new NbtList();
    private int cooldownTicks = 40;
    private boolean collisionEnabled;
    private int collisionRemainingTicks;
    private boolean isTeleportPoint;
    private int teleportPointId = -1;
    private int blockCooldownTicks;
    private boolean isTaskMarker;
    private int taskMarkerColor = 0xFFFFFF;
    private String taskHighlightCondition = "NONE";
    private String taskHighlightTaskType = "*";
    private String taskHighlightCustomTaskId = "";
    private int taskInstinctId = 100;

    public OriginalEntityInteractionBlockEntity(BlockPos pos, BlockState state) {
        super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.ENTITY_INTERACTION_BLOCK), pos, state);
    }

    public boolean isTeleportPoint() {
        return isTeleportPoint;
    }

    public int teleportPointId() {
        return teleportPointId;
    }

    public NbtList conditions() {
        return conditions;
    }

    public NbtList actions() {
        return actions;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        NbtList conditionsOut = new NbtList();
        for (NbtElement element : conditions) {
            conditionsOut.add(element.copy());
        }
        nbt.put("Conditions", conditionsOut);
        NbtList actionsOut = new NbtList();
        for (NbtElement element : actions) {
            actionsOut.add(element.copy());
        }
        nbt.put("Actions", actionsOut);
        nbt.putInt("CooldownTicks", cooldownTicks);
        nbt.putBoolean("CollisionEnabled", collisionEnabled);
        nbt.putInt("CollisionRemainingTicks", collisionRemainingTicks);
        nbt.putBoolean("IsTeleportPoint", isTeleportPoint);
        nbt.putInt("TeleportPointId", teleportPointId);
        nbt.putInt("BlockCooldownTicks", blockCooldownTicks);
        nbt.putBoolean("IsTaskMarker", isTaskMarker);
        nbt.putInt("TaskMarkerColor", taskMarkerColor);
        nbt.putString("TaskHighlightCondition", taskHighlightCondition);
        nbt.putString("TaskHighlightTaskType", taskHighlightTaskType);
        nbt.putString("TaskHighlightCustomTaskId", taskHighlightCustomTaskId);
        nbt.putInt("TaskInstinctId", taskInstinctId);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        conditions = copyList(nbt.getList("Conditions", NbtElement.COMPOUND_TYPE));
        actions = copyList(nbt.getList("Actions", NbtElement.COMPOUND_TYPE));
        cooldownTicks = nbt.getInt("CooldownTicks");
        if (cooldownTicks == 0) {
            cooldownTicks = 40;
        }
        collisionEnabled = nbt.getBoolean("CollisionEnabled");
        collisionRemainingTicks = nbt.getInt("CollisionRemainingTicks");
        isTeleportPoint = nbt.getBoolean("IsTeleportPoint");
        teleportPointId = nbt.contains("TeleportPointId") ? nbt.getInt("TeleportPointId") : -1;
        blockCooldownTicks = nbt.getInt("BlockCooldownTicks");
        isTaskMarker = nbt.getBoolean("IsTaskMarker");
        taskMarkerColor = nbt.contains("TaskMarkerColor") ? nbt.getInt("TaskMarkerColor") : 0xFFFFFF;
        taskHighlightCondition = nbt.contains("TaskHighlightCondition") ? nbt.getString("TaskHighlightCondition") : "NONE";
        taskHighlightTaskType = nbt.getString("TaskHighlightTaskType");
        if (taskHighlightTaskType.isEmpty()) {
            taskHighlightTaskType = "*";
        }
        taskHighlightCustomTaskId = nbt.getString("TaskHighlightCustomTaskId");
        taskInstinctId = nbt.contains("TaskInstinctId") ? nbt.getInt("TaskInstinctId") : 100;
    }

    private static NbtList copyList(NbtList list) {
        NbtList copy = new NbtList();
        for (NbtElement element : list) {
            copy.add(element.copy());
        }
        return copy;
    }

    @Override
    public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
        return createNbt(registryLookup);
    }
}
