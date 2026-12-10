/*
 * Derived from StarRailExpress OraPunchManager and BowenBadgeItem at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;

import static dev.doctor4t.wathe.api.event.DoorInteraction.DoorInteractionResult.HANDLED;
import static dev.doctor4t.wathe.api.event.DoorInteraction.DoorInteractionResult.PASS;

/**
 * The Ora Fist on doors (owner 2026-12-09: "右键列车门可以将其打开(包括铁门)"), on Wathe's {@code DoorInteraction.EVENT},
 * shaped like {@code SpareKeyDoors}. Runs on both logical sides: the client predicts HANDLED with the same checks and
 * only the server toggles the door. The fist in the main hand (the stack Wathe puts in the event) opens what
 * {@link OraFistRules#opensDoor} names, free and without a cooldown, with the lockpick's sound and no tamper mark, as
 * StarRailExpress's lockpick branch does. Everything else PASSes to Wathe: a jammed door keeps its own "jammed"
 * answer, an open one closes by the normal click. Reads the item only, never a role.
 * 欧拉一拳开门（所有者 2026-12-09：“右键列车门可以将其打开(包括铁门)”），挂在 Wathe 的 {@code DoorInteraction.EVENT} 上，结构与
 * {@code SpareKeyDoors} 相同。两个逻辑端都运行：客户端用同样的判定预测 HANDLED，只有服务端切换门。主手的欧拉一拳（Wathe 放入事件
 * 的那一格）打开 {@link OraFistRules#opensDoor} 所列的门，不花费、无冷却，带开锁器的声音且不留撬痕，与残月的开锁器分支相同。其余
 * 一律 PASS 给 Wathe：被卡住的门保持其自身的“卡住”提示，已开的门按普通点击关闭。只读取物品，绝不读取职业。
 */
public final class OraFistDoors {
    private static boolean registered;

    private OraFistDoors() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        DoorInteraction.EVENT.register(OraFistDoors::interact);
    }

    private static DoorInteraction.DoorInteractionResult interact(DoorInteraction.DoorInteractionContext context) {
        PlayerEntity player = context.getPlayer();
        // Creative opens through Wathe's own creative path; a bound player's hands are tied.
        // 创造模式经 Wathe 自身的创造路径开门；被绑定的玩家动不了手。
        if (player == null || player.isSpectator() || player.isCreative()
                || !context.getHandItem().isOf(SparkDlcItems.oraFist())
                || !(context.getEntity() instanceof SmallDoorBlockEntity door)
                || OraFistHold.isHeld(player)) {
            return PASS;
        }
        var world = context.getWorld();
        BlockPos lowerPos = context.getLowerPos();
        SmallDoorBlockEntity neighbor = SmallDoorBlock.getNeighborDoorEntity(world.getBlockState(lowerPos), world,
                lowerPos);
        if (!OraFistRules.opensDoor(door.isOpen(), door.isBlasted(),
                door.isJammed() || neighbor != null && neighbor.isJammed(),
                context.getDoorType() == DoorInteraction.DoorType.TRAIN_DOOR, context.requiresKey(),
                GameWorldComponent.KEY.get(world).isRunning())) {
            return PASS;
        }
        if (world.isClient()) {
            return HANDLED;
        }
        // toggle already moves the paired leaf; a same-tick repeat is ignored by Wathe.
        // toggle 已联动另一扇门；同一刻的重复切换会被 Wathe 忽略。
        door.toggle(false);
        if (door.isOpen()) {
            world.playSound(null, lowerPos.getX() + 0.5D, lowerPos.getY() + 1.0D, lowerPos.getZ() + 0.5D,
                    WatheSounds.ITEM_LOCKPICK_DOOR, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        return HANDLED;
    }
}
