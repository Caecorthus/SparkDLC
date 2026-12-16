package dev.caecorthus.sparkdlc.item.handcuffs;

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
 * Stable CCA contract {@code sparkdlc:handcuffed} (NEVER_COPY, transient): whether its owner wears Handcuffs (手铐,
 * owner 2026-12-16). Synced to everyone who tracks the owner: the wearer's own client locks its hands with it, every
 * other client draws the arms tied behind the back. It says nothing about a role. Only {@link HandcuffsService}
 * writes it.
 * 稳定 CCA 契约 {@code sparkdlc:handcuffed}（NEVER_COPY，不保存）：拥有者是否戴着手铐（所有者 2026-12-16）。同步给所有追踪
 * 拥有者的玩家：佩戴者自己的客户端据此锁住双手，其他客户端据此把双臂画成反绑在背后。它不含任何职业信息。只有
 * {@link HandcuffsService} 写入。
 */
public final class HandcuffedComponent implements AutoSyncedComponent {
    public static final ComponentKey<HandcuffedComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("handcuffed"),
            HandcuffedComponent.class
    );

    private final PlayerEntity player;
    private boolean cuffed;

    public HandcuffedComponent(PlayerEntity player) {
        this.player = player;
    }

    public boolean cuffed() {
        return cuffed;
    }

    /** Server only: writes the state and syncs it when it changed. / 仅服务端：写入并在变化时同步。 */
    void set(boolean next) {
        if (cuffed == next) {
            return;
        }
        cuffed = next;
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Transient on purpose: cuffs last at most a round and never survive a restart. / 有意不保存：手铐至多持续一局，不跨重启。
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        cuffed = false;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(cuffed);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        cuffed = buf.readBoolean();
    }
}
