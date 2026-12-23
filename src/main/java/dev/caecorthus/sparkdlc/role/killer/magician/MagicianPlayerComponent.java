package dev.caecorthus.sparkdlc.role.killer.magician;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import dev.doctor4t.wathe.record.GameRecordManager;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 魔术师本局运行态；只同步 HUD 所需的小字段，轨迹保留在服务端内存。
 * Synced to the owner only (stage, cooldown, chosen disguise and the round roster); everyone else would otherwise spot
 * the Magician by its running cooldown. The roster (owner decision 2026-10-07 D7) is every round participant captured
 * at round start; any roster member may be picked, alive or dead, so a pick never reveals a death.
 * 只同步给本人（阶段、冷却、所选伪装与本局名单）；否则其他人可凭进行中的冷却认出魔术师。名单（所有者 2026-10-07 决定 D7）
 * 是回合开始时记录的全部参与者；名单内任何人都可选，无论生死，因此选择永远不会暴露死亡。
 * The running cooldown and stage timers sync only when the HUD's shown second changes (their 20-tick boundaries, which
 * the old 5-tick cadence also hit); the client counts down in between without crossing the shown second, so every HUD
 * line, READY included, changes exactly when the server's sync lands.
 * 进行中的冷却与阶段计时只在 HUD 显示的秒数变化时同步（即 20 刻边界，旧的 5 刻节奏同样会命中）；客户端在两次同步之间自行倒数，
 * 但不会越过当前显示的秒数，因此每行 HUD（包括 READY）都恰在服务端同步到达时变化。
 */
