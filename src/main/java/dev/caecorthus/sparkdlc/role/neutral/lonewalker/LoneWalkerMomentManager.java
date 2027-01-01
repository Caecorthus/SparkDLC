package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.mixin.sabotage.BlackoutDetailsAccessor;
import dev.caecorthus.sparkdlc.mixin.sabotage.WorldBlackoutComponentAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.PlayerPsychoComponentAccessor;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRewind;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFeignService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelVictory;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.voice.WatheVoiceGroups;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.AnnounceWelcomePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.LookAtS2CPacket;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.corruptcop.CorruptCopPlayerComponent;
import org.agmas.noellesroles.music.MusicMomentType;
import org.agmas.noellesroles.music.WorldMusicComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Lone Walker Moment (孤行者时刻), StarRailExpress' Loose End comeback: what happens when a Refugee comes due, while
 * the Moment runs, and at the rewind. The state lives in {@link RefugeeComponent}, which calls in here from its tick.
 * <ul>
 *     <li>Open: the Seeker's remote sessions end, every living player is snapshotted, the round clock becomes the time
 *     it had plus 120 s, the Refugee is revived through the house revival and promoted, the lights go out for five
 *     seconds, and the entrance plays for everyone (titles, sounds, Darkness and Night Vision, the music on the clients).</li>
 *     <li>Run: every role skill is blocked ({@link #register}), everyone else's camera turns to the Lone Walker for three
 *     seconds, whoever is killed watches through the Lone Walker's eyes until the rewind ({@link #tickWatchers}), and
 *     150 s after the revival the Lone Walker dies ({@link LoneWalkerMomentRules#TIMEOUT_DEATH_REASON}).</li>
 *     <li>Rewind, when the last Lone Walker died: the clock goes back, snapshotted players come back as captured
 *     (the dead through the house revival, their Moment bodies removed), the Lone Walker stays dead. A Lone Walker who
 *     wins ends the round normally: nothing is rewound. Fallen Rival Blades stay dead. A rewound final death
 *     ({@code FinalDeaths}) loses its seal. The Sack Ghost has rules of its own across the rewind
 *     ({@code SackGhostRewind}): its realm is interrupted, it comes back in no form, and no cooldown gets shorter.</li>
 * </ul>
 * 孤行者时刻，即 StarRailExpress 的亡命徒归来：难民到期时、时刻进行中与回溯时发生的事。状态在 {@link RefugeeComponent}，由它的 tick
 * 调用这里。开启：搜寻者的遥控会话结束，给所有存活玩家拍快照，回合时钟设为原有时间加 120 秒，难民经统一复活流程复活并转化，熄灯五秒，
 * 全场登场演出（标题、音效、黑暗与夜视，客户端播放音乐）。进行：所有职业技能被封锁，其他人的镜头转向孤行者三秒，被杀的人在回溯前只能以孤行者的视角观看（{@link #tickWatchers}），复活 150 秒后
 * 孤行者死亡。回溯（最后一名孤行者死亡时）：时钟拨回，拍过快照的玩家按快照归来（死者经统一复活流程，时刻中的尸体移除），
 * 孤行者和死去的对立双刃保持死亡。孤行者获胜则对局正常结束，不做任何回溯。被回溯的终局死亡（{@code FinalDeaths}）的封存
 * 随之解除。布袋鬼在回溯中有自己的规则（{@code SackGhostRewind}）：里世界被中断，归来时不处于任何形态，任何冷却都不会变短。
 */
public final class LoneWalkerMomentManager {

    private LoneWalkerMomentManager() {
    }

    /**
     * Start-up: while a Moment runs in a player's world, every role skill is blocked for everyone (StarRailExpress'
     * global {@code isSkillAvailable}); the flag is synced, so the clients agree.
     * 启动：玩家所在世界处于时刻中时，所有人的职业技能都被封锁（StarRailExpress 的全局 {@code isSkillAvailable}）；该标记已同步，
     * 客户端判断一致。
     */
    public static void register() {
        SparkTraitsApi.registerRoleSkillBlock(player -> RefugeeComponent.isMomentActive(player.getWorld()));
    }

    // ==================== open / 开启 ====================

    static void open(ServerWorld world, RefugeeComponent component, ServerPlayerEntity refugee,
                     RefugeeComponent.RefugeeData data, long now) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!component.isMomentActive()) {
            // Cut what the Moment must not carry, before the snapshot. / 拍快照之前先掐断时刻不能带着的状态。
            LoneWalkerMomentInterrupts.interruptAll(world);
            Map<UUID, PlayerStatsBeforeRefugee> captured = new LinkedHashMap<>();
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (!player.getUuid().equals(refugee.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(player)) {
                    // The Sack Ghost amends its own snapshot (a ghost roaming its realm is captured at its body).
                    // 布袋鬼会修正自己的快照（在里世界中游荡的布袋鬼按其本体所在处拍下）。
                    captured.put(player.getUuid(),
                            SackGhostRewind.atCapture(player, PlayerStatsBeforeRefugee.capture(player)));
                }
            }
            GameTimeComponent clock = GameTimeComponent.KEY.get(world);
            int before = clock.getTime();
            component.worldSnapshot().capture(world);
            component.startMoment(now, before, captured);
            clock.setTime(before + LoneWalkerMomentRules.CLOCK_BONUS_TICKS);
        }
        reviveRefugee(world, game, refugee, data);
        component.addLoneWalker(refugee.getUuid());
        try {
            openingBlackout(world);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.warn("Lone Walker Moment: could not turn the lights off", exception);
        }
        refugee.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING,
                LoneWalkerMomentRules.GLOW_TICKS, 0, false, false));
        RefugeeDesperadoFx.playSpawn(world, refugee);
        announceStart(world, refugee);
    }

    /**
     * The entrance blackout: Wathe's own blackout, cut to {@link LoneWalkerMomentRules#OPENING_BLACKOUT_TICKS} on every
     * lamp and on the world timer, so five seconds later Wathe's own tick relights the lamps (with its flicker) and
     * takes the Blindness and Night Vision away; nobody has to repair anything, on a map with breakers either (this is
     * no lights sabotage: no outage is opened, no breaker trips). A blackout that is already running is somebody
     * else's and is left as it is ({@code triggerBlackout} answers false), and so is a map without lamps (nothing goes
     * dark there).
     * 登场停电：Wathe 自身的停电，把每盏灯与世界计时都截短为 {@link LoneWalkerMomentRules#OPENING_BLACKOUT_TICKS}，于是五秒后由 Wathe
     * 自己的 tick 让灯亮回（带它的闪烁）并移除失明与夜视；不需要任何人维修，有电闸的地图也一样（这不是灯光破坏：不开启熄灯记录，
     * 电闸不跳）。已经在进行的停电属于别人，保持原样（{@code triggerBlackout} 返回 false）；没有灯的地图同样不动（那里本就不会变暗）。
     */
    private static void openingBlackout(ServerWorld world) {
        WorldBlackoutComponent blackout = WorldBlackoutComponent.KEY.get(world);
        if (!blackout.triggerBlackout()) {
            return;
        }
        WorldBlackoutComponentAccessor accessor = (WorldBlackoutComponentAccessor) blackout;
        if (accessor.sparkdlc$getTicks() <= LoneWalkerMomentRules.OPENING_BLACKOUT_TICKS) {
            return;
        }
        for (WorldBlackoutComponent.BlackoutDetails detail : accessor.sparkdlc$getBlackouts()) {
            BlackoutDetailsAccessor lamp = (BlackoutDetailsAccessor) detail;
            lamp.sparkdlc$setTime(Math.min(lamp.sparkdlc$getTime(), LoneWalkerMomentRules.OPENING_BLACKOUT_TICKS));
        }
        accessor.sparkdlc$setTicks(LoneWalkerMomentRules.OPENING_BLACKOUT_TICKS);
    }

    /**
     * The house revival of the Refugee (the T-Virus and Charon revivals' steps): off Wathe's dead list, adventure, own
     * camera, whole again (health mode: a full part pool), an empty inventory, in their room (else where they fell), the
     * trait spent, promoted to the Lone Walker, their own body gone, out of the dead voice group, and welcomed in the new
     * role.
     * 难民的统一复活（T病毒与卡戎复活的步骤）：移出 Wathe 死亡名单、冒险模式、视角回到自身、完好如初（血量模式：部位血量池回满）、
     * 清空物品栏、回到自己房间（否则倒下处）、词条消耗、转化为孤行者、移除自己的尸体、退出死者语音分组，并以新身份欢迎。
     */
    private static void reviveRefugee(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player,
                                      RefugeeComponent.RefugeeData data) {
        bringBack(world, game, player);
        player.clearStatusEffects();
        player.setHealth(player.getMaxHealth());
        player.getHungerManager().setFoodLevel(20);
        // A committed death already did both; a death that bypassed KillPlayer did not. / 落定的死亡已做过这两步；绕过 KillPlayer 的死亡没有。
        BodyHealthComponent.KEY.get(player).restoreAll();
        BodyConditionService.reset(player);
        clearInventory(player);
        Vec3d spawn = roomSpawn(world, game, player, data.deathPos());
        player.teleport(world, spawn.x, spawn.y, spawn.z, Set.of(), player.getYaw(), player.getPitch());

        // The trait is spent (a death that bypassed KillPlayer may have left it on). / 词条已消耗（绕过 KillPlayer 的死亡可能留下它）。
        List<Identifier> active = new ArrayList<>(SparkTraitsApi.getActiveTraitIds(player));
        if (active.remove(TraitIds.REFUGEE)) {
            List<Identifier> revealed = new ArrayList<>(SparkTraitsApi.getRevealedTraitIds(player));
            revealed.remove(TraitIds.REFUGEE);
            SparkTraitsApi.restoreActiveTraitsForRuntime(player, active, revealed);
        }
        SparkReplayApi.withRoleChangeCause(LoneWalkerMomentRules.REVIVAL_CAUSE, (UUID) null,
                () -> LoneWalkerService.promote(world, game, player));
        game.sync();
        discardBodies(world, player.getUuid(), data.deathTick());
        WatheVoiceGroups.resetPlayer(player.getUuid(), "Unable to reset the voice chat group for the Lone Walker");

        Role role = SparkDlcRoleRegistry.loneWalker();
        int killers = game.getStartingKillerCount();
        ServerPlayNetworking.send(player, new AnnounceWelcomePayload(role.identifier().toString(), killers,
                Math.max(0, game.getAllPlayers().size() - killers)));
    }

    /**
     * Off Wathe's dead list and back in the round, the house way (Last Stand, the T-Virus, the Charon): Wathe's own tick
     * would put a listed player back into spectator, so the list goes first; the world component is synced at once so
     * no client keeps drawing the player as dead, and the voice group is reset by the caller.
     * 按统一方式（背水一战、T病毒、卡戎）移出 Wathe 死亡名单并回到对局：名单里的玩家会被 Wathe 自己的 tick 放回旁观，因此先移出
     * 名单；立刻同步世界组件，客户端不再把该玩家画成死者；语音分组由调用方重置。
     */
    private static void bringBack(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player) {
        ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
        game.sync();
        player.setCameraEntity(player);
        player.changeGameMode(GameMode.ADVENTURE);
        player.setAir(player.getMaxAir());
        player.fallDistance = 0.0F;
        player.setVelocity(Vec3d.ZERO);
        player.velocityModified = true;
    }

    private static void clearInventory(ServerPlayerEntity player) {
        player.getInventory().clear();
        player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        player.playerScreenHandler.setCursorStack(ItemStack.EMPTY);
        player.currentScreenHandler.sendContentUpdates();
    }

    /** The player's own room spawn when the map has one, else {@code fallback}. / 地图有房间出生点时取自己的房间，否则 {@code fallback}。 */
    private static Vec3d roomSpawn(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player,
                                   Vec3d fallback) {
        int roomIndex = game.getPlayerRoomIndex(player.getUuid());
        if (roomIndex <= 0) {
            return fallback;
        }
        var config = MapEnhancementsWorldComponent.KEY.get(world).getRoomConfig(roomIndex);
        if (config.isEmpty() || config.get().spawnPoints().isEmpty()) {
            return fallback;
        }
        var points = config.get().spawnPoints();
        return points.get(world.getRandom().nextInt(points.size())).toVec3d();
    }

    /**
     * Removes the bodies of {@code owner} that died at or after {@code sinceTick}: only the deaths the revival or the
     * rewind undoes, never an older body (earlier evidence stays on the train).
     * 移除 {@code owner} 在 {@code sinceTick} 及之后死亡留下的尸体：只移除这次复活或回溯所撤销的死亡，绝不动更早的尸体（更早的
     * 证据留在列车上）。
     */
    static void discardBodies(ServerWorld world, UUID owner, long sinceTick) {
        List<Entity> bodies = new ArrayList<>();
        for (Entity entity : world.iterateEntities()) {
            if (entity instanceof PlayerBodyEntity body && owner.equals(body.getPlayerUuid())
                    && body.getDeathGameTime() >= (int) sinceTick) {
                bodies.add(body);
            }
        }
        bodies.forEach(Entity::discard);
    }

    private static void announceStart(ServerWorld world, ServerPlayerEntity loneWalker) {
        MutableText decoration = Text.literal("AB").formatted(Formatting.RED, Formatting.OBFUSCATED);
        Text title = Text.empty().append(decoration.copy()).append(" ")
                .append(Text.translatable("title.sparkdlc.lone_walker.moment_start").formatted(Formatting.DARK_RED))
                .append(" ").append(decoration.copy());
        Text subtitle = Text.translatable("title.sparkdlc.lone_walker.moment_start.subtitle", loneWalker.getName())
                .formatted(Formatting.WHITE);
        sendTitle(world, title, subtitle);
    }

    private static void sendTitle(ServerWorld world, Text title, Text subtitle) {
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 70, 20));
            viewer.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
            viewer.networkHandler.sendPacket(new TitleS2CPacket(title));
        }
    }

    // ==================== run / 进行 ====================

    /**
     * One tick of a running Moment: the three-second camera turn, then the timeout. {@code LookAtS2CPacket} is the
     * packet vanilla uses for {@code /tp ... facing}, sent every tick of the turn so the Lone Walker stays in view.
     * 时刻进行中的一个 tick：三秒的镜头转向，然后是超时。{@code LookAtS2CPacket} 是原版 {@code /tp ... facing} 所用的包，转向期间
     * 每 tick 发送，让孤行者始终在视野中。
     */
    static void tickMoment(ServerWorld world, RefugeeComponent component, long now) {
        if (now >= component.momentEndTick()) {
            timeout(world, component);
            return;
        }
        if (now >= component.momentStartTick() + LoneWalkerMomentRules.FOCUS_TICKS) {
            return;
        }
        UUID focusId = component.focus();
        ServerPlayerEntity focus = focusId == null ? null : world.getServer().getPlayerManager().getPlayer(focusId);
        if (focus == null) {
            return;
        }
        Vec3d eye = focus.getEyePos();
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            if (!viewer.getUuid().equals(focusId)) {
                viewer.networkHandler.sendPacket(new LookAtS2CPacket(
                        EntityAnchorArgumentType.EntityAnchor.EYES, eye.x, eye.y, eye.z));
            }
        }
    }

    /**
     * Keeps the Moment's watchers ({@link RefugeeComponent#isWatcher}): every snapshotted player who is dead now and no
     * Lone Walker, while a Lone Walker lives. A watcher's camera is put on the living Lone Walker (the focus first) and
     * held there by {@link #heldCamera}; a watcher who is alive again by any revival, or gone from this world, is
     * released and gets their own view back. Players dead before the Moment opened are no watchers: they do not come
     * back at the rewind and spectate as ever.
     * 维护时刻的观看者（{@link RefugeeComponent#isWatcher}）：只要有孤行者存活，每个拍过快照、此刻已死亡且不是孤行者的玩家都是。观看者的
     * 镜头被放到存活的孤行者身上（焦点优先），并由 {@link #heldCamera} 固定在那里；经任何复活重新存活或已离开本世界的观看者被释放，
     * 拿回自己的视角。时刻开启前就已死亡的玩家不是观看者：他们不会在回溯时归来，照常旁观。
     */
    static void tickWatchers(ServerWorld world, RefugeeComponent component) {
        ServerPlayerEntity loneWalker = component.livingLoneWalker(world);
        Set<UUID> watching = new LinkedHashSet<>();
        if (loneWalker != null) {
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            for (UUID uuid : component.snapshotIds()) {
                ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(uuid);
                if (player != null && !player.isDisconnected() && player.getServerWorld() == world
                        && !component.isLoneWalkerOfMoment(uuid) && game.isPlayerDead(uuid)) {
                    watching.add(uuid);
                }
            }
        }
        releaseWatchers(world, component.setWatchers(watching));
        for (UUID uuid : watching) {
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(uuid);
            if (player != null && player.getCameraEntity() != loneWalker) {
                player.setCameraEntity(loneWalker);
            }
        }
    }

    /**
     * Gives former watchers their own view back, once they are watchers no longer (so {@link #heldCamera} lets the
     * change through). / 把自己的视角还给曾经的观看者；此时他们已不再是观看者（因此 {@link #heldCamera} 放行这次切换）。
     */
    static void releaseWatchers(ServerWorld world, Set<UUID> released) {
        for (UUID uuid : released) {
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(uuid);
            if (player != null && !player.isDisconnected() && player.getCameraEntity() != player) {
                player.setCameraEntity(player);
            }
        }
    }

    /**
     * The camera a player's {@code setCameraEntity} really gets ({@code ServerPlayerEntityLoneWalkerWatcherMixin}): a watcher of the
     * running Moment who is still dead stays on the living Lone Walker, whatever asked for another view (the sneak key
     * that leaves a spectated entity, the spectator teleport menu, a click on another entity, vanilla's own reset).
     * Everyone else, and a watcher being revived (off Wathe's dead list first, the house way), gets {@code requested}.
     * 玩家的 {@code setCameraEntity} 实际得到的镜头（{@code ServerPlayerEntityLoneWalkerWatcherMixin}）：当前时刻中仍然死亡的观看者始终留在存活的孤行者
     * 身上，无论是什么要求换视角（离开被旁观实体的潜行键、旁观者传送菜单、点击别的实体、原版自身的重置）。其他所有人，以及正在被复活的
     * 观看者（按统一方式先移出 Wathe 死亡名单），得到 {@code requested}。
     */
    public static @Nullable Entity heldCamera(ServerPlayerEntity player, @Nullable Entity requested) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return requested;
        }
        RefugeeComponent component = RefugeeComponent.KEY.getNullable(world);
        if (component == null || !component.isWatcher(player.getUuid())
                || !GameWorldComponent.KEY.get(world).isPlayerDead(player.getUuid())) {
            return requested;
        }
        ServerPlayerEntity loneWalker = component.livingLoneWalker(world);
        return loneWalker == null ? requested : loneWalker;
    }

    /**
     * 150 s after the revival every living Lone Walker of the Moment dies: forced (no shield, saver or trait stops it)
     * and no attack (listed in damage-parity.gradle). The death then rewinds like any other Lone Walker death.
     * 复活 150 秒后，时刻中所有存活的孤行者死亡：强制（护盾、救援与词条都拦不住），且不是攻击（已列入 damage-parity.gradle）。
     * 这次死亡随后像其他孤行者死亡一样触发回溯。
     */
    private static void timeout(ServerWorld world, RefugeeComponent component) {
        for (UUID uuid : component.loneWalkers()) {
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(uuid);
            if (player != null && GameFunctions.isPlayerPlayingAndAlive(player)) {
                GameFunctions.killPlayer(player, true, null, LoneWalkerMomentRules.TIMEOUT_DEATH_REASON, true);
            }
        }
        if (component.isMomentActive() && component.livingLoneWalker(world) == null) {
            rewind(world, component);
        }
    }

    // ==================== rewind / 回溯 ====================

    /**
     * The last Lone Walker is down: the round goes back to the instant the Moment opened. The clock is set back, online
     * players with snapshots are put back as captured (a dead one is first brought back
     * the house way, with their role put back through the normal role-change path, and the bodies they left during the
     * Moment removed), a Final Moment opened during the Moment ends, the killer team's shared purse goes back to its
     * balance at the opening, and Lone Walkers and fallen Rival Blades stay dead.
     * 最后一名孤行者倒下：对局回到时刻开启的那一刻。时钟拨回；在线的快照玩家按快照归来（死者先按统一方式复活，
     * 身份经常规的换身份路径放回，并移除其在时刻中留下的尸体）；时刻中开启的终局时刻结束；杀手团队的共享钱包回到开启时的余额；
     * 孤行者和死去的对立双刃保持死亡。
     */
    static void rewind(ServerWorld world, RefugeeComponent component) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        long since = component.momentStartTick();
        int clock = component.lastTime();
        Set<UUID> loneWalkers = component.loneWalkers();
        Map<UUID, PlayerStatsBeforeRefugee> snapshots = component.snapshots();
        Set<UUID> watchers = component.watchers();
        boolean finalMomentAtStart = component.finalMomentAtStart();
        int teamPurse = component.teamPurseAtStart();
        int copTrack = component.copTrackAtStart();
        component.worldSnapshot().restore(world);
        component.endMoment();
        // Before anybody is put back: a watcher who is not restored below (offline snapshot, a failed restore) must
        // not stay on the dead Lone Walker's view. / 放回任何人之前：下面没有被恢复的观看者（快照离线、恢复失败）不能留在已死孤行者的视角上。
        releaseWatchers(world, watchers);

        GameTimeComponent.KEY.get(world).setTime(clock);
        // Before anybody is put back: open Sack Ghost realms end as interrupted (no execution) and shades end.
        // 放回任何人之前：开启中的布袋鬼里世界按中断结束（不处决任何人），鬼影结束。
        SackGhostRewind.beforeRewind(world);
        for (UUID uuid : loneWalkers) {
            ServerPlayerEntity loneWalker = world.getServer().getPlayerManager().getPlayer(uuid);
            if (loneWalker != null && !GameFunctions.isPlayerPlayingAndAlive(loneWalker)) {
                loneWalker.clearStatusEffects();
                clearInventory(loneWalker);
                loneWalker.changeGameMode(GameMode.SPECTATOR);
            }
        }

        for (Map.Entry<UUID, PlayerStatsBeforeRefugee> entry : snapshots.entrySet()) {
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(entry.getKey());
            if (player == null || player.isDisconnected() || player.getServerWorld() != world
                    || loneWalkers.contains(player.getUuid())
                    || LoneWalkerRules.isLoneWalker(game.getRole(player))) {
                continue;
            }
            try {
                restorePlayer(world, game, player, entry.getValue(), since);
            } catch (RuntimeException exception) {
                SparkDLC.LOGGER.error("Lone Walker rewind failed for {}", player.getGameProfile().getName(), exception);
            }
        }
        if (!finalMomentAtStart) {
            SparkTraitsApi.rewindFinalMoment(world);
        }
        // The killer team's shared purse goes back too (owner 2026-12-12), last: a role put back above may have paid
        // starting money into it. / 杀手团队的共享钱包同样回溯（所有者 2026-12-12），放在最后：上面放回的身份可能已向其中存入开局金币。
        KillerTeamEconomyService.rewindBalance(world, teamPurse);
        game.setPsychosActive(countPublicPsychos(world));
        rewindCopMusic(world, game, copTrack);

        Text title = Text.translatable("title.sparkdlc.lone_walker.moment_end").formatted(Formatting.GOLD);
        Text subtitle = Text.translatable("title.sparkdlc.lone_walker.moment_end.subtitle").formatted(Formatting.AQUA);
        sendTitle(world, title, subtitle);
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.playSoundToPlayer(SoundEvents.ENTITY_ENDER_DRAGON_DEATH, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
    }

    /**
     * NoellesRoles keeps the effect on the cop but the track on the world. Never retrigger the rewards or replace
     * another event's music. / 黑警效果在玩家身上，曲目在世界上。不要重发奖励或打断其他事件的配乐。
     */
    private static void rewindCopMusic(ServerWorld world, GameWorldComponent game, int track) {
        WorldMusicComponent music = WorldMusicComponent.KEY.get(world);
        MusicMomentType current = music.getCurrentMoment();
        if (current != MusicMomentType.NONE && current != MusicMomentType.CORRUPT_COP_MOMENT) {
            return;
        }
        if (track == 0 && current == MusicMomentType.NONE) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (CorruptCopRules.isCorruptCop(game.getRole(player)) && GameFunctions.isPlayerPlayingAndAlive(player)
                    && CorruptCopPlayerComponent.KEY.get(player).isCorruptCopMomentActive()) {
                if (track != 0) {
                    music.startMusic(MusicMomentType.CORRUPT_COP_MOMENT, track);
                }
                return;
            }
        }
        if (current == MusicMomentType.CORRUPT_COP_MOMENT) {
            music.stopMusic();
        }
    }

    /**
     * Restoring player NBT bypasses Wathe's start/stop counter. Its setter also syncs the rewound world.
     * 恢复玩家快照不会触发 Wathe 的疯魔开始和结束计数。写回计数时 Wathe 也会同步回溯后的世界状态。
     */
    private static int countPublicPsychos(ServerWorld world) {
        int active = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
            if (psycho.getPsychoTicks() > 0
                    && ((PlayerPsychoComponentAccessor) psycho).sparkdlc$getPsychoType().tracksCounter) {
                active++;
            }
        }
        return active;
    }

    private static void restorePlayer(ServerWorld world, GameWorldComponent game, ServerPlayerEntity player,
                                      PlayerStatsBeforeRefugee stats, long since) {
        // A Rival Blade's death has already settled the duel, which is not part of the player snapshot.
        // 对立双刃的死亡已结算决斗，决斗结果不随玩家快照回溯。
        if (game.isPlayerDead(player.getUuid()) && RivalBladesRules.isRivalBlades(game.getRole(player))) {
            return;
        }
        // A feigning Fiend is alive in Wathe. Get it up before the snapshot erases its saved mode and body id.
        // 假死中的魔人在 Wathe 中仍算存活。快照覆盖原游戏模式和假尸体编号前，先让魔人起身。
        FiendFeignService.interruptFeign(player);
        boolean wasDead = !GameFunctions.isPlayerPlayingAndAlive(player);
        if (wasDead) {
            bringBack(world, game, player);
            // Undo the seal with the death, never before revival. / 复活后才随死亡一起撤销封存。
            FinalDeaths.lift(player.getUuid());
        }
        // The Sack Ghost's state is cleared before the role and the snapshot are put back, and its cooldowns are never
        // shortened by the rewind (SackGhostRewind). / 布袋鬼的状态在放回身份与快照之前清空，其冷却绝不因回溯而缩短。
        SackGhostRewind.beforeRestore(player);
        // Only the killer pick changes the actual role. Other factions read the world duel row directly.
        // 只有选杀手会真正换身份，其他阵营直接读世界里的决斗记录。
        var duel = RivalDuelWorldComponent.entry(player);
        boolean choseKiller = RivalBladesRules.isRivalBlades(stats.role()) && duel != null
                && duel.chosen() == RivalDuelWorldComponent.Choice.KILLER;
        restoreRole(game, player, choseKiller ? WatheRoles.KILLER : stats.role());
        stats.restore(player);
        if (stats.dueling() || choseKiller) {
            RivalDuelVictory.reconcileAfterRewind(player, stats.dueling(), choseKiller);
        }
        SackGhostRewind.afterRestore(player);
        if (wasDead) {
            discardBodies(world, player.getUuid(), since);
        }
        WatheVoiceGroups.resetPlayer(player.getUuid(), "Unable to reset the voice chat group after the Lone Walker rewind");
    }

    /**
     * Puts a changed role back through the path every mid-round role change takes ({@code addRole} under a replay cause,
     * then {@code RoleAssigned}); an unchanged role is left alone. The snapshot is restored afterwards, so what the
     * role's listeners hand out is replaced by what the player had.
     * 经由每次局中换身份都走的路径放回已改变的身份（在回放原因下 {@code addRole}，再触发 {@code RoleAssigned}）；未改变的身份不动。
     * 快照随后恢复，因此身份监听器发放的东西会被玩家原有的东西取代。
     */
    private static void restoreRole(GameWorldComponent game, ServerPlayerEntity player, @Nullable Role role) {
        if (role == null || game.getRole(player) == role) {
            return;
        }
        SparkReplayApi.withRoleChangeCause(LoneWalkerMomentRules.REWIND_CAUSE, (UUID) null,
                () -> game.addRole(player, role));
        try {
            RoleAssigned.EVENT.invoker().assignRole(player, role);
        } catch (RuntimeException exception) {
            // The role is committed: log the listener failure, never undo. / 身份已提交：记录监听器故障，绝不撤销。
            SparkDLC.LOGGER.error("Lone Walker rewind: a role-assignment listener failed for {}",
                    player.getGameProfile().getName(), exception);
        }
    }
}
