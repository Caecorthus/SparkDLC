package dev.caecorthus.sparkdlc.component;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaRules;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaService;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.ApprenticeAbilityRuntime;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.ApprenticeAbilityWindowRules;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.ApprenticeAbilityWindows;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigChaseMusic;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigChaseWindow;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodChaseRuntime;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintPlayerState;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaParryRuntime;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaParryWindow;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.MurderousWitchDeathRayService;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.DeathRayWindow;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchActiveSkillService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.CeremonialSwordState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * The single saved and synced player component. Roles own their windows; the skill slot, mana, deferred cooldown
 * and the order of ticks and reset effects are shared.
 * 统一的玩家存档与同步入口。各职业持有自己的窗口；技能槽、魔力、延后冷却以及每刻和重置的执行顺序由此处统一管理。
 */
public final class WitchPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<WitchPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("player"),
            WitchPlayerComponent.class
    );

    // Package-private only for component-local codec Modules that preserve sync and NBT schemas.
    // 仅供 component 包内 codec Module 使用，用来保持同步包和 NBT schema 的 Locality。
    final PlayerEntity player;
    @Nullable Identifier activeSkillId;
    @Nullable Identifier forcedSkillId;
    private long forcedSkillStamp;
    int cooldownTicks;
    boolean manaEnabled;
    int mana;
    int manaRegenerationTicks;
    int deferredCooldownTicks;

    final CeremonialSwordState sword = new CeremonialSwordState();
    final ApprenticeAbilityWindows apprentice = new ApprenticeAbilityWindows();
    final PigChaseWindow chase = new PigChaseWindow();
    final DeathRayWindow deathRay = new DeathRayWindow();
    private final SaintPlayerState saintState = new SaintPlayerState();
    final NinjaParryWindow parry = new NinjaParryWindow();

    public WitchPlayerComponent(PlayerEntity player) {
        this.player = player;
    }

    public @Nullable Identifier getActiveSkillId() {
        return activeSkillId;
    }

    public @Nullable Identifier getForcedSkillId() {
        return forcedSkillId;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public boolean hasManaSystem() {
        return manaEnabled;
    }

    public int getMana() {
        return mana;
    }

    public int incrementManaRegenerationTicks() {
        return ++manaRegenerationTicks;
    }

    public void resetManaRegenerationTicks() {
        manaRegenerationTicks = 0;
    }

    public int getCeremonialSwordTicks() {
        return sword.ticks();
    }

    public int getCeremonialSwordSlot() {
        return sword.slot();
    }

    public int getGrandWitchCeremonialSwordTasks() {
        return sword.tasks();
    }

    public boolean hasUnlockedGrandWitchCeremonialSword() {
        return sword.unlocked();
    }

    public int getMurderSenseTicks() {
        return apprentice.murderSenseTicks();
    }

    public int getClairvoyanceOthersTicks() {
        return apprentice.clairvoyanceOthersTicks();
    }

    public int getDeathRayTicks() {
        return deathRay.ticks();
    }

    public int getDeathRayCharges() {
        return deathRay.charges();
    }

    public SaintPlayerState getSaintState() {
        return saintState;
    }

    public boolean isNinjaParryActive() {
        return parry.active();
    }

    public int decrementDeathRayTicks() {
        return deathRay.decrementTicks();
    }

    public int decrementDeathRayCharges() {
        return deathRay.decrementCharges();
    }

    public int getActiveSkillWindowTicks() {
        int ticks = Math.max(sword.ticks(), apprentice.effectiveWindowTicks());
        ticks = Math.max(ticks, chase.effectiveWindowTicks());
        ticks = Math.max(ticks, deathRay.ticks());
        ticks = Math.max(ticks, parry.ticks());
        return Math.max(ticks, WitchSkillRegistry.activeWindowTicks(activeSkillId, player));
    }

    public boolean hasSkill() {
        return activeSkillId != null;
    }

    public boolean hasActiveMightyForce() {
        return apprentice.hasMightyForce();
    }

    public boolean hasDeferredCooldown() {
        return deferredCooldownTicks > 0;
    }

    public int getDeferredCooldownTicks() {
        return deferredCooldownTicks;
    }

    public boolean hasActivePigChaseState() {
        return chase.hasWindow();
    }

    public boolean isPigChaseFreezeActive() {
        return chase.isFreezing();
    }

    public boolean isPigChaseActive() {
        return chase.isChasing();
    }

    /** Server-only listeners, never saved or synced. / 仅服务端维护的听众，不保存也不同步。 */
    public PigChaseMusic pigChaseMusic() {
        return chase.music();
    }

    public boolean hasActiveDeathRay() {
        return deathRay.active();
    }

    /**
     * Exposes only the Apprentice window state needed by its owning runtime Module.
     * 只向预备魔女运行时 Module 暴露其窗口 tick 所需的状态快照。
     */
    public ApprenticeAbilityWindowRules.WindowState apprenticeWindowState() {
        return apprentice.snapshot(deferredCooldownTicks);
    }

    public void applyApprenticeWindowState(ApprenticeAbilityWindowRules.WindowState state) {
        apprentice.apply(state);
        deferredCooldownTicks = state.deferredCooldownTicks();
    }

    public void clearApprenticeWindowState() {
        apprentice.clear();
        clearDeferredCooldownState();
    }

    public boolean hasApprenticeWindowState() {
        return apprentice.hasWindow();
    }

    /** Live chase state for the role runtime; the snapshot below remains detached.
     * 追杀运行时使用的实时状态；下方的快照仍与运行态分离。 */
    public PigChaseWindow pigChase() {
        return chase;
    }

    /** Snapshot for callers that must restore a previous chase. / 供需要恢复原追杀状态的调用方留存。 */
    public PigChaseState pigChaseState() {
        return chase.snapshot();
    }

    public void applyPigChaseState(PigChaseState state) {
        chase.apply(state);
    }

    public record PigChaseState(
            int freezeTicks,
            int queuedTicks,
            int chaseTicks,
            double freezeX,
            double freezeY,
            double freezeZ,
            boolean ownsPsycho
    ) {
    }

    public void setActiveSkill(@Nullable Identifier activeSkillId) {
        if (this.activeSkillId == null ? activeSkillId == null : this.activeSkillId.equals(activeSkillId)) {
            return;
        }
        this.activeSkillId = activeSkillId;
        sync();
    }

    /**
     * Stores a next-round admin ability lock without exposing it in normal client sync.
     * 保存下一局管理员锁定的能力，不通过普通客户端同步包展示。
     */
    public boolean setForcedSkill(@Nullable Identifier forcedSkillId) {
        if (this.forcedSkillId == null ? forcedSkillId == null : this.forcedSkillId.equals(forcedSkillId)) {
            return false;
        }
        this.forcedSkillId = forcedSkillId;
        forcedSkillStamp++;
        return true;
    }

    /** A removed and reissued lock belongs to a later draw. / 撤销后重新锁定的技能留给之后的开局。 */
    public long forcedSkillStamp() {
        return forcedSkillStamp;
    }

    public boolean clearForcedSkill() {
        return setForcedSkill(null);
    }

    public void setCooldownTicks(int cooldownTicks) {
        int normalized = Math.max(0, cooldownTicks);
        if (this.cooldownTicks == normalized) {
            return;
        }
        this.cooldownTicks = normalized;
        sync();
    }

    public void initializeMana() {
        setMana(WitchManaRules.INITIAL_MANA);
    }

    public void clearMana() {
        if (!manaEnabled && mana == 0 && manaRegenerationTicks == 0) {
            return;
        }
        manaEnabled = false;
        mana = 0;
        manaRegenerationTicks = 0;
        sync();
    }

    public void addMana(int amount) {
        if (!manaEnabled || amount <= 0) {
            return;
        }
        int normalized = Math.max(0, mana + amount);
        if (mana == normalized) {
            return;
        }
        mana = normalized;
        sync();
    }

    /**
     * Sets mana directly for admin commands.
     * 供管理员命令直接设定魔力值，并重置自然回复计时。
     */
    public void setMana(int amount) {
        int normalized = Math.max(0, amount);
        boolean changed = !manaEnabled || mana != normalized || manaRegenerationTicks != 0;
        manaEnabled = true;
        mana = normalized;
        manaRegenerationTicks = 0;
        if (changed) {
            sync();
        }
    }

    public boolean spendMana(int amount) {
        if (!manaEnabled || amount <= 0 || mana < amount) {
            return false;
        }
        mana -= amount;
        sync();
        return true;
    }

    public void recordGrandWitchCeremonialSwordTask() {
        if (sword.recordTask()) {
            sync();
        }
    }

    public void clearCeremonialSwordWindow() {
        if (sword.clearWindow()) {
            sync();
        }
    }

    public void beginMightyForceWindow(int durationTicks) {
        if (apprentice.beginMightyForce(durationTicks)) {
            sync();
        }
    }

    public void clearMightyForceWindow() {
        if (apprentice.clearMightyForce()) {
            startDeferredCooldownNow();
            sync();
        }
    }

    public void cancelMightyForceWindow() {
        if (apprentice.hasMightyForce()) {
            apprentice.clearMightyForce();
            clearDeferredCooldownState();
            sync();
        }
    }

    public void beginSwiftStep(int durationTicks) {
        if (apprentice.beginSwiftStep(durationTicks)) {
            sync();
        }
    }

    public void beginMurderSense(int durationTicks) {
        if (apprentice.beginMurderSense(durationTicks)) {
            sync();
        }
    }

    public void beginHealingAura(int durationTicks) {
        if (apprentice.beginHealingAura(durationTicks)) {
            sync();
        }
    }

    public void beginClairvoyance(int selfTicks, int othersTicks) {
        if (apprentice.beginClairvoyance(selfTicks, othersTicks)) {
            sync();
        }
    }

    public void beginDeathRayWindow(int durationTicks, int charges) {
        deathRay.begin(durationTicks, charges);
        sync();
    }

    public void finishDeathRayWindowState(int cooldownTicks) {
        deathRay.clear();
        deferredCooldownTicks = Math.max(deferredCooldownTicks, Math.max(0, cooldownTicks));
        startDeferredCooldownNow();
    }

    public void resetDeathRayWindowState() {
        deathRay.clear();
    }

    public void clearDeferredCooldownState() {
        deferredCooldownTicks = 0;
    }

    public void beginNinjaParryWindow(int durationTicks) {
        if (parry.begin(durationTicks)) {
            sync();
        }
    }

    public int decrementNinjaParryTicks() {
        return parry.decrement();
    }

    /**
     * Consumes or expires the parry and starts its already-deferred shared cooldown.
     * 消耗或结束格挡窗口，并启动已延后的共享冷却。
     */
    public void finishNinjaParryWindow() {
        // The expiry tick has already decremented the timer to zero. / 到期这一刻计时已先减至零。
        if (parry.active() || hasDeferredCooldown()) {
            parry.clear();
            startDeferredCooldownNow();
            sync();
        }
    }

    public void clearNinjaParryWindow() {
        if (parry.active()) {
            parry.clear();
            clearDeferredCooldownState();
            sync();
        }
    }

    /**
     * Arms cooldown for effects whose visible window must finish before cooldown begins.
     * 为“技能结束后才冷却”的效果保存待启动冷却，等有效窗口归零后再正式计时。
     */
    public void deferCooldownUntilActiveWindowEnds(int cooldownTicks) {
        int normalized = Math.max(0, cooldownTicks);
        if (normalized == 0) {
            deferredCooldownTicks = 0;
            return;
        }
        deferredCooldownTicks = normalized;
        if (getActiveSkillWindowTicks() <= 0) {
            startDeferredCooldownNow();
        }
        sync();
    }

    /**
     * Forced-cooldown write used only by the forced-cooldown store {@code sparkdlc:witch_skill}
     * ({@code cooldown/provider}). Floors the shared cooldown and, only while a deferred cooldown is already pending,
     * the deferred cooldown to the given floor. A raise passes the current deferred value (only the shared cooldown,
     * which keeps counting through an active window, is floored); an extension also lifts the deferred cooldown so the
     * added time survives the window end ({@link #startDeferredCooldownNow} keeps the max). Never shortens, never
     * creates a deferred cooldown (no window would start it), and syncs once on change.
     * 仅供 sparkdlc:witch_skill 强制冷却存储使用的强制冷却写入：抬高共享冷却；仅当已有待启动的延后冷却时，
     * 才把它抬到给定下限。抬高时传入当前延后值（只抬高在主动窗口期间仍在倒数的共享冷却）；延长时一并抬高延后冷却，
     * 使增加的时间在窗口结束后仍然生效。绝不缩短、绝不新建延后冷却，变更时同步一次。
     */
    public boolean raiseForcedCooldownFloors(int cooldownFloorTicks, int deferredFloorTicks) {
        int cooldown = Math.max(cooldownTicks, cooldownFloorTicks);
        int deferred = deferredCooldownTicks > 0
                ? Math.max(deferredCooldownTicks, deferredFloorTicks)
                : deferredCooldownTicks;
        if (cooldown == cooldownTicks && deferred == deferredCooldownTicks) {
            return false;
        }
        cooldownTicks = cooldown;
        deferredCooldownTicks = deferred;
        sync();
        return true;
    }

    private boolean roundStateEmpty() {
        return activeSkillId == null && cooldownTicks <= 0 && deferredCooldownTicks == 0
                && !manaEnabled && mana == 0 && manaRegenerationTicks == 0
                && sword.isEmpty() && apprentice.isEmpty() && chase.isEmpty()
                && deathRay.isEmpty() && saintState.isEmpty() && !parry.active();
    }

    /** The next-round admin lock and its stamp survive a round reset. / 下一局的管理员锁定及其版本不随本局重置。 */
    public void clear() {
        if (roundStateEmpty()) {
            return;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            // Preserve reset ordering: Pig sound, Grand Witch BGM/world sync, then owned psycho state.
            // 保持重置顺序：先停皮革噶声音，再停大魔女 BGM/世界同步，最后清理自有疯魔状态。
            PigGodChaseRuntime.stopSoundBeforeComponentReset(serverPlayer, this);
            GrandWitchActiveSkillService.stopCeremonialSwordBgm(serverPlayer);
            PigGodChaseRuntime.clearPsychoBeforeComponentReset(serverPlayer, this);
        }
        activeSkillId = null;
        cooldownTicks = 0;
        manaEnabled = false;
        mana = 0;
        manaRegenerationTicks = 0;
        sword.clear();
        apprentice.clear();
        chase.clear();
        deathRay.clear();
        clearDeferredCooldownState();
        saintState.clear();
        parry.clear();
        sync();
    }

    public void sync() {
        if (player != null) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return WitchPlayerSyncCodec.seesPrivateState(player, recipient);
    }

    @Override
    public void serverTick() {
        ServerPlayerEntity serverPlayer = player instanceof ServerPlayerEntity current ? current : null;
        if (serverPlayer != null) {
            GrandWitchActiveSkillService.tickCeremonialSwordWindow(serverPlayer, this);
            ApprenticeAbilityRuntime.tick(serverPlayer, this);
            PigGodChaseRuntime.tick(serverPlayer, this);
            MurderousWitchDeathRayService.tickWindow(serverPlayer, this);
            NinjaParryRuntime.tick(serverPlayer, this);
        }
        tickCooldown();
        if (serverPlayer != null) {
            WitchManaService.tickRegeneration(serverPlayer, this);
        }
    }

    private void tickCooldown() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
            if (cooldownTicks == 0 || cooldownTicks % 20 == 0) {
                sync();
            }
        }
    }

    public void startDeferredCooldownNow() {
        if (deferredCooldownTicks <= 0) {
            return;
        }
        cooldownTicks = Math.max(cooldownTicks, deferredCooldownTicks);
        deferredCooldownTicks = 0;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        WitchPlayerSyncCodec.write(this, buf, recipient);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        WitchPlayerSyncCodec.read(this, buf);
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        WitchPlayerNbtCodec.write(this, tag);
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        WitchPlayerNbtCodec.read(this, tag);
    }
}
