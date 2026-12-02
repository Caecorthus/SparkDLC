package dev.caecorthus.sparkdlc.role.civilian.coroner;

import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.api.event.DoorStateChanged;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.DoorBlockEntity;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.item.RepairToolItem;
import org.agmas.noellesroles.packet.EngineerDoorHighlightS2CPacket;

/**
 * The NoellesRoles repair tool's door actions (repair a pried door, unjam, lock) for every holder NoellesRoles itself
 * leaves out, and the Engineer's door notices for a Coroner in that disguise.
 * NoellesRoles 维修工具的门上操作（修好被撬的门、解开卡住的门、锁门），面向 NoellesRoles 自己不处理的所有持有者；以及伪装成工程师的
 * 验尸官所获得的工程师门提示。
 *
 * <p>NoellesRoles' own listener only acts for {@code isRole(player, ENGINEER)}, so the tool did nothing on a door in
 * anybody else's hands. Since 2026-12-01 (owner: a standalone item is never bound to a role) this listener takes every
 * other living participant who holds the tool, with the same three actions and the tool's own cooldown; until then it
 * took only a Coroner in the Engineer disguise. The real Engineer stays with NoellesRoles' listener (same predicate,
 * so exactly one of the two acts). The door notices and highlight are the Engineer's passive and stay with the
 * Engineer and a Coroner in that disguise.
 * NoellesRoles 原实现只在 {@code isRole(player, ENGINEER)} 时生效，因此维修工具在其他人手里对门毫无作用。自 2026-12-01 起
 * （所有者：单独作为物品的东西永远不绑定角色），本监听器接管其余所有持有该工具的存活参与者，三种操作与工具自身的冷却都相同；此前它
 * 只接管伪装成工程师的验尸官。真实工程师仍由 NoellesRoles 的监听器处理（判定相同，因此两者恰有一个生效）。门提示与高亮是工程师的
 * 被动，仍只属于工程师与伪装成工程师的验尸官。</p>
 */
public final class CoronerEngineerService {
    private static boolean registered;

