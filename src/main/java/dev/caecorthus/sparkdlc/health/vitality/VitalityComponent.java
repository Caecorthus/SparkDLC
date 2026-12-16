package dev.caecorthus.sparkdlc.health.vitality;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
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
 * Stable CCA contract {@code sparkdlc:vitality} (player, NEVER_COPY, not saved; synced to its owner and to the settled
 * spectators of a round, as the body-health pool is): a life that is one number instead of nine body parts, behind a
 * shield that comes back (owner 2026-12-15, for the Sack Ghost and the Vengeful Spirits of the Rain-Prayer Village:
 * HP as in CS2, which nothing restores, and a thick shield like SCP: Secret Laboratory's Hume Shield). While
 * {@link #active()} every hit that lands on the pool is taken here and the nine parts stay full and untouched
 * ({@code BodyDamageService#land}, step 4b); inactive (no maximum) is the state of every other player. Changed only
 * through {@link VitalityService}. Nothing is saved: whoever leaves or meets a restart in a round joins it again as
 * somebody who stands up with a fresh life, and a saved one would outlive a round that ended while its player was
 * away. Sync packet: the four numbers as VarInts.
 * 稳定 CCA 契约 {@code sparkdlc:vitality}（玩家，NEVER_COPY，不存盘；与部位血量池一样只同步给拥有者与已确认的对局旁观者）：
 * 以一个数值代替九个部位、并挡在可恢复护盾之后的生命（所有者 2026-12-15，供祈雨村的布袋鬼与怨灵使用：血量如 CS2，无法恢复；另有
 * 一层如 SCP：秘密实验室休谟护盾那样厚的护盾）。{@link #active()} 期间，每一次落到血量池上的受击都由它承受，九个部位保持满血、不被
 * 触碰（{@code BodyDamageService#land} 第 4b 步）；未启用（没有上限）是其他所有玩家的状态。只经由 {@link VitalityService} 修改。
 * 不保存任何内容：在对局中离开或遇到重启的人，重新加入后会带着全新的生命站起；而存盘的生命会比在其玩家离开期间结束的对局活得
 * 更久。同步包：四个值的 VarInt。
 */
public final class VitalityComponent implements AutoSyncedComponent {
    public static final ComponentKey<VitalityComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("vitality"), VitalityComponent.class);

    private final PlayerEntity player;
    private int hp;
    private int maxHp;
    private int shield;
    private int maxShield;
    // Server only: ticks since the last hit. / 仅服务端：距上次受击的 tick 数。
    private int quietTicks;

    public VitalityComponent(PlayerEntity player) {
        this.player = player;
    }

    /** Whether this player's life is the one number here. / 该玩家的生命是否为这里的单一数值。 */
    public boolean active() {
        return maxHp > 0;
    }

    public int hp() {
        return hp;
    }

    public int maxHp() {
        return maxHp;
    }

    public int shield() {
        return shield;
    }

    public int maxShield() {
        return maxShield;
    }

    /** Server only: a full life with these maxima; a maximum HP of 0 ends it. / 仅服务端：以这些上限开始一条满的生命；血量上限为 0 即结束。 */
    void fill(int newMaxHp, int newMaxShield) {
        maxHp = Math.max(0, newMaxHp);
        maxShield = active() ? Math.max(0, newMaxShield) : 0;
        hp = maxHp;
        shield = maxShield;
        quietTicks = 0;
        sync();
    }

    /** Server only: takes {@code points} from the shield, then from the HP. / 仅服务端：先从护盾、再从血量中扣除 {@code points}。 */
    void take(int points) {
        int soaked = VitalityRules.soaked(shield, points);
        shield -= soaked;
        hp = Math.max(0, hp - (points - soaked));
        quietTicks = 0;
        sync();
    }

    /** Server only: writes the HP back after a kill that was taken back. / 仅服务端：击杀被取消后写回血量。 */
    void restoreHp(int value) {
        hp = Math.clamp(value, 1, maxHp);
        sync();
    }

    /** Server only, once a tick: the shield's recovery. / 仅服务端，每 tick 一次：护盾的恢复。 */
    void recoverShield() {
        quietTicks++;
        if (shield < maxShield && VitalityRules.recovers(quietTicks)) {
            shield = Math.min(maxShield, shield + VitalityRules.shieldStep(maxShield));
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
        return recipient == player || BodyHealthSpectators.receives(recipient);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(hp);
        buf.writeVarInt(maxHp);
        buf.writeVarInt(shield);
        buf.writeVarInt(maxShield);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        hp = buf.readVarInt();
        maxHp = buf.readVarInt();
        shield = buf.readVarInt();
        maxShield = buf.readVarInt();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Not saved; see the class note. / 不存盘；见类说明。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Not saved; see the class note. / 不存盘；见类说明。
    }
}
