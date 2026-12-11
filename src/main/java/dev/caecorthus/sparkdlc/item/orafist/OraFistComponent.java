/*
 * Derived from StarRailExpress OraPunchManager and BowenBadgeItem at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:ora_fist} (NEVER_COPY, transient): which side of a running Ora Fist rush its
 * owner is on. Synced to everyone who tracks the owner: the rusher's side drives the arm flurry on every client, the
 * bound side locks the bound player's own keys (through {@link OraFistHold} and the Control Expert stun seam). It says
 * nothing about a role. Server authority is {@link OraFistService}'s session table, which writes this field when a
 * rush starts and zeroes it whenever one ends.
 * 稳定 CCA 契约 {@code sparkdlc:ora_fist}（NEVER_COPY，不保存）：拥有者处于进行中欧拉连打的哪一方。同步给所有追踪拥有者的玩家：
 * 出拳方驱动各客户端上的连打手臂动画，被绑定方锁住被绑定玩家自己的按键（经 {@link OraFistHold} 与控场专家眩晕接缝）。它不含任何
 * 职业信息。服务端权威是 {@link OraFistService} 的会话表：连打开始时写入该字段，任何结束都会清零。
 */
public final class OraFistComponent implements AutoSyncedComponent {
    public static final ComponentKey<OraFistComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("ora_fist"),
            OraFistComponent.class
    );

    /** The owner's part in a running rush. / 拥有者在进行中连打里的角色。 */
    public enum Side {
        NONE,
        RUSHING,
        BOUND;

        static Side byIndex(int index) {
            Side[] values = values();
            return index >= 0 && index < values.length ? values[index] : NONE;
        }
    }

    private final PlayerEntity player;
    private Side side = Side.NONE;

    public OraFistComponent(PlayerEntity player) {
        this.player = player;
    }

    public Side side() {
        return side;
    }

    /** Server only: writes the side and syncs it when it changed. / 仅服务端：写入并在变化时同步。 */
    void set(Side next) {
        Side value = next == null ? Side.NONE : next;
        if (side == value) {
            return;
        }
        side = value;
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Transient on purpose: a saved side could outlive its server-side session. / 有意不保存：存档中的状态可能比服务端会话活得更久。
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        side = Side.NONE;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeByte(side.ordinal());
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        side = Side.byIndex(buf.readByte());
    }
}
