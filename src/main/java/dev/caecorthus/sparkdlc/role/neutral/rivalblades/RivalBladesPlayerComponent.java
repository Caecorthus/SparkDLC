/*
 * Derived from StarRailExpress RivalBladesRoleData at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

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
 * Stable CCA contract {@code sparkdlc:rival_blades_player} (NEVER_COPY): one duellist's shields, clocks and combat state,
 * StarRailExpress's {@code RivalBladesRoleData}. Server-authoritative: only the server's duel and combat code writes it
 * (setters do not sync; call {@link #sync()} once after a batch); clients read it for the HUD and the poses and never
 * predict into it. The pair, phase and choice are not here but in {@link RivalDuelWorldComponent}.
 *
 * <p>Sync: the owner gets every field; every other tracking client gets only the bits it animates (combo step, last
 * swing, parry window, stagger, dodge i-frames, clash flag). Every {@code …Until} / {@code …At} / {@code last…Tick}
 * field is an absolute world tick ({@code world.getTime()}). It is round state: {@link RivalDuelService} resets it at
 * pairing, round start and round end and on Wathe's {@code ResetPlayer}, and it is never saved (an empty NBT).</p>
 *
 * 稳定 CCA 契约 {@code sparkdlc:rival_blades_player}（NEVER_COPY）：一名决斗者的护盾、计时与战斗状态，即 StarRailExpress 的
 * {@code RivalBladesRoleData}。服务端权威：只有服务端的决斗与战斗代码写入（设置方法不同步；一批修改后调用一次 {@link #sync()}）；
 * 客户端读取它来绘制 HUD 与姿态，从不预测写入。配对、阶段与选择不在这里，而在 {@link RivalDuelWorldComponent}。
 *
 * <p>同步：本人收到全部字段；其他追踪该玩家的客户端只收到需要播放动画的部分（连招段、上次挥刀、格挡窗口、僵直、闪避无敌、
 * 拼刀标记）。所有 {@code …Until} / {@code …At} / {@code last…Tick} 字段都是绝对世界刻（{@code world.getTime()}）。它是对局
 * 状态：{@link RivalDuelService} 在配对、开局、结束与 Wathe 的 {@code ResetPlayer} 时重置它，且从不保存（NBT 为空）。</p>
 */
