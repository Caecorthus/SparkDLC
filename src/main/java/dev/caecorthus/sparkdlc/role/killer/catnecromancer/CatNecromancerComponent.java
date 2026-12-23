package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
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
 * Stable CCA contract {@code sparkdlc:cat_necromancer_player} (NEVER_COPY): the absolute world tick at which the Cat
 * Necromancer may raise a corpse again, synced only to its owner (whose HUD counts it down against the client world
 * clock), and the revivals a Conscience Cat Necromancer bought in her shop (owner 2026-12-11), synced the same way.
 * NBT keeps both across a mid-round relog; role assignment and Wathe's {@code ResetPlayer} clear them.
 * 稳定 CCA 契约 {@code sparkdlc:cat_necromancer_player}（NEVER_COPY）：猫娘召唤师可以再次复活尸体的绝对世界刻，只同步给本人
 * （本人 HUD 依据客户端世界时钟倒数），以及善良猫娘召唤师在商店买下的复活次数（所有者 2026-12-11），同样只同步给本人。
 * NBT 使两者在局中重新登录后保留；身份分配与 Wathe 的 {@code ResetPlayer} 会清空它们。
 */
public final class CatNecromancerComponent implements AutoSyncedComponent {
    public static final ComponentKey<CatNecromancerComponent> KEY = ComponentRegistry.getOrCreate(
            CatNecromancerRules.ROLE_ID.withSuffixedPath("_player"), CatNecromancerComponent.class);
    static final String REVIVE_READY_TICK = "ReviveReadyTick";
    static final String BOUGHT_REVIVES = "BoughtRevives";

    private final PlayerEntity player;
    private long reviveReadyTick;
    private int boughtRevives;

    public CatNecromancerComponent(PlayerEntity player) {
        this.player = player;
    }

    public long reviveReadyTick() {
        return reviveReadyTick;
    }

    /** Ticks until the next revival is allowed at world time {@code now}; 0 when ready. / 在世界时间 now 时距下次可复活的刻数，就绪为 0。 */
    public int reviveCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(reviveReadyTick, now);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setReviveReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != reviveReadyTick) {
            reviveReadyTick = next;
            sync();
        }
    }

    /** Revivals bought in the shop and not used yet. / 在商店买下、尚未使用的复活次数。 */
    public int boughtRevives() {
        return boughtRevives;
    }

    /** Server only: one more revival bought. / 仅服务端：多买下一次复活。 */
    public void addBoughtRevive() {
        boughtRevives++;
        sync();
    }

    /** Server only: uses one bought revival; false when none is left. / 仅服务端：使用一次买下的复活；没有剩余时返回 false。 */
    public boolean spendBoughtRevive() {
        if (boughtRevives <= 0) {
            return false;
        }
        boughtRevives--;
        sync();
        return true;
    }

    /** Server only: a fresh round, ready, nothing bought. / 仅服务端：新的一局，就绪，未买任何复活。 */
    public void clear() {
        setReviveReadyTick(0L);
        if (boughtRevives != 0) {
            boughtRevives = 0;
            sync();
        }
    }

    private void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarLong(reviveReadyTick);
        buf.writeVarInt(boughtRevives);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        reviveReadyTick = Math.max(0L, buf.readVarLong());
        boughtRevives = Math.max(0, buf.readVarInt());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        reviveReadyTick = Math.max(0L, tag.getLong(REVIVE_READY_TICK));
        boughtRevives = Math.max(0, tag.getInt(BOUGHT_REVIVES));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (reviveReadyTick > 0L) {
            tag.putLong(REVIVE_READY_TICK, reviveReadyTick);
        }
        if (boughtRevives > 0) {
            tag.putInt(BOUGHT_REVIVES, boughtRevives);
        }
    }
}
