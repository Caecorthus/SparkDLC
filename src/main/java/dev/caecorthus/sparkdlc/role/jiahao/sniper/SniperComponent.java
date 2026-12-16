package dev.caecorthus.sparkdlc.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:sniper_player} (NEVER_COPY, never saved), synced to its owner only: whether
 * this Sniper lies prone (owner 2026-12-16). The server alone flips it ({@link SniperProneService}); the owner's
 * client holds its own crawl pose from it, and everyone else sees the pose the server syncs. Not written to NBT, so a
 * relog or a restart stands the player up.
 * 稳定 CCA 契约 {@code sparkdlc:sniper_player}（NEVER_COPY，从不存盘），只同步给本人：这名狙击手是否趴下（所有者
 * 2026-12-16）。只有服务端切换它（{@link SniperProneService}）；本人客户端据此保持自己的匍匐姿势，其他人看到的是服务端同步的
 * 姿势。不写入 NBT，因此重新登录或重启后玩家是站着的。
 */
public final class SniperComponent implements AutoSyncedComponent {
    public static final ComponentKey<SniperComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("sniper_player"), SniperComponent.class);

    private final PlayerEntity player;
    private boolean prone;

    public SniperComponent(PlayerEntity player) {
        this.player = player;
    }

    public boolean isProne() {
        return prone;
    }

    /**
     * Both sides (the server and the owner's client): whether {@code player} is held in the crawl pose this tick.
     * Asked every tick for every server player, so it is one field read for everyone who is not prone.
     * 两端（服务端与本人客户端）：该玩家本刻是否被保持在匍匐姿势。服务端每刻对每名玩家询问，因此对没有趴下的人只是一次字段读取。
     */
    public static boolean forcesCrawl(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        SniperComponent state = KEY.getNullable(player);
        return state != null && state.prone && SniperRules.forcesCrawl(true, player.isSpectator(),
                player.hasVehicle(), player.isSleeping());
    }

    /** Server only. / 仅服务端。 */
    void setProne(boolean prone) {
        if (this.prone != prone) {
            this.prone = prone;
            if (player instanceof ServerPlayerEntity) {
                KEY.sync(player);
            }
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(prone);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        prone = buf.readBoolean();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