    private CoronerEngineerService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        DoorInteraction.EVENT.register(CoronerEngineerService::doorInteraction);
        DoorStateChanged.BLAST.register((world, pos, doorEntity) -> notifyCoronerEngineers(world, pos,
                "tip.engineer.door_blasted"));
        DoorStateChanged.JAM.register((world, pos, doorEntity) -> notifyCoronerEngineers(world, pos,
                "tip.engineer.door_jammed"));
    }

    private static DoorInteraction.DoorInteractionResult doorInteraction(DoorInteraction.DoorInteractionContext context) {
        if (!context.getHandItem().isOf(ModItems.REPAIR_TOOL) || !context.isServerSide()) {
            return DoorInteraction.DoorInteractionResult.PASS;
        }
        if (!(context.getPlayer() instanceof ServerPlayerEntity player) || !handlesDoorUse(player)) {
            return DoorInteraction.DoorInteractionResult.PASS;
        }
        if (player.getItemCooldownManager().isCoolingDown(ModItems.REPAIR_TOOL)) {
            return DoorInteraction.DoorInteractionResult.DENY;
        }

        DoorBlockEntity entity = context.getEntity();
        World world = context.getWorld();
        BlockPos lowerPos = context.getLowerPos();
        BlockState state = world.getBlockState(lowerPos);

        if (entity.isBlasted()) {
            entity.setBlasted(false);
            if (entity.isOpen()) {
                entity.toggle(false);
            }
            entity.sync();
            if (entity instanceof SmallDoorBlockEntity) {
                SmallDoorBlockEntity neighbor = SmallDoorBlock.getNeighborDoorEntity(state, world, lowerPos);
                if (neighbor != null && neighbor.isBlasted()) {
                    neighbor.setBlasted(false);
                    if (neighbor.isOpen()) {
                        neighbor.toggle(false);
                    }
                    neighbor.sync();
                }
            }
            finishRepairToolAction(player, world, lowerPos, "tip.engineer.repaired", "repair",
                    WatheSounds.BLOCK_DOOR_TOGGLE, 1.2F);
            return DoorInteraction.DoorInteractionResult.HANDLED;
        }

        if (entity.isJammed()) {
            entity.setJammed(0);
            entity.sync();
            if (entity instanceof SmallDoorBlockEntity) {
                SmallDoorBlockEntity neighbor = SmallDoorBlock.getNeighborDoorEntity(state, world, lowerPos);
                if (neighbor != null && neighbor.isJammed()) {
                    neighbor.setJammed(0);
                    neighbor.sync();
                }
            }
            finishRepairToolAction(player, world, lowerPos, "tip.engineer.unlocked", "unlock",
                    WatheSounds.ITEM_LOCKPICK_DOOR, 1.2F);
            return DoorInteraction.DoorInteractionResult.HANDLED;
        }

        entity.setJammed(GameConstants.JAMMED_DOOR_TIME);
        if (entity.isOpen()) {
            entity.toggle(false);
        }
        entity.sync();
        if (entity instanceof SmallDoorBlockEntity) {
            SmallDoorBlockEntity neighbor = SmallDoorBlock.getNeighborDoorEntity(state, world, lowerPos);
            if (neighbor != null) {
                neighbor.setJammed(GameConstants.JAMMED_DOOR_TIME);
                if (neighbor.isOpen()) {
                    neighbor.toggle(false);
                }
                neighbor.sync();
            }
        }
        finishRepairToolAction(player, world, lowerPos, "tip.engineer.locked", "lock",
                WatheSounds.BLOCK_DOOR_LOCKED, 0.8F);
        return DoorInteraction.DoorInteractionResult.HANDLED;
    }

    /**
     * A living participant NoellesRoles' own repair-tool listener passes over: anybody but its Engineer (the same
     * {@code isRole} test, which the Black Raven's acting overlay widens on both listeners alike). No role is read
     * beyond leaving the Engineer to that listener.
     * NoellesRoles 自身的维修工具监听器不处理的存活参与者：除它的工程师之外的任何人（同一个 {@code isRole} 判定，黑羽鸦的扮演
     * 覆盖对两个监听器同样放宽）。除了把工程师留给那个监听器之外，不读取职业。
     */
    static boolean handlesDoorUse(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameWorldComponent.KEY.get(player.getWorld()).isRole(player, Noellesroles.ENGINEER);
    }

    private static void finishRepairToolAction(
            ServerPlayerEntity player,
            World world,
            BlockPos lowerPos,
            String messageKey,
            String action,
            net.minecraft.sound.SoundEvent sound,
            float pitch
    ) {
        player.getItemCooldownManager().set(ModItems.REPAIR_TOOL, RepairToolItem.COOLDOWN_TICKS);
        player.sendMessage(Text.translatable(messageKey), true);
        world.playSound(null, lowerPos.getX() + .5f, lowerPos.getY() + 1, lowerPos.getZ() + .5f,
                sound, net.minecraft.sound.SoundCategory.BLOCKS, 1f, pitch);

        NbtCompound extra = new NbtCompound();
        GameRecordManager.putBlockPos(extra, "pos", lowerPos);
        extra.putString("action", action);
        GameRecordManager.recordItemUse(player, net.minecraft.registry.Registries.ITEM.getId(ModItems.REPAIR_TOOL),
                null, extra);
    }

    private static void notifyCoronerEngineers(World world, BlockPos pos, String messageKey) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (CoronerService.hasEngineerDisguise(player) && GameFunctions.isPlayerPlayingAndAlive(player)) {
                player.sendMessage(Text.translatable(messageKey), true);
                ServerPlayNetworking.send(player, new EngineerDoorHighlightS2CPacket(pos));
            }
        }
    }
}