public final class RivalBladesPlayerComponent implements AutoSyncedComponent {
    public static final ComponentKey<RivalBladesPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            RivalBladesRules.ROLE_ID.withSuffixedPath("_player"), RivalBladesPlayerComponent.class);

    private final PlayerEntity player;

    // Shields and clocks (owner only). / 护盾与计时（仅本人）。
    private int shields;
    private int tier;
    private int duelElapsedTicks;
    private int combatActiveTicks;
    private long lastCombatTick;
    private int outOfCombatTicks;
    private int itemGrantStage;
    private boolean slimeFirst;
    // Combat (public subset marked). / 战斗（标注的为公开部分）。
    private int comboStep;            // public / 公开
    private long comboResetAt;
    private long lastSwingTick;       // public / 公开
    private long parryUntil;          // public / 公开
    private long parryPerfectUntil;   // public / 公开
    private long parryCooldownUntil;
    private long staggerUntil;        // public / 公开
    private long dodgeIFramesUntil;   // public / 公开
    private long clashCooldownUntil;
    private boolean inClash;          // public / 公开
    // Skill ready ticks (owner only; the forced-cooldown stores and the skill HUD read them).
    // 技能就绪刻（仅本人；强制冷却存储与技能 HUD 读取它们）。
    private long dodgeReadyTick;
    private long heavyReadyTick;
    private long jiaoZhengReadyTick;

    public RivalBladesPlayerComponent(PlayerEntity player) {
        this.player = player;
    }

    // ---- Lifecycle (server) / 生命周期（服务端） ----

    /**
     * Server only: a fresh duel with {@code shields} and the rolled grenade order; every clock and combat bit zeroed.
     * Syncs. / 仅服务端：以 {@code shields} 与掷出的手雷顺序开始新决斗；所有计时与战斗状态归零。会同步。
     */
    public void startDuel(int shields, boolean slimeFirst) {
        clearFields();
        this.shields = Math.max(0, shields);
        this.slimeFirst = slimeFirst;
        sync();
    }

    /**
     * Server only: the duel is over for this player (it won): clocks, tier and combat bits cleared, shields kept.
     * Does not sync. / 仅服务端：该玩家的决斗已结束（胜出）：计时、阶位与战斗状态清空，护盾保留。不会同步。
     */
    public void clearCombat() {
        int keptShields = shields;
        boolean keptOrder = slimeFirst;
        clearFields();
        shields = keptShields;
        slimeFirst = keptOrder;
    }

    /** Server only: nothing at all (round edges, reset). Syncs a change. / 仅服务端：全部清空（回合两端、重置）。有变化时同步。 */
    public void clear() {
        if (isClear()) {
            return;
        }
        clearFields();
        sync();
    }

    private boolean isClear() {
        return shields == 0 && tier == 0 && duelElapsedTicks == 0 && combatActiveTicks == 0 && lastCombatTick == 0
                && outOfCombatTicks == 0 && itemGrantStage == 0 && !slimeFirst && comboStep == 0 && comboResetAt == 0
                && lastSwingTick == 0 && parryUntil == 0 && parryPerfectUntil == 0 && parryCooldownUntil == 0
                && staggerUntil == 0 && dodgeIFramesUntil == 0 && clashCooldownUntil == 0 && !inClash
                && dodgeReadyTick == 0 && heavyReadyTick == 0 && jiaoZhengReadyTick == 0;
    }

    private void clearFields() {
        shields = 0;
        tier = 0;
        duelElapsedTicks = 0;
        combatActiveTicks = 0;
        lastCombatTick = 0L;
        outOfCombatTicks = 0;
        itemGrantStage = 0;
        slimeFirst = false;
        comboStep = 0;
        comboResetAt = 0L;
        lastSwingTick = 0L;
        parryUntil = 0L;
        parryPerfectUntil = 0L;
        parryCooldownUntil = 0L;
        staggerUntil = 0L;
        dodgeIFramesUntil = 0L;
        clashCooldownUntil = 0L;
        inClash = false;
        dodgeReadyTick = 0L;
        heavyReadyTick = 0L;
        jiaoZhengReadyTick = 0L;
    }

    /** Server only: sends the component (owner: all; trackers: the public bits). / 仅服务端：发送组件。 */
    public void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    // ---- Derived reads at world time {@code now} / 在世界时间 now 的派生读取 ----

    public boolean parrying(long now) {
        return now <= parryUntil;
    }

    public boolean perfectParry(long now) {
        return now <= parryPerfectUntil;
    }

    public boolean staggered(long now) {
        return now < staggerUntil;
    }

    public boolean inDodgeIFrames(long now) {
        return now <= dodgeIFramesUntil;
    }

    public boolean clashReady(long now) {
        return now >= clashCooldownUntil;
    }

    /** Ticks until the dodge is ready (0 = ready). / 闪避就绪前的剩余刻数（0 = 就绪）。 */
    public int dodgeCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(dodgeReadyTick, now);
    }

    /** Ticks until the heavy strike is ready. / 破阵重击就绪前的剩余刻数。 */
    public int heavyCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(heavyReadyTick, now);
    }

    /** Ticks until 「角争」 is ready. / 「角争」就绪前的剩余刻数。 */
    public int jiaoZhengCooldownRemaining(long now) {
        return RoleSkillCooldownStore.remainingUntil(jiaoZhengReadyTick, now);
    }

    /**
     * Server only: a combat exchange between the pair happened now (a landed hit, a clash, damage either way): the
     * out-of-combat counter restarts. Does not sync. Call it for both duellists ({@code RivalDuelService.markCombat}).
     * 仅服务端：双方此刻发生了一次交锋（命中、拼刀、任一方向的伤害）：脱战计数重新开始。不会同步。两名决斗者都要调用
     * （{@code RivalDuelService.markCombat}）。
     */
    public void markCombat(long now) {
        lastCombatTick = now;
        outOfCombatTicks = 0;
    }

    /**
     * Whether the duellist is "in combat" for the tactical-item clock (spec §3.1): in a clash, or an exchange within
     * {@link RivalBladesRules#COMBAT_ENGAGE_WINDOW_TICKS}. / 战术道具计时意义上的“交战中”：正在拼刀，或在窗口内有过交锋。
     */
    public boolean inCombat(long now) {
        return inClash || lastCombatTick > 0L && now - lastCombatTick <= RivalBladesRules.COMBAT_ENGAGE_WINDOW_TICKS;
    }

    // ---- Accessors (setters never sync) / 访问方法（设置方法从不同步） ----

    public int shields() {
        return shields;
    }

    public void setShields(int shields) {
        this.shields = Math.max(0, shields);
    }

    public int tier() {
        return tier;
    }

    public void setTier(int tier) {
        this.tier = Math.clamp(tier, 0, RivalBladesRules.MAX_TIER);
    }

    public int duelElapsedTicks() {
        return duelElapsedTicks;
    }

    public void setDuelElapsedTicks(int ticks) {
        this.duelElapsedTicks = Math.max(0, ticks);
    }

    public int combatActiveTicks() {
        return combatActiveTicks;
    }

    public void setCombatActiveTicks(int ticks) {
        this.combatActiveTicks = Math.max(0, ticks);
    }

    public long lastCombatTick() {
        return lastCombatTick;
    }

    public void setLastCombatTick(long tick) {
        this.lastCombatTick = tick;
    }

    public int outOfCombatTicks() {
        return outOfCombatTicks;
    }

    public void setOutOfCombatTicks(int ticks) {
        this.outOfCombatTicks = Math.max(0, ticks);
    }

    public int itemGrantStage() {
        return itemGrantStage;
    }

    public void setItemGrantStage(int stage) {
        this.itemGrantStage = Math.max(0, stage);
    }

    /** True: the slime grenade comes first, the incendiary second (rolled once per duel). / 粘液弹在先（每场决斗掷一次）。 */
    public boolean slimeFirst() {
        return slimeFirst;
    }

    public void setSlimeFirst(boolean slimeFirst) {
        this.slimeFirst = slimeFirst;
    }

    public int comboStep() {
        return comboStep;
    }

    public void setComboStep(int step) {
        this.comboStep = Math.floorMod(step, RivalBladesRules.COMBO_STEPS);
    }

    public long comboResetAt() {
        return comboResetAt;
    }

    public void setComboResetAt(long tick) {
        this.comboResetAt = tick;
    }

    public long lastSwingTick() {
        return lastSwingTick;
    }

    public void setLastSwingTick(long tick) {
        this.lastSwingTick = tick;
    }

    public long parryUntil() {
        return parryUntil;
    }

    public void setParryUntil(long tick) {
        this.parryUntil = tick;
    }

    public long parryPerfectUntil() {
        return parryPerfectUntil;
    }

    public void setParryPerfectUntil(long tick) {
        this.parryPerfectUntil = tick;
    }

    public long parryCooldownUntil() {
        return parryCooldownUntil;
    }

    public void setParryCooldownUntil(long tick) {
        this.parryCooldownUntil = tick;
    }

    public long staggerUntil() {
        return staggerUntil;
    }

    public void setStaggerUntil(long tick) {
        this.staggerUntil = tick;
    }

    public long dodgeIFramesUntil() {
        return dodgeIFramesUntil;
    }

    public void setDodgeIFramesUntil(long tick) {
        this.dodgeIFramesUntil = tick;
    }

    public long clashCooldownUntil() {
        return clashCooldownUntil;
    }

    public void setClashCooldownUntil(long tick) {
        this.clashCooldownUntil = tick;
    }

    public boolean inClash() {
        return inClash;
    }

    public void setInClash(boolean inClash) {
        this.inClash = inClash;
    }

    public long dodgeReadyTick() {
        return dodgeReadyTick;
    }

    public void setDodgeReadyTick(long tick) {
        this.dodgeReadyTick = tick;
    }

    public long heavyReadyTick() {
        return heavyReadyTick;
    }

    public void setHeavyReadyTick(long tick) {
        this.heavyReadyTick = tick;
    }

    public long jiaoZhengReadyTick() {
        return jiaoZhengReadyTick;
    }

    public void setJiaoZhengReadyTick(long tick) {
        this.jiaoZhengReadyTick = tick;
    }

    // ---- Wire: full flag, public bits, then the owner-only rest / 线路：完整标记、公开部分、仅本人部分 ----

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        boolean full = recipient == player;
        buf.writeBoolean(full);
        buf.writeVarInt(comboStep);
        buf.writeVarLong(lastSwingTick);
        buf.writeVarLong(parryUntil);
        buf.writeVarLong(parryPerfectUntil);
        buf.writeVarLong(staggerUntil);
        buf.writeVarLong(dodgeIFramesUntil);
        buf.writeBoolean(inClash);
        if (!full) {
            return;
        }
        buf.writeVarInt(shields);
        buf.writeVarInt(tier);
        buf.writeVarInt(duelElapsedTicks);
        buf.writeVarInt(combatActiveTicks);
        buf.writeVarLong(lastCombatTick);
        buf.writeVarInt(outOfCombatTicks);
        buf.writeVarInt(itemGrantStage);
        buf.writeBoolean(slimeFirst);
        buf.writeVarLong(comboResetAt);
        buf.writeVarLong(parryCooldownUntil);
        buf.writeVarLong(clashCooldownUntil);
        buf.writeVarLong(dodgeReadyTick);
        buf.writeVarLong(heavyReadyTick);
        buf.writeVarLong(jiaoZhengReadyTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        boolean full = buf.readBoolean();
        comboStep = buf.readVarInt();
        lastSwingTick = buf.readVarLong();
        parryUntil = buf.readVarLong();
        parryPerfectUntil = buf.readVarLong();
        staggerUntil = buf.readVarLong();
        dodgeIFramesUntil = buf.readVarLong();
        inClash = buf.readBoolean();
        if (!full) {
            return;
        }
        shields = buf.readVarInt();
        tier = buf.readVarInt();
        duelElapsedTicks = buf.readVarInt();
        combatActiveTicks = buf.readVarInt();
        lastCombatTick = buf.readVarLong();
        outOfCombatTicks = buf.readVarInt();
        itemGrantStage = buf.readVarInt();
        slimeFirst = buf.readBoolean();
        comboResetAt = buf.readVarLong();
        parryCooldownUntil = buf.readVarLong();
        clashCooldownUntil = buf.readVarLong();
        dodgeReadyTick = buf.readVarLong();
        heavyReadyTick = buf.readVarLong();
        jiaoZhengReadyTick = buf.readVarLong();
    }

    /** Round state, never saved. / 对局状态，从不保存。 */
    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        clearFields();
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
