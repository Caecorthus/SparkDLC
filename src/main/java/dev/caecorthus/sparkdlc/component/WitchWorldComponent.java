package dev.caecorthus.sparkdlc.component;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintKarmaRuntime;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintKarmaState;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettings;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettingsNbtCodec;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchCeremonialSwordBgmSources;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchWorldRuntime;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Stores world-level skill toggles and round-scoped shared runtime state.
 * 保存世界级技能配置和本局共享运行态，例如禁用列表与圣徒业障。
 */
public final class WitchWorldComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<WitchWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("witch_world"),
            WitchWorldComponent.class
    );

    private final World world;
    private final LinkedHashSet<Identifier> disabledSkills = new LinkedHashSet<>();
    private final ForcedWraithPromotionLocks forcedWraithPromotions = new ForcedWraithPromotionLocks();
    private final ForcedAccompliceRoleLocks forcedAccompliceRoles = new ForcedAccompliceRoleLocks();
    private final ForcedAccompliceRoleLocks pendingForcedAccompliceRoles = new ForcedAccompliceRoleLocks();
    private final GrandWitchCeremonialSwordBgmSources grandWitchCeremonialSwordBgmSources =
            new GrandWitchCeremonialSwordBgmSources();
    private final SaintKarmaState saintKarmaState = new SaintKarmaState();
    private WraithSettings wraithSettings = WraithSettings.DEFAULT;
    private int instinctObscureTicks;
    private int obscureActionbarTicks;
    private int fearTicks;
    private int syncedGrandWitchCeremonialSwordBgmSources;

    public WitchWorldComponent(World world) {
        this.world = world;
    }

    public boolean isSkillEnabled(Identifier skillId) {
        return !disabledSkills.contains(skillId);
    }

    public boolean setForcedWraithPromotion(UUID playerUuid, Identifier roleId) {
        return forcedWraithPromotions.set(playerUuid, roleId);
    }

    public Identifier getForcedWraithPromotion(UUID playerUuid) {
        return forcedWraithPromotions.get(playerUuid);
    }

    public boolean clearForcedWraithPromotion(UUID playerUuid) {
        return forcedWraithPromotions.clear(playerUuid);
    }

    /**
     * Locks the role this player's Bewitched promotion yields in the current round (D4); the command calls it only for
     * a living Bewitched of an ACTIVE round. A player holds one lock at a time, so any next-round lock is dropped.
     * Server-only state, never synced. Returns whether the lock changed.
     * 锁定该玩家本局魔化使晋升后的身份（D4）；命令只对 ACTIVE 对局中存活的魔化使调用。每名玩家同一时间只持有一个锁定，
     * 因此会移除其下一局锁定。仅服务端状态、从不同步。返回锁定是否变化。
     */
    public boolean setForcedAccompliceRole(UUID playerUuid, Identifier roleId) {
        boolean dropped = pendingForcedAccompliceRoles.clear(playerUuid);
        return forcedAccompliceRoles.set(playerUuid, roleId) || dropped;
    }

    /**
     * Queues a lock for the next round (owner, 2026-10-10): the lobby, the start/end fades, or a target who is not a
     * living Bewitched now. Like Wathe's forced roles it outlives round end (and, unlike them, a restart); the next
     * round start keeps it only for a Bewitched ({@link #armPendingForcedAccompliceRoles}). Drops any current-round
     * lock of the player.
     * 为下一局排队锁定（所有者 2026-10-10）：大厅、开局/结束渐变期间，或目标此刻不是存活魔化使。与 Wathe 的强制身份一样，
     * 它跨越局末保留（且与其不同，也跨越重启）；下一局开局时只对魔化使生效（{@link #armPendingForcedAccompliceRoles}）。
     * 会移除该玩家的本局锁定。
     */
    public boolean setPendingForcedAccompliceRole(UUID playerUuid, Identifier roleId) {
        boolean dropped = forcedAccompliceRoles.clear(playerUuid);
        return pendingForcedAccompliceRoles.set(playerUuid, roleId) || dropped;
    }

    /**
     * Drops every next-round lock. A self-select round calls it when its roles are dealt: there the players' own picks
     * decide the Bewitched promotions, and an admin lock set before the round does nothing.
     * 清除所有下一局锁定。自选局在发放身份时调用：那里由玩家自己的选择决定魔化使的晋升，开局前设置的管理员锁定不起作用。
     */
    public void clearPendingForcedAccompliceRoles() {
        pendingForcedAccompliceRoles.clearAll();
    }

    public boolean clearForcedAccompliceRole(UUID playerUuid) {
        return forcedAccompliceRoles.clear(playerUuid);
    }

    /** Current-round locks, the only ones a promotion reads. / 本局锁定，晋升只读取这些。 */
    public Map<UUID, Identifier> getForcedAccompliceRoles() {
        return forcedAccompliceRoles.snapshot();
    }

    /** Next-round locks. / 下一局锁定。 */
    public Map<UUID, Identifier> getPendingForcedAccompliceRoles() {
        return pendingForcedAccompliceRoles.snapshot();
    }

    /**
     * Round start, after dealing: each next-round lock whose holder {@code bewitchedThisRound} becomes a current-round
     * lock; the others lapse, and no next-round lock remains.
     * 开局发放身份之后：持有者满足 {@code bewitchedThisRound} 的下一局锁定转为本局锁定；其余作废，不再保留任何下一局锁定。
     */
    public void armPendingForcedAccompliceRoles(Predicate<UUID> bewitchedThisRound) {
        forcedAccompliceRoles.clearAll();
        for (Map.Entry<UUID, Identifier> lock : pendingForcedAccompliceRoles.snapshot().entrySet()) {
            if (bewitchedThisRound.test(lock.getKey())) {
                forcedAccompliceRoles.set(lock.getKey(), lock.getValue());
            }
        }
        pendingForcedAccompliceRoles.clearAll();
    }

    /**
     * Drops every current-round lock; next-round locks are kept. Round end calls it on the overworld store even when
     * the round ran elsewhere.
     * 清除所有本局锁定，保留下一局锁定。局末即使对局在其他维度进行，也会对主世界存储调用。
     */
    public void clearForcedAccompliceRoles() {
        forcedAccompliceRoles.clearAll();
    }

    /**
     * The overworld keeps the server's Wraith settings across disposable match worlds.
     * 冤魂配置保存在主世界，比赛副本只在开局时读取本局快照。
     */
    public static WitchWorldComponent wraithSettingsStore(MinecraftServer server) {
        return KEY.get(server.getOverworld());
    }

    public WraithSettings getWraithSettings() {
        return wraithSettings;
    }

    public void setWraithChance(int chance) {
        wraithSettings = new WraithSettings(chance, wraithSettings.minimum(), wraithSettings.dividend());
    }

    public void setWraithMinimum(int minimum) {
        wraithSettings = new WraithSettings(wraithSettings.chance(), minimum, wraithSettings.dividend());
    }

    public void setWraithDividend(int dividend) {
        wraithSettings = new WraithSettings(wraithSettings.chance(), wraithSettings.minimum(), dividend);
    }

    public boolean isInstinctObscured() {
        return instinctObscureTicks > 0;
    }

    public int getFearTicks() {
        return fearTicks;
    }

    /**
     * Exposes only the Grand Witch countdown state needed by its owning runtime Module.
     * 只向大魔女运行时 Module 暴露其倒计时所需的状态快照。
     */
    public GrandWitchRuntimeState grandWitchRuntimeState() {
        return new GrandWitchRuntimeState(instinctObscureTicks, obscureActionbarTicks, fearTicks);
    }

    public void applyGrandWitchRuntimeState(GrandWitchRuntimeState state) {
        instinctObscureTicks = state.instinctObscureTicks();
        obscureActionbarTicks = state.obscureActionbarTicks();
        fearTicks = state.fearTicks();
    }

    public record GrandWitchRuntimeState(
            int instinctObscureTicks,
            int obscureActionbarTicks,
            int fearTicks
    ) {
    }

    public boolean hasGrandWitchCeremonialSwordBgm() {
        return grandWitchCeremonialSwordBgmSourceCount() > 0;
    }

    public int grandWitchCeremonialSwordBgmSourceCount() {
        return usesLocalGrandWitchCeremonialSwordBgmSources()
                ? grandWitchCeremonialSwordBgmSources.size()
                : syncedGrandWitchCeremonialSwordBgmSources;
    }

    public void startInstinctObscure(int durationTicks) {
        instinctObscureTicks = Math.max(0, durationTicks);
        obscureActionbarTicks = 0;
        sync();
    }

    public void startFear(int durationTicks) {
        fearTicks = Math.max(0, durationTicks);
        sync();
    }

    public void stopGrandWitchCeremonialSwordBgm(UUID playerUuid) {
        if (!grandWitchCeremonialSwordBgmSources.stop(playerUuid)) {
            return;
        }
        syncedGrandWitchCeremonialSwordBgmSources = grandWitchCeremonialSwordBgmSources.size();
        sync();
    }

    public boolean hasSaintKarma(UUID playerUuid) {
        return saintKarmaState.isMarked(playerUuid);
    }

    public int getSaintKarmaTicks(UUID playerUuid) {
        return saintKarmaState.remainingTicks(playerUuid);
    }

    /**
     * The Hellfire a killer of the Saint receives (Karma in code): locks for {@code durationTicks}, a longer running
     * lock is kept; returns the ticks now left.
     * 击杀圣徒者承受的业火（代码中称为业障）：锁定 {@code durationTicks} 刻，已有更长的锁时保留更长的；返回此刻的剩余刻数。
     */
    public int inflictSaintKarma(UUID playerUuid, int durationTicks) {
        return saintKarmaState.inflict(playerUuid, durationTicks);
    }

    public boolean clearSaintKarma(UUID playerUuid) {
        return saintKarmaState.unmark(playerUuid);
    }

    public boolean exemptSaintKarmaAdminCleared(UUID playerUuid, Identifier itemId) {
        return saintKarmaState.exemptAdminCleared(playerUuid, itemId);
    }

    public boolean isSaintKarmaAdminCleared(UUID playerUuid, Identifier itemId) {
        return saintKarmaState.isAdminCleared(playerUuid, itemId);
    }

    public void tickSaintKarmaState() {
        saintKarmaState.tick();
    }

    public void clearRoundState() {
        instinctObscureTicks = 0;
        obscureActionbarTicks = 0;
        fearTicks = 0;
        grandWitchCeremonialSwordBgmSources.clear();
        syncedGrandWitchCeremonialSwordBgmSources = 0;
        saintKarmaState.clear();
        forcedWraithPromotions.clearAll();
        // Next-round accomplice-role locks outlive the round, like Wathe's forced roles.
        // 下一局共犯身份锁定跨局保留，与 Wathe 强制身份相同。
        forcedAccompliceRoles.clearAll();
        sync();
    }

    public void sync() {
        if (world != null) {
            KEY.sync(world);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity player) {
        return true;
    }

    @Override
    public void serverTick() {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }

        GrandWitchWorldRuntime.tick(serverWorld, this);
        SaintKarmaRuntime.tick(serverWorld, this);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        writeIdentifierSet(buf, disabledSkills);
        buf.writeVarInt(instinctObscureTicks);
        buf.writeVarInt(fearTicks);
        buf.writeVarInt(grandWitchCeremonialSwordBgmSources.size());
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        readIdentifierSet(buf, disabledSkills);
        instinctObscureTicks = Math.max(0, buf.readVarInt());
        fearTicks = Math.max(0, buf.readVarInt());
        syncedGrandWitchCeremonialSwordBgmSources = Math.max(0, buf.readVarInt());
        obscureActionbarTicks = 0;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.put("DisabledSkills", toNbt(disabledSkills));
        tag.put("ForcedWraithPromotions", forcedWraithPromotions.toNbt());
        tag.put(ForcedAccompliceRoleLocks.NBT_KEY, forcedAccompliceRoles.toNbt());
        tag.put(ForcedAccompliceRoleLocks.PENDING_NBT_KEY, pendingForcedAccompliceRoles.toNbt());
        WraithSettingsNbtCodec.writeWorld(tag, wraithSettings);
        if (instinctObscureTicks > 0) {
            tag.putInt("InstinctObscureTicks", instinctObscureTicks);
        }
        if (fearTicks > 0) {
            tag.putInt("FearTicks", fearTicks);
        }
        NbtList saintKarma = new NbtList();
        for (SaintKarmaState.Entry state : saintKarmaState.entries()) {
            NbtCompound entry = new NbtCompound();
            entry.putString("Player", state.playerUuid().toString());
            if (state.remainingTicks() > 0) {
                entry.putInt("RemainingTicks", state.remainingTicks());
            }
            saintKarma.add(entry);
        }
        tag.put("SaintKarma", saintKarma);
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        disabledSkills.clear();
        forcedWraithPromotions.clearAll();
        grandWitchCeremonialSwordBgmSources.clear();
        syncedGrandWitchCeremonialSwordBgmSources = 0;
        saintKarmaState.clear();
        fromNbt(tag.getList("DisabledSkills", NbtElement.STRING_TYPE), disabledSkills);
        forcedWraithPromotions.readFromNbt(tag, "ForcedWraithPromotions");
        forcedAccompliceRoles.readFromNbt(tag);
        pendingForcedAccompliceRoles.readFromNbt(tag, ForcedAccompliceRoleLocks.PENDING_NBT_KEY);
        wraithSettings = WraithSettingsNbtCodec.readWorld(tag);
        instinctObscureTicks = tag.contains("InstinctObscureTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("InstinctObscureTicks"))
                : 0;
        fearTicks = tag.contains("FearTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("FearTicks"))
                : 0;
        NbtList saintKarma = tag.getList("SaintKarma", NbtElement.COMPOUND_TYPE);
        for (int index = 0; index < saintKarma.size(); index++) {
            NbtCompound entry = saintKarma.getCompound(index);
            try {
                UUID playerUuid = UUID.fromString(entry.getString("Player"));
                saintKarmaState.restore(playerUuid, entry.getInt("RemainingTicks"));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed legacy/manual data while preserving all valid round entries.
                // 忽略损坏的旧版或手工数据，同时保留本局其他有效业障条目。
            }
        }
        obscureActionbarTicks = 0;
    }

    private static NbtList toNbt(Collection<Identifier> ids) {
        NbtList list = new NbtList();
        for (Identifier id : ids) {
            list.add(NbtString.of(id.toString()));
        }
        return list;
    }

    private static void fromNbt(NbtList list, Set<Identifier> ids) {
        for (int i = 0; i < list.size(); i++) {
            Identifier id = Identifier.tryParse(list.getString(i));
            if (id != null) {
                ids.add(id);
            }
        }
    }

    private static void writeIdentifierSet(RegistryByteBuf buf, Collection<Identifier> ids) {
        buf.writeVarInt(ids.size());
        for (Identifier id : ids) {
            buf.writeString(id.toString());
        }
    }

    private static void readIdentifierSet(RegistryByteBuf buf, Set<Identifier> ids) {
        ids.clear();
        int size = buf.readVarInt();
        for (int i = 0; i < size; i++) {
            Identifier id = Identifier.tryParse(buf.readString());
            if (id != null) {
                ids.add(id);
            }
        }
    }

    private boolean usesLocalGrandWitchCeremonialSwordBgmSources() {
        return world == null || world instanceof ServerWorld;
    }
}
