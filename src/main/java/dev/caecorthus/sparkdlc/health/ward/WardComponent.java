package dev.caecorthus.sparkdlc.health.ward;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:ward} (player, NEVER_COPY, saved; synced to its owner and to the settled
 * spectators of a running round, exactly as the body-health pool is, {@code BodyHealthSpectators}): the ward (灵障) of a
 * player, the layer of the body-health system in front of the body (owner 2026-12-13, asked for as "护盾" under a
 * name still to be chosen, because the mod's shields are layers that each take one whole attack). One number of body
 * points for the whole player, not one per part, with no upper limit; while it is above 0 it takes every body point
 * of a hit that lands on the pool before armour and the parts do ({@code BodyDamageService#land}, step 4a). Nothing
 * restores it by itself. Server-authoritative; other features change it through {@link Wards}, never here.
 * NBT: {@value #POINTS_KEY} (int, absent = 0). Sync packet: one VarInt.
 * 稳定 CCA 契约 {@code sparkdlc:ward}（玩家，NEVER_COPY，随存档保存；与部位血量池完全一样，只同步给拥有者与已确认的进行中对局
 * 旁观者，{@code BodyHealthSpectators}）：玩家的灵障，即部位血量系统中挡在身体之前的
 * 那一层（所有者 2026-12-13，以“护盾”提出、名称待定，因为本模组的护盾是每层承受一整次攻击的层数）。整名玩家只有一个以部位伤害点
 * 计的数值，不分部位，没有上限；只要它大于 0，落到血量池上的受击的每一点伤害都先由它承受，然后才轮到护甲与各部位
 * （{@code BodyDamageService#land} 第 4a 步）。它不会自行恢复。以服务端为准；其他功能经由 {@link Wards} 修改，不直接写这里。
 * NBT：{@value #POINTS_KEY}（int，缺失即 0）。同步包：一个 VarInt。
 */
public final class WardComponent implements AutoSyncedComponent {
    public static final ComponentKey<WardComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("ward"), WardComponent.class);
    static final String POINTS_KEY = "Points";

    private final PlayerEntity player;
    private int points;

    public WardComponent(PlayerEntity player) {
        this.player = player;
    }

    /** The ward's body points, 0 when the player has none. / 灵障的点数，没有灵障时为 0。 */
    public int points() {
        return points;
    }

    /** Server only: sets the ward, with a sync when it changed; returns the stored value. / 仅服务端：设置灵障，变化时同步；返回存入的值。 */
    int set(int value) {
        int next = WardRules.clamp(value);
        if (next != points) {
            points = next;
            sync();
        }
        return points;
    }

    /**
     * Server only: takes up to {@code incoming} body points from the ward and returns how many it took.
     * 仅服务端：从灵障中扣除至多 {@code incoming} 点并返回实际扣除的点数。
     */
    int soak(int incoming) {
        int soaked = WardRules.soaked(points, incoming);
        if (soaked > 0) {
            points -= soaked;
            sync();
        }
        return soaked;
    }

    private void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        // As the pool it stands in front of: the owner and the spectators, never an opponent standing nearby.
        // 与它所挡在前面的血量池相同：拥有者与旁观者，绝不发给站在附近的对手。
        return recipient == player || BodyHealthSpectators.receives(recipient);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(points);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        points = WardRules.clamp(buf.readVarInt());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        points = tag.contains(POINTS_KEY, NbtElement.NUMBER_TYPE) ? WardRules.clamp(tag.getInt(POINTS_KEY)) : 0;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (points > 0) {
            tag.putInt(POINTS_KEY, points);
        }
    }
}
