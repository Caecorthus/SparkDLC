package dev.caecorthus.sparkdlc.role.killer.magician;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithBodyRoleAccess;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 回放实体、代理玩家和动作时间线的统一生命周期管理器。 */
public final class MagicianPlaybackManager {
    /**
     * 录制完成后的服务端快照。录制帧和动作属于 transient 数据，不能只依赖
     * CCA 组件本身，否则组件读写/同步时被清空后，客户端仍显示可播放但服务端
     * 会因为列表为空直接放弃播放。
     */
    private static final Map<UUID, RecordingData> READY = new ConcurrentHashMap<>();
    private static final Map<UUID, Active> ACTIVE = new ConcurrentHashMap<>();
    /**
     * Held puppets: puppet entities another feature keeps standing (or lying) as its own body, with no playback
     * session behind them; see {@link #spawnHeldPuppet}. Keyed by the entity, so a held puppet never meets the
     * owner-keyed {@link #ACTIVE} table of real playbacks.
     * 被持有的皮套：由其他功能当作自己的“身体”保留在场上（站立或躺卧）的皮套实体，背后没有播放会话；见
     * {@link #spawnHeldPuppet}。以实体为键，因此被持有的皮套与按主人为键的真实播放表 {@link #ACTIVE} 互不相干。
     */
    private static final Map<MagicianPlaybackEntity, Held> HELD = new ConcurrentHashMap<>();
    private static boolean initialized;
    private MagicianPlaybackManager() {}
    public static void init() {
        if (initialized) return;
        initialized = true;
        // A replayed action can end or replace this playback. Only finish the same session, then let removeIf
        // remove it conditionally. Even an offline owner's puppet must go.
        // 回放动作可能结束或替换本次播放。只对原会话收尾，再由 removeIf 按原值移除。主人离线也要移除皮套。
        ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.entrySet().removeIf(e -> {
            Active active = e.getValue();
            if (!active.tick() || ACTIVE.get(e.getKey()) != active) {
                return false;
            }
            active.entity.discard();
            ServerPlayerEntity owner = server.getPlayerManager().getPlayer(e.getKey());
            if (owner != null) {
                finish(owner, MagicianReplayEvents.PLAYBACK_FINISHED, null);
            }
            return true;
        }));
        // A held puppet that was removed by anything (its chunk, a kill command) leaves the table; its host notices on
        // its own tick. / 被任何原因移除的被持有皮套（区块卸载、kill 指令）离开登记表；其持有方在自己的 tick 中察觉。
        ServerTickEvents.END_SERVER_TICK.register(server -> HELD.keySet().removeIf(MagicianPlaybackEntity::isRemoved));
        // Fabric may fire DISCONNECT on the Netty thread; the cleanup runs on the server thread.
        // Fabric 可能在 Netty 线程触发 DISCONNECT；清理在服务端线程执行。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUuid();
            server.execute(() -> onDisconnect(id));
        });
    }
    public static void cache(MagicianPlayerComponent c) {
        if (c.player() instanceof ServerPlayerEntity p) {
            RecordingData recording = RecordingData.from(c);
            if (recording != null) READY.put(p.getUuid(), recording);
        }
    }

    public static void startPlayback(ServerPlayerEntity owner) {
        MagicianPlayerComponent state = MagicianPlayerComponent.KEY.get(owner);
        if (state.cooldownTicks() > 0) {
            return;
        }
        // CCA may have cleared the transient lists. Keep the cached recording until the puppet actually spawns.
        // 组件 transient 列表已被清空时，从录制完成快照恢复；两者都没有才算真正不可播放。生成成功后才消费缓存。
        UUID id = owner.getUuid();
        RecordingData recording = RecordingData.from(state);
        if (recording == null) {
            recording = READY.get(id);
        }
        if (recording == null) {
            return;
        }
        discard(ACTIVE.remove(id));
        Active playback = Active.spawn(owner, state, recording);
        if (playback == null) {
            return;
        }
        ACTIVE.put(id, playback);
        state.beginPlaying(playback.remaining());
        READY.remove(id);
        NbtCompound data = new NbtCompound();
        putPlayerReference(data, "disguise_player", "disguise_name", state.selectedTarget(), state.selectedName());
        GameRecordManager.recordGlobalEvent(owner.getServerWorld(), MagicianReplayEvents.PLAYBACK_STARTED, owner, data);
    }

    public static int remaining(PlayerEntity player) {
        Active active = ACTIVE.get(player.getUuid());
        return active == null ? 0 : active.remaining();
    }
    public static boolean hasCachedRecording(PlayerEntity player) { return READY.containsKey(player.getUuid()); }
    public static void clearCachedRecording(PlayerEntity player) { READY.remove(player.getUuid()); }
    public static MagicianPlaybackEntity find(Object e) { return e instanceof MagicianPlaybackEntity p?p:null; }
    public static void stopPlaybackSilently(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity owner && discardForStop(owner)) {
            MagicianPlayerComponent.KEY.get(owner).finishPlaying(false);
        }
    }

    public static void stopPlaybackEarly(ServerPlayerEntity owner) {
        if (discardForStop(owner)) {
            finish(owner, MagicianReplayEvents.PLAYBACK_STOPPED_EARLY, null);
        }
    }

    /**
     * Role loss of an owner who is no longer alive in survival (a death that converts into a Wraith): ends the live
     * puppet through the same path, with the same {@code PLAYBACK_FINISHED} replay line, that the playback tick gives
     * a dead owner. Without it the conversion, which runs before that tick, would end the puppet silently and the
     * replay would show a playback that started and never finished. Does nothing for a living owner or without a
     * live playback.
     * 主人已不再以生存模式存活（死亡后转化为冤魂）时的失去职业：经由播放刻对死亡主人所用的同一路径结束活皮套，并记录同样的
     * {@code PLAYBACK_FINISHED} 回放行。否则，先于该播放刻执行的转化会无声地结束皮套，回放中就会出现一次只有开始、没有结束
     * 的播放。主人仍存活或没有进行中的播放时不做任何事。
     */
    public static void finishPlaybackOfDeadOwner(ServerPlayerEntity owner) {
        if (!GameFunctions.isPlayerAliveAndSurvival(owner) && discardForStop(owner)) {
            finish(owner, MagicianReplayEvents.PLAYBACK_FINISHED, null);
        }
    }

    /**
     * Whether this puppet is a live, running playback (server only). A discarded puppet or one whose timeline already
     * ended is not live.
     * 该皮套是否为仍在播放的活皮套（仅服务端）。已移除或时间线已结束的皮套不算。
     */
    public static boolean isLive(@Nullable MagicianPlaybackEntity puppet) {
        if (puppet == null || puppet.isRemoved() || puppet.getWorld().isClient()) return false;
        // A held puppet is live for as long as its host keeps it. / 被持有的皮套在持有方保留期间一直算活皮套。
        if (HELD.containsKey(puppet)) return true;
        UUID owner = puppet.owner();
        Active active = owner == null ? null : ACTIVE.get(owner);
        return active != null && active.entity == puppet;
    }

    /** Whether {@code player} is the Magician who owns this puppet. / {@code player} 是否为该皮套的主人。 */
    public static boolean isOwnedBy(@Nullable MagicianPlaybackEntity puppet, @Nullable PlayerEntity player) {
        return puppet != null && player != null && player.getUuid().equals(puppet.owner());
    }

    /**
     * Every live puppet in {@code world}, snapshotted so ending one never changes the list others see.
     * {@code world} 中所有活皮套的快照，结束其中一个不会影响其余判定。
     */
    public static List<MagicianPlaybackEntity> livePuppets(ServerWorld world) {
        List<MagicianPlaybackEntity> puppets = new ArrayList<>();
        for (Active active : ACTIVE.values()) {
            if (active.entity.getWorld() == world && !active.entity.isRemoved()) puppets.add(active.entity);
        }
        // Held puppets are hit by area weapons and rays like any puppet. / 被持有的皮套与其他皮套一样会被范围武器与射线命中。
        for (MagicianPlaybackEntity held : HELD.keySet()) {
            if (held.getWorld() == world && !held.isRemoved()) puppets.add(held);
        }
        return puppets;
    }

    // ==================== held puppets / 被持有的皮套 ====================

    /**
     * What a feature that holds a puppet hears when a validated weapon hit reaches it (every weapon seam of
     * {@link MagicianPuppetHits} ends in {@link #endPuppet}). The host decides what the hit means and removes the
     * puppet itself when it should go ({@link #discardHeldPuppet}); {@code true} = the weapon hit (it pays its cost),
     * {@code false} = the weapon sees a miss.
     * 持有皮套的功能在一次经校验的武器命中到达皮套时收到的回调（{@link MagicianPuppetHits} 的每个武器接缝都汇入
     * {@link #endPuppet}）。命中意味着什么由持有方决定，皮套该消失时也由它自己移除（{@link #discardHeldPuppet}）；
     * 返回 {@code true} 表示武器命中（付出代价），{@code false} 表示武器按未命中处理。
     */
    @FunctionalInterface
    public interface HeldPuppetHost {
        boolean onWeaponHit(MagicianPlaybackEntity puppet, @Nullable ServerPlayerEntity attacker,
                            Identifier deathReason, @Nullable String weaponKey);
    }

    /**
     * Spawns a puppet that is {@code owner}'s own body (it wears the owner's own skin and name, copies the owner's
     * body scale, holds no equipment) at {@code pos}, in {@code pose}, and keeps it until {@link #discardHeldPuppet},
     * a round end ({@link #clearAll}) or the owner's disconnect. It is no playback: nothing is recorded or replayed,
     * the Magician component of the owner is never touched, and a weapon hit goes to {@code host} instead of the
     * Magician's payout, decoy corpse and replay line. For {@link EntityPose#SLEEPING} the position is the pillow
     * point and {@code yaw} the direction from the feet to the head (see {@link MagicianPuppetBodySize#lyingBox}).
     * Returns null when the entity could not be added to the world.
     * 生成一具作为 {@code owner} 本人身体的皮套（使用主人自己的皮肤与名字，复制主人的体型缩放，不带装备），位于 {@code pos}、
     * 姿态为 {@code pose}，并一直保留到 {@link #discardHeldPuppet}、回合结束（{@link #clearAll}）或主人断线。它不是播放：
     * 不录制也不回放，不触碰主人的魔术师组件；武器命中交给 {@code host}，而不是魔术师的奖励、诱饵尸体与回放记录。
     * {@link EntityPose#SLEEPING} 时位置为枕头点，{@code yaw} 为脚指向头的方向（见 {@link MagicianPuppetBodySize#lyingBox}）。
     * 实体无法加入世界时返回 null。
     */
    public static @Nullable MagicianPlaybackEntity spawnHeldPuppet(ServerPlayerEntity owner, Vec3d pos, float yaw,
                                                                 EntityPose pose, HeldPuppetHost host) {
        java.util.Objects.requireNonNull(host, "host");
        ServerWorld world = owner.getServerWorld();
        MagicianPlaybackEntity entity = new MagicianPlaybackEntity(SparkDlcEntities.magicianPlayback(), world);
        entity.setIdentity(owner.getUuid(), owner.getUuid(), owner.getGameProfile().getName());
        MagicianPuppetBodySize.copyOnto(entity, world, owner.getUuid());
        entity.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0.0F);
        entity.setHeadYaw(yaw);
        entity.setBodyYaw(yaw);
        entity.prevYaw = yaw;
        entity.prevHeadYaw = yaw;
        entity.prevBodyYaw = yaw;
        entity.setPose(pose);
        entity.setPosition(pos); // re-seats the box for the pose / 按姿态重新放置碰撞箱
        entity.markHeldBody();
        if (!world.spawnEntity(entity)) return null;
        HELD.put(entity, new Held(owner.getUuid(), host));
        return entity;
    }

    /** Whether this puppet is a held one (server only). / 该皮套是否为被持有的皮套（仅服务端）。 */
    public static boolean isHeld(@Nullable MagicianPlaybackEntity puppet) {
        return puppet != null && HELD.containsKey(puppet);
    }

    /** Removes a held puppet; a puppet that is not held is left alone. / 移除被持有的皮套；不是被持有的皮套则不动。 */
    public static void discardHeldPuppet(@Nullable MagicianPlaybackEntity puppet) {
        if (puppet != null && HELD.remove(puppet) != null) puppet.discard();
    }

    /**
     * The single forced-end path: every validated weapon hit on a puppet ends here (see {@link MagicianPuppetHits}).
     * Leaves a decoy body (cover role Civilian, owner decision 2026-10-07 D1) with {@code deathReason}, pays the
     * Magician the reward when anyone other than the Magician ended it (D4, blasts included), records the replay
     * event, and starts the playback cooldown. Returns false when the puppet is not live. Callers validate the weapon,
     * reach, aim and line of sight first; this method trusts them.
     * 唯一的强制结束路径：所有经校验的武器命中皮套都汇入此处（见 {@link MagicianPuppetHits}）。按 {@code deathReason}
     * 留下诱饵尸体（掩护身份为平民，所有者 2026-10-07 决定 D1）；只要结束者不是魔术师本人就向魔术师支付奖励
     * （D4，含爆炸）；记录回放事件并进入播放冷却。皮套不是活皮套时返回 false。调用方须先校验武器、距离、瞄准与视线，
     * 本方法直接信任调用方。
     */
    public static boolean endPuppet(MagicianPlaybackEntity puppet, @Nullable ServerPlayerEntity attacker,
                                    Identifier deathReason, @Nullable String weaponName) {
        if (!isLive(puppet)) return false;
        // A held puppet's hit belongs to its host: no payout, no decoy corpse, no Magician replay line.
        // 被持有皮套的命中归其持有方处理：没有奖励，没有诱饵尸体，也不写魔术师的回放记录。
        Held held = HELD.get(puppet);
        if (held != null) return held.host.onWeaponHit(puppet, attacker, deathReason, weaponName);
        Active active = ACTIVE.get(puppet.owner());
        if (active == null) return false;
        ServerPlayerEntity owner = active.owner;
        if (attacker != null && !attacker.getUuid().equals(owner.getUuid())) {
            PlayerShopComponent.KEY.get(owner).addToBalance(MagicianConstants.FORCED_END_REWARD_COINS);
        }
        Active removed = ACTIVE.remove(owner.getUuid());
        if (wasPlaying(owner, removed)) {
            if (removed != null && deathReason != null) {
                spawnCorpse(owner, puppet, deathReason);
            }
            discard(removed);
            finish(owner, MagicianReplayEvents.PLAYBACK_FORCED_END, forcedEndData(puppet, attacker, weaponName));
        }
        return true;
    }

    /**
     * Ends every live puppet, discarding puppets whose owner is offline; used at round end.
     * 结束所有活皮套（主人离线的皮套直接移除）；用于回合结束。
     */
    public static void clearAll() {
        for (Map.Entry<UUID, Active> entry : List.copyOf(ACTIVE.entrySet())) {
            if (ACTIVE.remove(entry.getKey(), entry.getValue())) entry.getValue().entity.discard();
        }
        for (MagicianPlaybackEntity held : List.copyOf(HELD.keySet())) discardHeldPuppet(held);
        READY.clear();
    }

    /**
     * Disconnect cleanup: discards the owner's puppet and drops the cached recording and the ability debounce entry.
     * 断线清理：移除主人的皮套，并丢弃缓存录制与技能去抖记录。
     */
    static void onDisconnect(UUID id) {
        discard(ACTIVE.remove(id));
        for (Map.Entry<MagicianPlaybackEntity, Held> entry : List.copyOf(HELD.entrySet())) {
            if (entry.getValue().owner.equals(id)) discardHeldPuppet(entry.getKey());
        }
        READY.remove(id);
        MagicianAbility.forget(id);
    }

    private static boolean discardForStop(@Nullable ServerPlayerEntity owner) {
        if (owner == null) {
            return false;
        }
        Active removed = ACTIVE.remove(owner.getUuid());
        if (!wasPlaying(owner, removed)) {
            return false;
        }
        discard(removed);
        return true;
    }

    // Explicit stops detach first. The owner's PLAYING stage still needs closing if the puppet is already gone.
    // 主动终止时先移出播放表。即使皮套已不在表中，主人仍处于 PLAYING 时也要收尾。
    private static boolean wasPlaying(ServerPlayerEntity owner, @Nullable Active removed) {
        MagicianPlayerComponent component = MagicianPlayerComponent.KEY.get(owner);
        return removed != null || component.stage() == MagicianStage.PLAYING;
    }

    private static void discard(@Nullable Active active) {
        if (active != null) {
            active.entity.discard();
        }
    }

    private static NbtCompound forcedEndData(MagicianPlaybackEntity hit, @Nullable ServerPlayerEntity attacker,
                                            @Nullable String weapon) {
        NbtCompound data = new NbtCompound();
        putPlayerReference(data, "disguise_player", "disguise_name", hit.disguise(), hit.disguiseName());
        if (attacker != null) {
            putPlayerReference(data, "attacker_player", "attacker_name", attacker.getUuid(), attacker.getName().getString());
        }
        if (weapon != null && !weapon.isBlank()) {
            data.putString("weapon_name", weapon);
        }
        return data;
    }

    private static void finish(ServerPlayerEntity owner, Identifier eventId, @Nullable NbtCompound data) {
        MagicianPlayerComponent.KEY.get(owner).finishPlaying();
        GameRecordManager.recordGlobalEvent(owner.getServerWorld(), eventId, owner, data);
    }

    private static void putPlayerReference(
            NbtCompound data,
            String uuidKey,
            String nameKey,
            UUID uuid,
            String name
    ) {
        if (uuid != null) {
            data.putUuid(uuidKey, uuid);
        }
        if (name != null && !name.isBlank()) {
            data.putString(nameKey, name);
        }
    }
    private static void spawnCorpse(ServerPlayerEntity owner, MagicianPlaybackEntity entity, Identifier deathReason) {
        PlayerBodyEntity body=WatheEntities.PLAYER_BODY.create(owner.getWorld());
        if(body==null)return;
        body.setPlayerUuid(entity.disguise());
        // Decoy (owner decisions 2026-10-07 D1/D2): every body-role display reads the Civilian cover role instead of
        // the copied player's live role, and the server-only registry lets Prophet/Vulture/Kidnapper skip it.
        // 诱饵（所有者 2026-10-07 决定 D1/D2）：所有尸体身份显示读取平民掩护身份而非被复制玩家的实时身份；
        // 仅服务端的登记表让先知、秃鹫与绑匪跳过它。
        ((WraithBodyRoleAccess) body).sparkdlc$setDeathRole(WatheRoles.CIVILIAN.identifier());
        body.setDeathReason(deathReason);
        body.setDeathGameTime(owner.getWorld().getTime());
        float corpseYaw = entity.getHeadYaw();
        body.refreshPositionAndAngles(entity.getX(), entity.getY(), entity.getZ(), corpseYaw, 0.0F);
        // PlayerBodyEntityRenderer 根据 yaw/headYaw/bodyYaw 做“正面朝地”的倒地旋转；
        // 只设置 refreshPositionAndAngles 会留下旧的插值角度，导致头部斜向或瞬间扭转。
        body.setYaw(corpseYaw);
        body.setHeadYaw(corpseYaw);
        body.bodyYaw = entity.bodyYaw;
        body.prevYaw = corpseYaw;
        body.prevHeadYaw = corpseYaw;
        body.prevBodyYaw = entity.bodyYaw;
        if (owner.getWorld().spawnEntity(body)) {
            MagicianDecoyBodies.mark(body);
            // The same cover for the Coroner snapshot, which otherwise falls back to the copied player's live
            // role.
            // 同样的掩护身份写入验尸官快照，否则它会回落到被复制玩家的实时身份。
            CoronerService.recordBodyRole(body, WatheRoles.CIVILIAN.identifier());
        }
    }
    private record Held(UUID owner, HeldPuppetHost host) {}
    private record RecordingData(List<MagicianReplayFrame> frames, List<MagicianRecordedAction> actions) {
        private static @Nullable RecordingData from(MagicianPlayerComponent component) {
            List<MagicianReplayFrame> frames = component.frames();
            return frames.isEmpty() ? null : new RecordingData(frames, component.actions());
        }
    }
    /**
     * Pure playback step over a recording's action list: runs, in list order, every action recorded at {@code index}
     * and returns the cursor for the next tick. The list is ordered by tick (a recording only ever appends at its
     * current, never-decreasing tick, and a new recording starts from an empty list), so the cursor never has to look
     * behind itself and one playback visits each action once instead of rescanning the whole list every tick; the
     * actions that run, and their order, are exactly those of the full scan.
     * 对一次录制的动作列表执行的纯播放步进：按列表顺序执行所有在 {@code index} 刻录制的动作，并返回下一刻使用的游标。列表按
     * 刻有序（录制只会在当前且永不减小的刻追加，新录制从空列表开始），因此游标无需回看，一次播放只访问每条动作一次，而不是每刻
     * 重新扫描整个列表；被执行的动作及其顺序与完整扫描完全一致。
     */
    static int runDueActions(List<MagicianRecordedAction> actions, int cursor, int index,
                             java.util.function.Consumer<MagicianRecordedAction> run) {
        while (cursor < actions.size() && actions.get(cursor).tick() <= index) {
            MagicianRecordedAction action = actions.get(cursor++);
            if (action.tick() == index) run.accept(action);
        }
        return cursor;
    }
    private static final class Active {
        private final ServerPlayerEntity owner;
        private final MagicianPlaybackEntity entity;
        private final MagicianPlaybackFakePlayer proxy;
        private final RecordingData recording;
        private int index;
        /** Next unvisited action; see {@link MagicianPlaybackManager#runDueActions}. / 下一条未访问的动作。 */
        private int actionCursor;

        private Active(ServerPlayerEntity owner, MagicianPlaybackEntity entity, MagicianPlaybackFakePlayer proxy,
                       RecordingData recording) {
            this.owner = owner;
            this.entity = entity;
            this.proxy = proxy;
            this.recording = recording;
        }

        private static @Nullable Active spawn(ServerPlayerEntity owner, MagicianPlayerComponent state,
                                              RecordingData recording) {
            ServerWorld world = owner.getServerWorld();
            MagicianReplayFrame first = recording.frames().getFirst();
            MagicianPlaybackEntity entity = new MagicianPlaybackEntity(SparkDlcEntities.magicianPlayback(), world);
            entity.setIdentity(owner.getUuid(), state.selectedTarget(), state.selectedName());
            MagicianPuppetBodySize.copyOnto(entity, world, state.selectedTarget());
            first.applyTo(entity);
            MagicianPlaybackFakePlayer proxy = new MagicianPlaybackFakePlayer(world,
                    new GameProfile(owner.getUuid(), "[MagicianReplay]"), owner.getUuid(),
                    state.selectedTarget(), state.selectedName());
            first.applyToProxy(proxy);
            return world.spawnEntity(entity) ? new Active(owner, entity, proxy, recording) : null;
        }

        private int remaining() {
            return Math.max(0, recording.frames().size() - index);
        }

        private boolean tick() {
            if (!GameFunctions.isPlayerAliveAndSurvival(owner) || entity.isRemoved() || remaining() == 0) {
                return true;
            }
            MagicianReplayFrame frame = recording.frames().get(index);
            // The proxy aims every replayed action from the visible puppet's pose.
            // 可见皮套和服务端代理必须使用同一帧的位置、视角和姿态。
            // 代理是武器/方块/投掷逻辑的真实执行者，漏同步会让所有目标计算失效。
            frame.applyTo(entity);
            frame.applyToProxy(proxy);
            playKnifePrepare(frame);
            actionCursor = runDueActions(recording.actions(), actionCursor, index,
                    action -> MagicianPlaybackActionExecutor.execute(owner, proxy, entity, action));
            index++;
            return remaining() == 0;
        }

        private void playKnifePrepare(MagicianReplayFrame frame) {
            // The proxy has no client to play KnifeItem.use's sound when use begins.
            // 匕首的起手音效由 KnifeItem.use 在真实客户端侧播放；回放代理没有客户端，
            // 因此在从未使用切换到使用的第一帧补发一次世界声音。
            if (frame.usingItem() && frame.activeHand() != null
                    && frame.getStackInHand(frame.activeHand()).isOf(WatheItems.KNIFE)
                    && (index == 0 || !recording.frames().get(index - 1).usingItem())) {
                proxy.getWorld().playSound(null, proxy.getX(), proxy.getY(), proxy.getZ(),
                        WatheSounds.ITEM_KNIFE_PREPARE, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
        }
    }
}