public final class MagicianPlayerComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<MagicianPlayerComponent> KEY = ComponentRegistry.getOrCreate(SparkDLC.id("magician"), MagicianPlayerComponent.class);
    final PlayerEntity player;
    private UUID selectedTarget;
    private String selectedName = "";
    private MagicianStage stage = MagicianStage.IDLE;
    private int stageTicks;
    private int recordedTicks;
    private int cooldownTicks;
    private final List<MagicianReplayFrame> frames = new ArrayList<>();
    private final List<MagicianRecordedAction> actions = new ArrayList<>();
    private final List<RosterEntry> roster = new ArrayList<>();
    /** Server: nesting depth of {@link #syncOnceAfter}. Client: local countdown floors. / 服务端：合并同步深度；客户端：本地倒数下限。 */
    private int syncHold;
    /** Server: a changed disguise pick waits for the next tick's sync. / 服务端：变化后的伪装选择等待下一刻同步。 */
    private boolean selectionDirty;
    private int clientCooldownFloor;
    private int clientStageFloor;
    /** One round participant the Magician may copy. / 魔术师可复制的一名本局参与者。 */
    public record RosterEntry(UUID uuid, String name) {}
    public MagicianPlayerComponent(PlayerEntity player) { this.player = player; this.selectedTarget = safeOwnUuid(); this.selectedName = safeOwnName(); }
    public UUID selectedTarget() { return selectedTarget == null ? safeOwnUuid() : selectedTarget; }
    PlayerEntity player() { return player; }
    public String selectedName() { return selectedName == null || selectedName.isBlank() ? safeOwnName() : selectedName; }
    public MagicianStage stage() { return stage; }
    public int stageTicks() { return stageTicks; }
    public int cooldownTicks() { return cooldownTicks; }
    public void setCooldownTicks(int ticks) { cooldownTicks = Math.max(0, ticks); sync(); }
    public List<MagicianReplayFrame> frames() { return List.copyOf(frames); }
    public List<MagicianRecordedAction> actions() { return List.copyOf(actions); }
    /**
     * Stores the disguise pick; an unchanged pick does nothing, and a changed one is sent by the next
     * {@link #serverTick} (at most one sync per tick). The {@code magician_target} packet is on no deny-list and has no
     * rate gate, and every sync carries the whole round roster, so syncing inside the write let a client that resent
     * its pick turn each packet into a full roster serialization.
     * 保存伪装选择；选择未变化时不做任何事，发生变化则由下一次 {@link #serverTick} 发送（每刻至多同步一次）。
     * {@code magician_target} 数据包不在任何拒绝列表中，也没有限速，而每次同步都携带整份本局名单，在写入时立即同步会让反复
     * 重发选择的客户端把每个数据包都变成一次完整的名单序列化。
     */
    public void setSelectedTarget(UUID uuid, String name) { if (java.util.Objects.equals(uuid, selectedTarget) && java.util.Objects.equals(name, selectedName)) return; selectedTarget=uuid; selectedName=name; selectionDirty=true; }
    public List<RosterEntry> roster() { return List.copyOf(roster); }
    public void setRoster(List<RosterEntry> entries) { roster.clear(); roster.addAll(entries); sync(); }
    /** The roster entry for {@code uuid}, or null when that player was not in this round. / 名单中的条目；不在本局时为 null。 */
    public @Nullable RosterEntry rosterEntry(UUID uuid) { for (RosterEntry entry : roster) if (entry.uuid().equals(uuid)) return entry; return null; }
    /** Forced-cooldown write: only ever lengthens. / 强制冷却写入：只会延长。 */
    public void raiseCooldownTicks(int ticks) { if (ticks > cooldownTicks) { cooldownTicks = ticks; sync(); } }

    /** Wathe fires this for every assignment, including a conversion after death. / Wathe 每次分配职业都会触发，包括死后转职。 */
    public static void assignForRole(ServerPlayerEntity player, @Nullable Role role) {
        MagicianPlayerComponent magician = KEY.get(player);
        if (role != null && SparkDlcRoles.MAGICIAN_ID.equals(role.identifier())) {
            // One sync with the final state instead of one per write. / 只用最终状态同步一次，而不是每次写入各同步一次。
            magician.syncOnceAfter(() -> {
                magician.reset();
                magician.assignInitialCooldown();
                // Mid-round assignments get the roster now; round start re-captures it once every role is dealt.
                // 回合中途分配时立即记录名单；回合开始时会在全部身份发放后重新记录。
                MagicianRoster.capture(player);
            });
        } else if (magician.holdsMagicianState()) {
            // A Magician who is re-roled mid-round (admin force-role, a death that converts into a Wraith,
            // any other conversion) must not keep a live puppet replaying shots in their name, nor a running
            // recording, cooldown or roster: the playback tick only watches the owner's life, never the role.
            // Everyone who holds no Magician state is skipped, so other roles see no reset and no packet.
            // 回合中途被更换职业的魔术师（管理员强制指定、死亡后转化为冤魂或其他转化）不得保留仍以其名义重放开枪的
            // 活皮套，也不得保留进行中的录制、冷却或名单：播放刻只检查主人是否存活，从不检查职业。不持有任何魔术师
            // 状态的玩家会被跳过，因此其他职业既不会被重置也不会收到数据包。
            // A dead owner's live puppet is first ended like the playback tick ends it (replay line
            // included); the reset then clears the rest, and both go out as one sync.
            // 已死亡主人的活皮套先按播放刻的方式结束（包含回放记录）；随后的重置清空其余状态，两者合并为一次同步。
            magician.syncOnceAfter(() -> {
                MagicianPlaybackManager.finishPlaybackOfDeadOwner(player);
                magician.reset();
            });
        }
    }

    /**
     * Whether anything a Magician owns is still held here: a running stage, a cooldown, recorded or cached frames, the
     * roster or a disguise pick. False for a player who never was the Magician this round, so the role-change cleanup
     * in {@link #assignForRole} costs such players nothing (no reset, no sync packet).
     * 此处是否仍持有魔术师的任何状态：进行中的阶段、冷却、已录制或已缓存的帧、名单或伪装选择。本局从未当过魔术师的玩家为
     * false，因此 {@link #assignForRole} 中的职业变更清理对这些玩家没有任何开销（不重置、不发同步包）。
     */
    public boolean holdsMagicianState() {
        return stage != MagicianStage.IDLE || cooldownTicks > 0 || !frames.isEmpty() || !actions.isEmpty()
                || !roster.isEmpty() || !safeOwnUuid().equals(selectedTarget())
                || MagicianPlaybackManager.hasCachedRecording(player);
    }

    public void reset() {
        MagicianPlaybackManager.stopPlaybackSilently(player);
        MagicianPlaybackManager.clearCachedRecording(player);
        MagicianAbility.forget(safeOwnUuid());
        clearTimeline();
        cooldownTicks = 0;
        roster.clear();
        selectedTarget = safeOwnUuid();
        selectedName = safeOwnName();
        sync();
    }

    private void clearTimeline() {
        stage = MagicianStage.IDLE;
        stageTicks = 0;
        recordedTicks = 0;
        frames.clear();
        actions.clear();
    }

    public void assignInitialCooldown() {
        setCooldownTicks(MagicianConstants.INITIAL_COOLDOWN_TICKS);
    }

    public void startRecording() {
        if (cooldownTicks > 0) {
            return;
        }
        MagicianPlaybackManager.clearCachedRecording(player);
        clearTimeline();
        stage = MagicianStage.RECORDING;
        stageTicks = MagicianConstants.RECORD_DURATION_TICKS;
        frames.add(MagicianReplayFrame.capture(player));
        if (player instanceof ServerPlayerEntity owner) {
            GameRecordManager.recordGlobalEvent(owner.getServerWorld(), MagicianReplayEvents.RECORDING_STARTED, owner, null);
        }
        sync();
    }

    public void finishRecording() {
        finishRecording(false);
    }

    public void stopRecordingEarly() {
        finishRecording(true);
    }

    private void finishRecording(boolean early) {
        if (stage != MagicianStage.RECORDING) {
            return;
        }
        stage = MagicianStage.READY_PLAYBACK;
        stageTicks = 0;
        MagicianPlaybackManager.cache(this);
        if (player instanceof ServerPlayerEntity owner) {
            GameRecordManager.recordGlobalEvent(owner.getServerWorld(),
                    early ? MagicianReplayEvents.RECORDING_STOPPED_EARLY : MagicianReplayEvents.RECORDING_FINISHED,
                    owner, null);
        }
        sync();
    }

    public void startPlayback() {
        if (player instanceof ServerPlayerEntity owner) {
            MagicianPlaybackManager.startPlayback(owner);
        }
    }

    /**
     * Recording stops accepting actions at {@link MagicianConstants#MAX_RECORDED_ACTIONS}.
     * Frames are bounded by the recording's duration; actions are driven by client packets (swings, slot changes) that
     * vanilla does not rate-limit, so without a bound a flooding client grows this list, the cached copy and the
     * playback work without limit. The bound is far above anything an unmodified client produces in one recording.
     * 本次录制达到 {@link MagicianConstants#MAX_RECORDED_ACTIONS} 后不再接收动作。帧数受录制时长限制；动作则由原版
     * 不限速的客户端数据包（挥手、切换槽位）驱动，若无上限，刷包的客户端会让该列表、其缓存副本以及播放开销无限增长。该上限
     * 远高于未修改的客户端在一次录制中能产生的数量。
     */
    private boolean canRecordAction() {
        return stage == MagicianStage.RECORDING && MagicianConstants.acceptsRecordedAction(actions.size());
    }

    public void record(MagicianRecordedAction.Type type) {
        if (canRecordAction()) {
            actions.add(MagicianRecordedAction.simple(recordedTicks, type));
        }
    }

    public void recordUse(Hand hand) {
        if (canRecordAction()) {
            actions.add(MagicianRecordedAction.use(recordedTicks, hand));
        }
    }

    public void recordBlockUse(Hand hand, BlockHitResult hit) {
        if (canRecordAction()) {
            actions.add(MagicianRecordedAction.useBlock(recordedTicks, hand, hit));
        }
    }

    public void recordSwing(Hand hand) {
        if (canRecordAction()) {
            actions.add(MagicianRecordedAction.swing(recordedTicks, hand));
        }
    }

    public void recordSlot(int slot) {
        if (canRecordAction()) {
            actions.add(MagicianRecordedAction.slot(recordedTicks, slot));
        }
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayerEntity)) {
            return;
        }
        // One sync per tick at most, and only when a shown second changed (finishRecording syncs everything itself).
        // 每刻至多同步一次，且只在显示的秒数变化时同步（finishRecording 自身会同步全部状态）。
        boolean resync = selectionDirty;
        selectionDirty = false;
        if (cooldownTicks > 0) {
            cooldownTicks--;
            resync = Cadence.shownSecondChanged(cooldownTicks + 1, cooldownTicks);
        }
        int before = stageTicks;
        if (stage == MagicianStage.RECORDING) {
            recordedTicks++;
            frames.add(MagicianReplayFrame.capture(player));
            if (--stageTicks <= 0) {
                finishRecording();
                return;
            }
        } else if (stage == MagicianStage.PLAYING) {
            stageTicks = MagicianPlaybackManager.remaining(player);
        }
        if (resync || (before != stageTicks && Cadence.shownSecondChanged(before, stageTicks))) {
            sync();
        }
    }

    @Override
    public void clientTick() {
        if (cooldownTicks > clientCooldownFloor) {
            cooldownTicks--;
        }
        if ((stage == MagicianStage.RECORDING || stage == MagicianStage.PLAYING) && stageTicks > clientStageFloor) {
            stageTicks--;
        }
    }

    void beginPlaying(int ticks) {
        stage = MagicianStage.PLAYING;
        stageTicks = ticks;
        sync();
    }

    void finishPlaying() {
        finishPlaying(true);
    }

    // A forced cooldown raised during playback is kept: the playback cooldown never shortens it.
    // 播放期间被强制抬高的冷却会保留：播放冷却绝不缩短它。
    void finishPlaying(boolean applyCooldown) {
        clearTimeline();
        if (applyCooldown) {
            cooldownTicks = Math.max(cooldownTicks, MagicianConstants.PLAYBACK_COOLDOWN_TICKS);
        }
        sync();
    }

    @Override public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) { if(selectedTarget!=null)tag.putUuid("SelectedTarget",selectedTarget); tag.putString("SelectedName",selectedName); tag.putString("Stage",stage.name()); tag.putInt("StageTicks",stageTicks); tag.putInt("CooldownTicks",cooldownTicks); NbtList list=new NbtList(); for(RosterEntry entry:roster){NbtCompound e=new NbtCompound(); e.putUuid("Uuid",entry.uuid()); e.putString("Name",entry.name()); list.add(e);} tag.put("Roster",list); }
    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        selectedTarget = tag.containsUuid("SelectedTarget") ? tag.getUuid("SelectedTarget") : player.getUuid();
        selectedName = tag.getString("SelectedName");
        cooldownTicks = Math.max(0, tag.getInt("CooldownTicks"));
        roster.clear();
        for (NbtElement element : tag.getList("Roster", NbtElement.COMPOUND_TYPE)) {
            NbtCompound entry = (NbtCompound) element;
            if (entry.containsUuid("Uuid")) {
                roster.add(new RosterEntry(entry.getUuid("Uuid"), entry.getString("Name")));
            }
        }
        // Frames are never saved. A server reload keeps the roster and cooldown, not a stage it could not resume.
        // 录制帧不存盘。服务端读档保留名单和冷却，不恢复无法继续的录制或播放阶段。
        if (!player.getWorld().isClient()) {
            clearTimeline();
            return;
        }
        try {
            stage = MagicianStage.valueOf(tag.getString("Stage"));
        } catch (IllegalArgumentException ignored) {
            stage = MagicianStage.IDLE;
        }
        stageTicks = Math.max(0, tag.getInt("StageTicks"));
    }

    /** Owner-only sync. / 只同步给本人。 */
    @Override public boolean shouldSyncWith(ServerPlayerEntity recipient) { return recipient == player; }
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) { buf.writeUuid(selectedTarget()); buf.writeString(selectedName()); buf.writeVarInt(stage.ordinal()); buf.writeVarInt(stageTicks); buf.writeVarInt(cooldownTicks); buf.writeVarInt(roster.size()); for(RosterEntry entry:roster){buf.writeUuid(entry.uuid()); buf.writeString(entry.name());} }
    public void applySyncPacket(RegistryByteBuf buf) { selectedTarget=buf.readUuid(); selectedName=buf.readString(); int ordinal=Math.max(0,Math.min(MagicianStage.values().length-1,buf.readVarInt())); stage=MagicianStage.values()[ordinal]; stageTicks=Math.max(0,buf.readVarInt()); cooldownTicks=Math.max(0,buf.readVarInt()); clientStageFloor=Cadence.clientFloor(stageTicks); clientCooldownFloor=Cadence.clientFloor(cooldownTicks); roster.clear(); int size=buf.readVarInt(); for(int i=0;i<size;i++) roster.add(new RosterEntry(buf.readUuid(), buf.readString())); }
    public void sync(){ if (syncHold == 0) KEY.sync(player); }
    /**
     * Runs {@code writes} (each of which would sync) and syncs once at the end with the final state, e.g. the reset,
     * initial cooldown and roster capture of a role assignment.
     * 执行 {@code writes}（其中每次写入本会各自同步），最后只用最终状态同步一次，例如身份分配时的重置、初始冷却与名单记录。
     */
    public void syncOnceAfter(Runnable writes) {
        syncHold++;
        try {
            writes.run();
        } finally {
            syncHold--;
        }
        sync();
    }
    /** FakePlayer 在 PlayerEntity 构造早期可能尚未注入 GameProfile，不能调用 getName。 */
    private UUID safeOwnUuid() { try { return player.getUuid(); } catch (Throwable ignored) { return new UUID(0L, 0L); } }
    private String safeOwnName() {
        try {
            var profile = player.getGameProfile();
            if (profile != null && profile.getName() != null && !profile.getName().isBlank()) return profile.getName();
        } catch (Throwable ignored) { }
        return "";
    }
    /**
     * Pure sync cadence of the HUD timers, matching {@code MagicianStatusHudRenderer}'s shown seconds
     * ({@code ceil(ticks / 20)}). Nested so tests reach it without loading the component key.
     * HUD 计时的纯同步节奏，与 {@code MagicianStatusHudRenderer} 显示的秒数（{@code ceil(ticks / 20)}）一致。
     * 作为嵌套类，测试无需加载组件键即可访问。
     */
    static final class Cadence {
        private Cadence() {}
        static int shownSeconds(int ticks) { return Math.max(0, TickTime.ceilSecondsRaw(ticks)); }
        static boolean shownSecondChanged(int before, int after) { return shownSeconds(before) != shownSeconds(after); }
        /**
         * Lowest local value that still shows the same second (at least 1 while running, so READY waits for the server).
         * 仍显示同一秒的最低本地值（计时中至少为 1，因此 READY 会等待服务端）。
         */
        static int clientFloor(int ticks) { return ticks <= 0 ? 0 : (shownSeconds(ticks) - 1) * 20 + 1; }
    }
}
