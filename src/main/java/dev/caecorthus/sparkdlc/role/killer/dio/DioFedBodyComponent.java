package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.entity.Entity;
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
 * Stable CCA contract {@code sparkdlc:dio_fed_body} on Wathe's body entity: the mark a Dio leaves on a body he fed on
 * (owner 2026-12-09: a body is fed on once; it stays where it is, and every other body feature, revivals included,
 * keeps working on it). Keyed by the body entity, so a player who is revived and dies again leaves a fresh body. Synced
 * to every client (a Dio's crosshair hint reads it) and saved with the body.
 * 位于 Wathe 尸体实体上的稳定 CCA 契约 {@code sparkdlc:dio_fed_body}：迪奥在吸食过的尸体上留下的标记（所有者 2026-12-09：一具尸体
 * 只能被吸食一次；尸体留在原地，其他所有尸体功能（包括复活）照常对它生效）。以尸体实体为键，因此被复活后再次死亡的玩家会留下
 * 一具新的尸体。同步给所有客户端（迪奥的准星提示读取它），并随尸体写入存档。
 */
public final class DioFedBodyComponent implements AutoSyncedComponent {
    public static final ComponentKey<DioFedBodyComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("dio_fed_body"), DioFedBodyComponent.class);

    private final PlayerBodyEntity body;
    private boolean fed;

    public DioFedBodyComponent(PlayerBodyEntity body) {
        this.body = body;
    }

    /** Both sides. / 两端可用。 */
    public static boolean isFed(@Nullable Entity entity) {
        return entity instanceof PlayerBodyEntity corpse && KEY.get(corpse).fed;
    }

    /** Server only. / 仅服务端。 */
    public void mark() {
        if (!fed) {
            fed = true;
            KEY.sync(body);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return true;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(fed);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        fed = buf.readBoolean();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        fed = tag.getBoolean("Fed");
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (fed) {
            tag.putBoolean("Fed", true);
        }
    }
}
