package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.civilian.refugee.RefugeeTrait;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Refugee revive queue and the round-wide rewind, ported from StarRailExpress's {@code RefugeeComponent} and cut
 * down to what SparkDLC actually has (no modifiers, no full server-state {@code TimeRewind}, no round areas).
 * <p>
 * The flow is the same as upstream: a Refugee dies, a {@link RefugeeData} is queued for
 * {@link LoneWalkerRules#REVIVE_DELAY_TICKS}; when it comes due the player wakes up as the Lone Walker, the clock is
 * pushed forward by the revive delay and every living player's state is snapshotted. If the Lone Walker then dies,
 * {@link #tryRestore()} puts the clock and everyone's state back to the instant the snapshot was taken, so the whole
 * comeback is erased.
 * 难民复活队列与整局回溯，移植自 StarRailExpress 的 {@code RefugeeComponent}，并按 SparkDLC 的实际情况裁剪
 * （没有 modifier 体系、没有完整的服务器状态 {@code TimeRewind}、没有房间区域）。
 * <p>
 * 流程与上游一致：难民死亡后排入一个 {@link RefugeeData}，等待 {@link LoneWalkerRules#REVIVE_DELAY_TICKS}；到期时
 * 玩家以孤行者身份醒来，时钟被往前推 120 秒，同时为所有存活玩家拍下状态快照。若孤行者随后死亡，
 * {@link #tryRestore()} 会把时钟和所有人的状态拉回快照那一刻，整场回归就像没发生过。
 */
public final class RefugeeComponent implements Component, ServerTickingComponent, AutoSyncedComponent {

    public static final ComponentKey<RefugeeComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("refugee"), RefugeeComponent.class);

    private final World world;
    /** Players waiting to come back as the Lone Walker. / 等待以孤行者身份归来的玩家。 */
    private final List<RefugeeData> pendingRevivals = new ArrayList<>();
    /** State captured when the Lone Walker came back; the rewind target. / 孤行者归来时拍下的状态，也就是回溯目标。 */
    private final Map<UUID, PlayerStatsBeforeRefugee> playersStats = new HashMap<>();

    /** Roles as they stood the instant the moment opened; rewound together with everything else. */
    /** 时刻开启那一瞬间的身份；与其它状态一起回溯。 */
    private final Map<UUID, dev.doctor4t.wathe.api.Role> rolesSnapshot = new HashMap<>();
    /** True while a Lone Walker moment is running. / 孤行者时刻进行中为 true。 */
    private boolean isAnyRevivals;
    /** Set for one tick when the Lone Walker died, so the restore runs outside the kill callback. / 孤行者死亡后的下一 tick 执行回溯。 */
    private boolean isPendingRestore;
    private @Nullable UUID pendingWho;
    /** Round clock at the instant the snapshot was taken. / 拍快照那一刻的回合时间。 */
    private long lastTime;

    /** True while the Lone Walker Moment owns the round timer; synced so every client can draw the percentage. / 时刻是否正在接管计时器，同步给客户端以绘制百分比。 */
    private boolean momentActive;
    /**
     * Every player seen holding the Refugee trait this round. Wathe wipes components on death, so the queue cannot ask
     * the (already reset) victim afterwards; remembering the holder here is what makes the revive reliable.
     * 本局内见过持有难民词条的玩家。Wathe 死亡时会重置组件，因此入队后无法再问（已被重置的）死者，
     * 在这里记住持有者，复活才可靠。
     */
    private final Set<UUID> knownRefugees = new HashSet<>();

    public RefugeeComponent(World world) {
        this.world = world;
    }

    public static RefugeeComponent get(World world) {
        return KEY.get(world);
    }

    public static void register() {
        KillPlayer.AFTER.register(RefugeeComponent::afterKill);
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (!world.isClient()) {
                get(world).serverTick();
            }
        });
    }

    /**
     * StarRailExpress blanks the corpse's inventory on a Lone Walker death; since this port revives everyone the Moment
     * killed, the corpses themselves would be duplicates — dropping them is the honest equivalent.
     * StarRailExpress 在孤行者死亡时清空尸体物品栏；本移植会复活时刻内的所有死者，尸体留着就是重复的影子，
     * 直接移除才等价。
     */
    private static void clearBodies(ServerWorld world) {
        net.minecraft.util.math.Box everything = new net.minecraft.util.math.Box(
                -3.0E7, -3.0E7, -3.0E7, 3.0E7, 3.0E7, 3.0E7);
        for (dev.doctor4t.wathe.entity.PlayerBodyEntity body
                : world.getEntitiesByClass(dev.doctor4t.wathe.entity.PlayerBodyEntity.class, everything, body -> true)) {
            body.discard();
        }
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  Identifier deathReason) {
        if (!(victim.getWorld() instanceof ServerWorld world)) {
            return;
        }
        RefugeeComponent component = get(world);
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);

        // The Lone Walker dying is what ends the moment; queue the rewind instead of running it inside the kill callback.
        // 孤行者死亡即时刻结束；把回溯排到下一 tick，而不是在击杀回调里同步执行。
        if (LoneWalkerRules.isLoneWalker(gameComponent.getRole(victim))) {
            component.onLoneWalkerDeath(victim);
            return;
        }
        if (holdsRefugee(victim)) {
            Vec3d spawn = victim.getPos();
            component.addPendingRevival(victim.getUuid(), spawn.x, spawn.y + 1.0, spawn.z);
            victim.sendMessage(Text.translatable("message.sparkwitch.lone_walker.dormant"), false);
        }
    }

    private static boolean holdsRefugee(ServerPlayerEntity player) {
        try {
            return TraitPlayerComponent.KEY.get(player).getActiveTraitIds().contains(RefugeeTrait.ID);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    // ==================== 复活队列 ====================

    /** Remember who currently holds the trait, and drop the entry once the queue consumed it. / 记住当前持有词条的人，队列消费后移除。 */
    private void trackRefugees() {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (holdsRefugee(player) && GameFunctions.isPlayerAliveAndSurvival(player)) {
                knownRefugees.add(player.getUuid());
            }
        }
    }

    /**
     * Wathe only routes some deaths through {@code GameFunctions.killPlayer}; a Lone Walker who falls off the train or
     * drops into the void never reaches {@code KillPlayer.AFTER}, and the Moment would then run forever. Once a tick,
     * while the Moment is still live, look for a Lone Walker in the dead list and end it through the same path.
     * Wathe 只有部分死亡走 {@code GameFunctions.killPlayer}；孤行者摔下火车或掉进虚空时不会到
     * {@code KillPlayer.AFTER}，时刻就会无限卡住。时刻仍进行时每 tick 扫一次死亡名单，走同一条路结束它。
     */
    private void scanFallenLoneWalker() {
        if (!(world instanceof ServerWorld serverWorld) || !LoneWalkerMomentManager.isActive(world)) {
            return;
        }
        if (isPendingRestore) {
            return;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (!LoneWalkerRules.isLoneWalker(gameComponent.getRole(player))
                    || GameFunctions.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            onLoneWalkerDeath(player);
            return;
        }
    }

    /**
     * Fallback queueing: Wathe does not route every death through {@code GameFunctions.killPlayer} (environmental
     * deaths, the train, self-inflicted damage), so the {@code KillPlayer.AFTER} hook alone can miss a Refugee.
     * Once a second, look for a remembered Refugee sitting in Wathe's dead list and queue them.
     * 兜底入队：Wathe 并非所有死亡都走 {@code GameFunctions.killPlayer}（环境伤害、列车、自伤），
     * 只靠 {@code KillPlayer.AFTER} 会漏掉难民。每秒扫一次死亡名单，把记得的难民补进队列。
     */
    private void scanDeadRefugees() {
        if (!(world instanceof ServerWorld serverWorld) || world.getTime() % 20 != 0) {
            return;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        if (!gameComponent.isRunning()) {
            return;
        }
        dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor accessor =
                (dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor) (Object) gameComponent;
        for (ServerPlayerEntity player : serverWorld.getServer().getPlayerManager().getPlayerList()) {
            UUID uuid = player.getUuid();
            if (!knownRefugees.contains(uuid) || hasPending(uuid)
                    || !accessor.sparkdlc$getDeadPlayers().contains(uuid)) {
                continue;
            }
            pendingRevivals.add(new RefugeeData(uuid,
                    world.getTime() + LoneWalkerRules.REVIVE_DELAY_TICKS, player.getPos()));
            requestSync();
        }
    }

    /** True when this player already has a comeback queued. / 该玩家是否已排队。 */
    public boolean hasPending(UUID uuid) {
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid().equals(uuid)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ticks left before {@code uuid} comes back, or {@code -1} when nothing is queued. Read on both sides: the server
     * uses it for the action-bar reminder, the client for the HUD countdown.
     * 该玩家距离归来还剩多少 tick，没有排队时返回 {@code -1}。两端都用：服务端用于动作栏提示，客户端用于 HUD 倒计时。
     */
    public boolean isMomentActive() {
        return momentActive;
    }

    /** Flips the synced flag; the caller passes the world so the packet reaches every viewer. / 翻转同步标记，调用方传世界以便包送达所有观察者。 */
    public static void setMomentActive(net.minecraft.world.World world, boolean active) {
        RefugeeComponent component = KEY.getNullable(world);
        if (component == null || component.momentActive == active) {
            return;
        }
        component.momentActive = active;
        KEY.sync(world);
    }

    public int countdownTicksFor(UUID uuid) {
        long now = world.getTime();
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid().equals(uuid)) {
                return (int) Math.max(0L, data.revivalTime() - now);
            }
        }
        return -1;
    }

    public void addPendingRevival(UUID uuid, double x, double y, double z) {
        if (hasPending(uuid)) {
            return;
        }
        // 2 minutes = 120 seconds = 2400 ticks, same as upstream. / 两分钟 = 120 秒 = 2400 tick，与上游一致。
        long revivalTime = world.getTime() + LoneWalkerRules.REVIVE_DELAY_TICKS;
        pendingRevivals.add(new RefugeeData(uuid, revivalTime, new Vec3d(x, y, z)));
        requestSync();
    }

    @Override
    public void serverTick() {
        try {
            tickInternal();
        } catch (RuntimeException exception) {
            // A failure here used to kill the whole tick silently; log it loudly so the next report is diagnosable.
            // 这里出错以前会让整个 tick 静默失效；现在大声记日志，下一次反馈就能诊断。
            SparkDLC.LOGGER.error("Refugee tick failed", exception);
        }
    }

    private void tickInternal() {
        // Nothing here may run between rounds: the queue, the snapshot and the moment all belong to the round that
        // created them. This is what used to revive a Refugee out of game and turn players into Lone Walkers off-round.
        // 局间不允许这里做任何事：队列、快照、时刻都属于创建它们的那一局。
        // 以前正是这里让难民在局外复活、玩家在局外变成孤行者。
        if (!(world instanceof ServerWorld tickingWorld) || !GameWorldComponent.KEY.get(tickingWorld).isRunning()) {
            if (!pendingRevivals.isEmpty() || !playersStats.isEmpty() || !rolesSnapshot.isEmpty()) {
                pendingRevivals.clear();
                playersStats.clear();
                rolesSnapshot.clear();
                knownRefugees.clear();
                requestSync();
            }
            return;
        }
        scanFallenLoneWalker();
        trackRefugees();
        scanDeadRefugees();
        if (isPendingRestore) {
            isPendingRestore = false;
            UUID who = pendingWho;
            pendingWho = null;
            tryRestore(who);
        }
        if (pendingRevivals.isEmpty()) {
            return;
        }
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        long now = world.getTime();
        List<RefugeeData> due = new ArrayList<>();
        for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
            ServerPlayerEntity player = serverWorld.getServer().getPlayerManager().getPlayer(data.uuid());
            if (player == null || player.isDisconnected()) {
                // Offline players keep their entry: the queue survives a reconnect. / 离线玩家保留条目，重连后继续。
                continue;
            }
            if (now >= data.revivalTime()) {
                due.add(data);
            } else if ((data.revivalTime() - now) % 600 == 0) {
                player.sendMessage(Text.translatable("message.sparkwitch.lone_walker.countdown",
                        (data.revivalTime() - now + 19) / 20), true);
            }
        }
        for (RefugeeData data : due) {
            ServerPlayerEntity player = serverWorld.getServer().getPlayerManager().getPlayer(data.uuid());
            if (player != null) {
                pendingRevivals.remove(data);
                try {
                    reviveLooseEnd(serverWorld, player);
                } catch (RuntimeException exception) {
                    SparkDLC.LOGGER.error("Failed to revive Refugee {}", player.getName().getString(), exception);
                }
            }
        }
    }

    /**
     * Where the Refugee wakes up: their own compartment when the map exposes one, otherwise the body they fell on.
     * 难民在哪醒来：地图配置了房间出生点就用自己房间，否则退回倒下的尸体位置。
     */
    private static Vec3d roomSpawn(ServerWorld world, ServerPlayerEntity player) {
        Vec3d fallback = new Vec3d(player.getX(), player.getY(), player.getZ());
        try {
            GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
            int roomIndex = gameComponent.getPlayerRoomIndex(player.getUuid());
            if (roomIndex <= 0) {
                return fallback;
            }
            var config = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(world).getRoomConfig(roomIndex);
            if (config.isEmpty() || config.get().spawnPoints().isEmpty()) {
                return fallback;
            }
            var points = config.get().spawnPoints();
            return points.get(world.getRandom().nextInt(points.size())).toVec3d();
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    /**
     * The演出 for every screen: the obfuscated red banner and the white subtitle, per the requirement.
     * 全场演出：红色乱码标题与白色副标题，按需求原文。
     */
    private static void announceMoment(ServerWorld world) {
        Text title = Text.translatable("message.sparkwitch.lone_walker.moment_start_title")
                .styled(style -> style.withColor(net.minecraft.util.Formatting.RED));
        Text subtitle = Text.translatable("message.sparkwitch.lone_walker.moment_start_subtitle")
                .styled(style -> style.withColor(net.minecraft.util.Formatting.WHITE));
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.TitleS2CPacket(title));
            viewer.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.SubtitleS2CPacket(subtitle));
            viewer.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket(10, 70, 20));
        }
    }

    /**
     * Wake the Refugee up as the Lone Walker: wipe their trait, hand them the outlaw loadout, push the clock forward and
     * take the snapshot the round will rewind to.
     * 把难民唤醒成孤行者：抹掉词条、发放亡命徒装备、把时钟往前推，并拍下整局回溯用的快照。
     */
    private void reviveLooseEnd(ServerWorld serverWorld, ServerPlayerEntity player) {
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(serverWorld);

        if (!GameFunctions.isPlayerAliveAndSurvival(player)) {
            // Wathe exposes no revive helper, so drop the UUID from its dead list through the traits accessor and put the
            // player back in adventure mode by hand.
            // Wathe 没有开放复活方法，因此借 traits 的访问器把 UUID 从死亡名单里移除，再手动放回冒险模式。
            dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor accessor =
                    (dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor) (Object) gameComponent;
            accessor.sparkdlc$getDeadPlayers().remove(player.getUuid());
            player.changeGameMode(GameMode.ADVENTURE);
            player.setHealth(player.getMaxHealth());
        }
        player.changeGameMode(GameMode.ADVENTURE);
        player.getInventory().clear();
        player.clearStatusEffects();
        player.setHealth(player.getMaxHealth());

        // The Refugee trait is spent: it must not queue a second comeback. / 难民词条一次性消耗，不能再排第二次复活。
        List<Identifier> remaining = new ArrayList<>(TraitPlayerComponent.KEY.get(player).getActiveTraitIds());
        remaining.remove(RefugeeTrait.ID);
        TraitPlayerComponent.KEY.get(player)
                .setActiveTraits(remaining, dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason.INTERNAL);

        Vec3d revivePos = roomSpawn(serverWorld, player);
        player.teleport(serverWorld, revivePos.x, revivePos.y, revivePos.z, java.util.Set.of(),
                player.getYaw(), player.getPitch());
        LoneWalkerService.promote(serverWorld, gameComponent, player);
        LoneWalkerService.setShieldLayers(player, LoneWalkerRules.shieldLayers(serverWorld.getPlayers().size()));
        // Cut the Moment's role states before the演出 starts, exactly where StarRailExpress does it.
        // 演出开始前先掐断时刻要中断的职业状态，与 StarRailExpress 的次序一致。
        LoneWalkerMomentInterrupts.interruptAll(serverWorld);
        clearBodies(serverWorld);
        // Remember the clock the round had before the Moment takes it over; the rewind restores exactly this.
        // 记下时刻接管前的回合计时器，回溯时原样还原。
        lastTime = GameTimeComponent.KEY.get(serverWorld).getTime();
        RefugeeDesperadoFx.playSpawn(serverWorld, player);
        announceMoment(serverWorld);
        if (!isAnyRevivals) {
            savePlayersStats(serverWorld);
        }

        // StarRailExpress stamps the Lone Walker with `purgatory` for 150s and hangs the world rot, the filter and the
        // bar off it; 150 outlives the 130s Moment so the fade-out lands before the effect drops.
        // StarRailExpress 给孤行者挂 150 秒的 `purgatory`，世界腐烂、滤镜、状态条都挂在它上面；
        // 150 秒比 130 秒的时刻长，于是褪色能先走完再掉效果。
        player.addStatusEffect(new StatusEffectInstance(
                LoneWalkerEffects.purgatoryEntry(), LoneWalkerRules.PURGATORY_TICKS, 0, false, false, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 5 * 60 * 20, 0, false, false));
        Text title = Text.translatable("message.sparkwitch.lone_walker.moment_title");
        Text subtitle = Text.translatable("message.sparkwitch.lone_walker.moment_subtitle", player.getName());
        for (ServerPlayerEntity viewer : serverWorld.getPlayers()) {
            viewer.sendMessage(title, true);
            viewer.sendMessage(subtitle, true);
        }

        isAnyRevivals = true;
        requestSync();
    }

    // ==================== 回溯 ====================

    private void onLoneWalkerDeath(ServerPlayerEntity victim) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        // Another Lone Walker is still standing: the moment continues. / 还有别的孤行者活着：时刻继续。
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(world);
        for (ServerPlayerEntity other : serverWorld.getPlayers()) {
            if (!other.getUuid().equals(victim.getUuid())
                    && GameFunctions.isPlayerAliveAndSurvival(other)
                    && LoneWalkerRules.isLoneWalker(gameComponent.getRole(other))) {
                return;
            }
        }
        isPendingRestore = true;
        pendingWho = victim.getUuid();
        // The Lone Walker is gone for good: drop the shields and every effect, and stop any Refugee still queued so
        // nobody can be revived into a Lone Walker again (this used to loop, and to fire after the round was over).
        // 孤行者彻底退场：清掉护盾与一切效果，并停止仍在队列中的难民，避免有人被再次复活成孤行者
        // （以前会循环，甚至在本局结束之后仍然触发）。
        LoneWalkerService.clearShield(victim);
        victim.clearStatusEffects();
        pendingRevivals.clear();
        knownRefugees.clear();
        victim.changeGameMode(GameMode.SPECTATOR);
    }

    /**
     * Rewind the round to the snapshot: clock, inventory, money, sanity, and every player who died inside the moment
     * comes back where they stood. Ported from {@code afterLooseEndTryRestore}.
     * 把整局拉回快照：时钟、背包、金币、理智，以及在时刻内死亡的玩家全部在原位复活。移植自
     * {@code afterLooseEndTryRestore}。
     */
    private void tryRestore(@Nullable UUID who) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        isAnyRevivals = false;
        GameTimeComponent.KEY.get(serverWorld).setTime((int) lastTime);

        Text title = Text.translatable("message.sparkwitch.lone_walker.moment_ended");
        for (ServerPlayerEntity viewer : serverWorld.getPlayers()) {
            viewer.sendMessage(title, true);
            viewer.networkHandler.sendPacket(new StopSoundS2CPacket(
                    dev.caecorthus.sparkdlc.SparkDlcSounds.LONE_WALKER_MUSIC.getId(),
                    SoundCategory.AMBIENT));
        }

        loadPlayersStats(serverWorld);
        // Roles are part of the snapshot: the Lone Walker promotion, and any conversion that happened inside the
        // moment, must be undone so everyone is exactly who they were when it opened.
        // 身份也是快照的一部分：孤行者转化以及时刻内发生的任何身份变化都要撤销，保证每个人回到时刻开启时的身份。
        GameWorldComponent roleWorld = GameWorldComponent.KEY.get(serverWorld);
        // Everyone is rewound except the Lone Walker himself: he keeps the role he was promoted into, because the
        // requirement rewinds the round around him, not him.
        // 除孤行者本人外全部回溯：他保留被转化后的身份，因为需求回溯的是他周围的那一局，而不是他。
        dev.doctor4t.wathe.api.Role loneWalkerRole = who == null ? null : roleWorld.getRole(who);
        roleWorld.getRoles().clear();
        roleWorld.getRoles().putAll(rolesSnapshot);
        if (who != null && loneWalkerRole != null) {
            roleWorld.getRoles().put(who, loneWalkerRole);
        }
        roleWorld.sync();
        rolesSnapshot.clear();
        LoneWalkerMomentManager.end(serverWorld);
        playersStats.clear();
        pendingRevivals.clear();
        requestSync();
    }

    /** Snapshot every living player plus the clock. / 为所有存活玩家与时钟拍快照。 */
    public void savePlayersStats(ServerWorld serverWorld) {
        playersStats.clear();
        rolesSnapshot.clear();
        rolesSnapshot.putAll(GameWorldComponent.KEY.get(serverWorld).getRoles());
        for (ServerPlayerEntity player : serverWorld.getServer().getPlayerManager().getPlayerList()) {
            if (GameFunctions.isPlayerAliveAndSurvival(player)) {
                playersStats.put(player.getUuid(), PlayerStatsBeforeRefugee.saveFromPlayer(player, true));
            }
        }
    }

    /** Put every snapshotted player back, reviving the ones who died during the moment. / 还原所有快照玩家，并复活时刻内死亡者。 */
    public void loadPlayersStats(ServerWorld serverWorld) {
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(serverWorld);
        for (Map.Entry<UUID, PlayerStatsBeforeRefugee> entry : playersStats.entrySet()) {
            ServerPlayerEntity player = serverWorld.getServer().getPlayerManager().getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            // The dead Lone Walker is deliberately left where he fell; only the round around him is rewound.
            // 已经倒下的孤行者刻意留在原地，被回溯的只有他周围的那一局。
            if (LoneWalkerRules.isLoneWalker(gameComponent.getRole(player))) {
                continue;
            }
            if (!GameFunctions.isPlayerAliveAndSurvival(player)) {
                dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor accessor =
                        (dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor) (Object) gameComponent;
                accessor.sparkdlc$getDeadPlayers().remove(player.getUuid());
                // The full revive path, not just the gamemode: `resetPlayer` clears the spectator flag, every
                // death-screen component, then puts the player back into adventure mode. Doing it by hand is what
                // left players "alive but still in the death channel".
                // 走完整重生链路而不是只改游戏模式：`resetPlayer` 会清掉观战标记与所有死亡界面组件，再恢复冒险模式。
                // 手工改模式正是"活着却仍在死亡频道"的原因。
                GameFunctions.resetPlayer(player);
                player.setHealth(player.getMaxHealth());
            }
            // Leaving the death channel is more than the gamemode: the game world has to be re-synced so every client
            // stops rendering this player as a corpse/spectator. Without it the player is alive but still in the
            // death channel. `changeGameMode` already resets the client camera.
            // 退出死亡频道不只是改游戏模式：还要重新同步世界组件，否则别的客户端仍把他画成尸体/观战者。
            // `changeGameMode` 本身已经会重置客户端镜头。
            gameComponent.sync();
            PlayerStatsBeforeRefugee.loadToPlayer(player, entry.getValue());
        }
    }

    public boolean isAnyRevivals() {
        return isAnyRevivals;
    }

    public long lastTime() {
        return lastTime;
    }

    /** The synced part only carries a flag, so clients can mute the moment's ambience. / 同步内容只有一个标记，供客户端调静音。 */
    private void requestSync() {
        KEY.sync(world);
    }

    /**
     * Only the pending countdowns travel to the client: the HUD needs to know how long is left, nothing else.
     * 同步内容只有待执行的倒计时，客户端 HUD 需要知道还剩多久，其余一概不发。
     */
    @Override
    public void writeToNbt(NbtCompound tag, net.minecraft.registry.RegistryWrapper.WrapperLookup lookup) {
        NbtList list = new NbtList();
        for (RefugeeData data : pendingRevivals) {
            NbtCompound entry = new NbtCompound();
            entry.putUuid("uuid", data.uuid());
            entry.putLong("time", data.revivalTime());
            list.add(entry);
        }
        tag.putBoolean("momentActive", momentActive);
        tag.put("pending", list);
    }

    @Override
    public void readFromNbt(NbtCompound tag, net.minecraft.registry.RegistryWrapper.WrapperLookup lookup) {
        pendingRevivals.clear();
        momentActive = tag.getBoolean("momentActive");
        if (tag.contains("pending")) {
            NbtList list = tag.getList("pending", NbtCompound.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                NbtCompound entry = list.getCompound(i);
                pendingRevivals.add(new RefugeeData(entry.getUuid("uuid"), entry.getLong("time"), Vec3d.ZERO));
            }
        }
    }

    /** One queued comeback. / 一条待执行的复活。 */
    public record RefugeeData(UUID uuid, long revivalTime, Vec3d spawnPos) {
    }
}
