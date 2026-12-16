/*
 * Derived from StarRailExpress MaChenXuRoleData (serverTick, erosion, drainSan, stages, drawGhostArt, soulDevour,
 * syncTargetMoods) and StalkerLeftClickKillMixin at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Sack Ghost's server logic: the one ticker of the role, the round start, the erosion and the stages, the draw,
 * the soul devour and the target line. The gun warning, the shop and the kit are in {@link SackGhostThreat},
 * {@link SackGhostShopService} and {@link SackGhostLoadoutService}; the realm and the shade are the realm stream's
 * ({@link SackGhostRealmService}, {@link SackGhostEscape}), called from here.
 *
 * <p>Everything here is a power of the ROLE, so everything here asks for the role; the art items never do (iron rule
 * "items are never bound to a role").</p>
 *
 * 布袋鬼的服务端逻辑：职业唯一的计时器、回合开始、侵蚀与阶段、抽取、魂噬与目标行。枪械警示、商店与开局物资分别在
 * {@link SackGhostThreat}、{@link SackGhostShopService} 与 {@link SackGhostLoadoutService}；里世界与鬼影属于里世界部分
 * （{@link SackGhostRealmService}、{@link SackGhostEscape}），由这里调用。
 *
 * <p>这里的一切都是<b>职业</b>的能力，因此都要求该职业；诡物物品从不如此（铁令“物品永远不绑定角色”）。</p>
 */
public final class SackGhostService {
    /** Lang keys, listed in {@code lang-keys.tsv} for the client stream. / 语言键，列在 {@code lang-keys.tsv} 中供客户端部分使用。 */
    public static final String STAGE_ADVANCED_KEY = "message.sparkdlc.sack_ghost.advanced";
    /** The same in a Rain-Prayer Village round, where the clock raises the stage. / 祈雨村对局中的相应文案，那里由时钟提升阶段。 */
    private static final String STAGE_ADVANCED_BY_TIME_KEY = "message.sparkdlc.rain_village.ghost_stage";
    public static final String ART_UNLOCKED_KEY = "message.sparkdlc.sack_ghost.art_unlocked";
    public static final String REALM_UNLOCKED_KEY = "message.sparkdlc.sack_ghost.realm_unlocked";
    public static final String DRAW_COOLDOWN_KEY = "message.sparkdlc.sack_ghost.cooldown";
    public static final String DRAW_FULL_KEY = "message.sparkdlc.sack_ghost.full";
    public static final String DRAW_INVENTORY_FULL_KEY = "message.sparkdlc.sack_ghost.inventory_full";
    public static final String DRAWN_KEY = "message.sparkdlc.sack_ghost.drawn";
    public static final String DRAW_REPLAY_KEY = "replay.skill.sparkdlc.sack_ghost_draw";
    /** Replay data of a draw: the id of the art drawn ({@link GhostArt#id()}). / 抽取的回放数据：抽到的诡物 id。 */
    static final String REPLAY_ART = "art";

    /** The target line is rebuilt once a second of the role's clock. / 目标行每秒（职业时钟）重建一次。 */
    private static final int TARGET_MOOD_INTERVAL_TICKS = 20;
    private static final int DEVOUR_PARTICLES = 16;

    private SackGhostService() {
    }

    // ---- The ticker / 计时器 ----

    /** End of every server tick: {@link #tick} for every player online. / 每个服务端刻结束时：对每名在线玩家调用 {@link #tick}。 */
    static void tickAll(MinecraftServer server) {
        // A copy: a realm that ends may kill, and a kill may move players. / 取副本：里世界结束可能击杀，击杀可能移动玩家。
        for (ServerPlayerEntity player : List.copyOf(server.getPlayerManager().getPlayerList())) {
            tick(player);
        }
    }

    /**
     * One server tick of the role for {@code player}; THE one ticker of the Sack Ghost, called for everybody.
     * <ul>
     * <li>No Sack Ghost: whatever a former one left is cleared ({@link #reset}); nothing else.</li>
     * <li>No round (INACTIVE), or the ghost is dead or a spectator: {@link #reset}.</li>
     * <li>STARTING / STOPPING: the clock stands, nothing is touched (the round start begins the component, the round
     * end resets everybody).</li>
     * <li>ACTIVE and alive: a component that was never begun is begun now, without the kit (a revived ghost, a role
     * set without the assignment event). Then the clock: paused in the safe time and in a time stop it freezes
     * everything; otherwise the counters go down, the shade and the realm are kept up, then the gun warning (every 5
     * ticks), the erosion, the stage announcement and the target line (every 20 ticks).</li>
     * </ul>
     * 职业对 {@code player} 的一个服务端刻；布袋鬼<b>唯一</b>的计时器，对每名玩家调用。不是布袋鬼：清掉曾经的布袋鬼留下的一切，
     * 别无他事。没有对局（INACTIVE）或布袋鬼已死亡 / 旁观：{@link #reset}。STARTING / STOPPING：时钟停走，不动任何东西（回合开始
     * 负责启动组件，回合结束重置所有人）。ACTIVE 且存活：从未启动的组件此刻启动，但不发开局物资（复活的布袋鬼、未经分配事件设置的
     * 职业）。随后是时钟：安全时间与时停中暂停并冻结一切；否则各项倒数减一，维护鬼影与里世界，再依次是枪械警示（每 5 刻）、侵蚀、
     * 阶段播报与目标行（每 20 刻）。
     */
    public static void tick(ServerPlayerEntity player) {
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!SackGhostRules.isSackGhost(game.getRole(player))) {
            if (state.started()) {
                reset(player);
            }
            return;
        }
        GameWorldComponent.GameStatus status = game.getGameStatus();
        if (status == GameWorldComponent.GameStatus.INACTIVE) {
            if (state.started()) {
                reset(player);
            }
            return;
        }
        if (status != GameWorldComponent.GameStatus.ACTIVE) {
            if (state.started()) {
                state.setClockPaused(true);
            }
            return;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) {
            if (state.started()) {
                reset(player);
            }
            return;
        }
        if (!state.started()) {
            state.begin(population(game));
        }
        boolean paused = SackGhostClock.paused(player);
        state.setClockPaused(paused);
        if (paused) {
            return;
        }
        int clock = state.advanceRoleClock();
        // The role's own counters. The shade's two are counted by SackGhostEscape.tick and the realm's timer by
        // SackGhostRealmService.tick (their contracts); the Shroud's and the Echo's belong to the arts, whose holder
        // need not be a Sack Ghost. / 职业自己的倒数。鬼影的两项由 SackGhostEscape.tick 倒数，里世界计时由
        // SackGhostRealmService.tick 倒数（各自的约定）；隐身与回响的两项属于诡物，其持有者不一定是布袋鬼。
        state.tickDown(SackGhostComponent.Counter.DRAW_COOLDOWN);
        state.tickDown(SackGhostComponent.Counter.REALM_COOLDOWN);
        state.tickDown(SackGhostComponent.Counter.HIT_COOLDOWN);
        SackGhostEscape.tick(player, state);
        SackGhostRealmService.tick(player, state);
        if (!state.started() || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            // The realm's end may have ended the ghost too. / 里世界的结束可能也结束了布袋鬼。
            return;
        }
        if (clock % SackGhostRules.THREAT_INTERVAL_TICKS == 0) {
            SackGhostThreat.update(player, state, game);
        }
        erode(player, state, game);
        announceStage(player, state);
        if (clock % TARGET_MOOD_INTERVAL_TICKS == 0) {
            syncTargetMoods(player, state, game);
        }
        state.syncIfDue();
    }

    /**
     * A player starts as a Sack Ghost: at the round start, on final roles, and on a role assignment in a running
     * round. Begins the component (stage 1, the draw cooldown full) and hands out the kit. The caller checked the role.
     * 玩家以布袋鬼身份开始：开局时按最终身份，以及对局进行中的身份分配。启动组件（阶段 1，抽取冷却从满开始）并发放开局物资。职业由
     * 调用方检查。
     */
    static void startRound(ServerPlayerEntity ghost) {
        GameWorldComponent game = GameWorldComponent.KEY.get(ghost.getWorld());
        SackGhostComponent.KEY.get(ghost).begin(population(game));
        SackGhostLoadoutService.grant(ghost);
    }

    /** Round start, after every default listener: every Sack Ghost of the world starts. / 回合开始，在所有默认监听器之后：本世界每名布袋鬼开始。 */
    static void onRoundStart(World world, GameWorldComponent game) {
        for (PlayerEntity player : List.copyOf(world.getPlayers())) {
            if (player instanceof ServerPlayerEntity ghost && SackGhostRules.isSackGhost(game.getRole(ghost))) {
                startRound(ghost);
            }
        }
    }

    /**
     * A role assignment: in an ACTIVE round the new Sack Ghost starts at once. During the round's set-up nothing
     * happens here, because the roles are not final yet; {@link #onRoundStart} follows. Listens in a phase after the
     * default one: the hub's reset listener has cleared the component, and no default listener's starting balance
     * comes after the kit's.
     * 身份分配：在 ACTIVE 回合中，新的布袋鬼立即开始。开局准备期间这里不做任何事，因为身份尚未最终确定；之后有 {@link #onRoundStart}。
     * 在默认阶段之后的阶段监听：总入口的重置监听器已清空组件，也不会有默认监听器的初始余额盖过开局物资的余额。
     */
    static void onRoleAssigned(PlayerEntity player, @Nullable Role role) {
        if (!(player instanceof ServerPlayerEntity ghost) || !SackGhostRules.isSackGhost(role)) {
            return;
        }
        if (GameWorldComponent.KEY.get(ghost.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            startRound(ghost);
        }
    }

    /** The round's player count, the N of the stage thresholds and of the draw cooldown. / 本局人数，即阶段门槛与抽取冷却中的 N。 */
    private static int population(GameWorldComponent game) {
        return game.getAllPlayers().size();
    }

    // ---- Erosion and stages / 侵蚀与阶段 ----

    /**
     * One tick of fear erosion: every role enemy with real mood in range loses mood by distance, more when it has line
     * of sight to the ghost; what it really lost is the ghost's fear. While the ghost's realm is open the erosion is
     * world-wide with a floor of half strength. A ghost in the shade erodes like any other (StarRailExpress makes no
     * exception).
     * 一刻恐惧侵蚀：范围内每名拥有真实心情值的敌人按距离失去心情值，对布袋鬼有视线时更多；实际失去的部分计入布袋鬼的恐惧。布袋鬼的
     * 里世界开启时侵蚀遍及整个世界，强度不低于一半。鬼影状态下的布袋鬼照常侵蚀（StarRailExpress 没有例外）。
     */
    private static void erode(ServerPlayerEntity ghost, SackGhostComponent state, GameWorldComponent game) {
        int stage = state.stage();
        boolean inRealm = SackGhostRealmService.isOpen(ghost);
        double range = SackGhostRules.erosionRange(stage);
        for (ServerPlayerEntity target : ghost.getServerWorld().getPlayers()) {
            if (target == ghost) {
                continue;
            }
            double distance = ghost.distanceTo(target);
            if (!inRealm && !(distance < range)) {
                continue;
            }
            if (!SackGhostTargets.roleEnemy(ghost, target, game) || !SackGhostMood.hasRealMood(target)
                    || !(SackGhostMood.mood(target) > 0.0F)) {
                continue;
            }
            // The sight ray is cast last: only for somebody the erosion can still take from.
            // 视线检测放在最后：只对侵蚀仍能削减的人进行。
            float points = SackGhostRules.erosionSanPoints(stage, distance, target.canSee(ghost), inRealm);
            float removed = SackGhostMood.drain(ghost, target, points, inRealm);
            if (removed > 0.0F) {
                state.addFear(removed);
            }
        }
    }

    /**
     * Announces a stage reached since the last call, whoever added the fear (erosion, an art, the realm melee): the
     * stage line, one line per art the draw gained, the realm line on reaching stage 3, and the sound, to the ghost
     * alone.
     * 播报自上次调用以来达到的阶段，无论恐惧由谁计入（侵蚀、诡物、里世界近战）：阶段提示、抽取池每新增一件诡物一行、到达阶段 3 时的
     * 里世界提示，以及音效，都只发给布袋鬼自己。
     */
    private static void announceStage(ServerPlayerEntity ghost, SackGhostComponent state) {
        int stage = state.stage();
        int announced = state.announcedStage();
        if (stage <= announced) {
            return;
        }
        state.setAnnouncedStage(stage);
        String key = RainVillageRoundComponent.KEY.get(ghost.getWorld()).isMember(ghost)
                ? STAGE_ADVANCED_BY_TIME_KEY : STAGE_ADVANCED_KEY;
        ghost.sendMessage(Text.translatable(key, stage).formatted(Formatting.DARK_PURPLE), false);
        for (GhostArt art : GhostArt.unlocked(stage)) {
            if (art.stage() > announced) {
                ghost.sendMessage(Text.translatable(ART_UNLOCKED_KEY, Text.translatable(art.nameKey()))
                        .formatted(Formatting.LIGHT_PURPLE), false);
            }
        }
        if (announced < SackGhostRules.REALM_STAGE && stage >= SackGhostRules.REALM_STAGE) {
            ghost.sendMessage(Text.translatable(REALM_UNLOCKED_KEY).formatted(Formatting.DARK_RED), false);
        }
        ghost.playSoundToPlayer(SoundEvents.ENTITY_WITHER_AMBIENT, SoundCategory.HOSTILE, 0.8F, 0.65F);
    }

    // ---- The target line / 目标行 ----

    /**
     * Rebuilds what the ghost's client shows above its enemies: the SAN of every role enemy within 64 blocks, or for
     * one without real mood the virtual health the realm melee uses; nearest first, at most 64.
     * 重建布袋鬼客户端显示在敌人头顶的内容：64 格内每名敌人的 SAN；没有真实心情值者则为里世界近战使用的虚拟血量；由近到远，最多 64 人。
     */
    private static void syncTargetMoods(ServerPlayerEntity ghost, SackGhostComponent state, GameWorldComponent game) {
        double rangeSquared = SackGhostRules.TARGET_MOOD_RANGE * SackGhostRules.TARGET_MOOD_RANGE;
        List<ServerPlayerEntity> enemies = new ArrayList<>();
        for (ServerPlayerEntity target : ghost.getServerWorld().getPlayers()) {
            if (target != ghost && ghost.squaredDistanceTo(target) <= rangeSquared
                    && SackGhostTargets.roleEnemy(ghost, target, game)) {
                enemies.add(target);
            }
        }
        enemies.sort(Comparator.comparingDouble(ghost::squaredDistanceTo));
        Map<Integer, SackGhostComponent.TargetMood> moods = new LinkedHashMap<>();
        for (ServerPlayerEntity target : enemies) {
            if (moods.size() >= SackGhostRules.MAX_TARGET_MOODS) {
                break;
            }
            boolean marked = state.isMarked(target.getUuid());
            moods.put(target.getId(), SackGhostMood.hasRealMood(target)
                    ? new SackGhostComponent.TargetMood(SackGhostRules.sanOf(SackGhostMood.mood(target)), 0, marked)
                    : new SackGhostComponent.TargetMood(SackGhostComponent.TargetMood.NO_REAL_MOOD,
                    state.virtualHealth(target.getUuid()), marked));
        }
        state.setTargetMoods(moods);
    }

    // ---- The draw / 抽取 ----

    /**
     * Whether the role's own powers (the draw, the soul devour) answer {@code ghost} right now: a started Sack Ghost,
     * playing and alive in an ACTIVE round, the clock running, not in the shade, and none of the states that silence a
     * role skill (swallowed, stunned, dazed, a trait's skill block). Fear is asked separately because it has a message.
     * 职业自身的能力（抽取、魂噬）此刻是否响应 {@code ghost}：已启动的布袋鬼，在 ACTIVE 回合中参与且存活，时钟在走，不处于鬼影，且没有
     * 任何使职业技能失效的状态（被吞、眩晕、饕餮眩晕、词条的技能封锁）。恐惧另行询问，因为它带有提示。
     */
    private static boolean canUsePowers(ServerPlayerEntity ghost, SackGhostComponent state, GameWorldComponent game) {
        return SackGhostRules.isSackGhost(game.getRole(ghost))
                && state.started()
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(ghost) && !ghost.isSpectator()
                && !SackGhostClock.paused(ghost)
                && !SackGhostEscape.inShade(ghost)
                && !NoellesTaotieSeekerBridge.isSwallowed(ghost)
                && !ControlExpertStun.isStunned(ghost)
                && !TaotieHeadDaze.isDazed(ghost)
                && !SparkTraitsApi.isRoleSkillBlocked(ghost);
    }

    /**
     * The ability key: draws one ghost art. Called by the {@link UseSackGhostDrawC2SPacket} receiver on the server
     * thread, after the payload policy let the packet through; every gate is checked again here. A refusal costs
     * nothing: the cooldown starts, and a Shroud counts as drawn, only when an art really reached the inventory.
     * 技能键：抽取一件诡物。由 {@link UseSackGhostDrawC2SPacket} 的接收方在服务端线程调用，此前数据包策略已放行；每道门槛在此重新检查。
     * 被拒绝不产生任何代价：只有诡物真的进了物品栏，才开始冷却、才把隐身记为已抽到。
     */
    public static void tryDraw(ServerPlayerEntity player) {
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!canUsePowers(player, state, game)) {
            return;
        }
        if (GrandWitchFearService.isPlayerFeared(player)) {
            GrandWitchFearService.sendSkillBlocked(player);
            return;
        }
        int cooldown = state.drawCooldown();
        if (cooldown > 0) {
            player.sendMessage(Text.translatable(DRAW_COOLDOWN_KEY, TickTime.ceilSeconds(cooldown))
                    .formatted(Formatting.RED), true);
            return;
        }
        if (!SackGhostRules.canReceiveArts(artsHeld(player), 1)) {
            player.sendMessage(Text.translatable(DRAW_FULL_KEY).formatted(Formatting.RED), true);
            return;
        }
        List<GhostArt> pool = SackGhostRules.drawPool(state.stage(), state.shroudDrawn());
        if (pool.isEmpty()) {
            return;
        }
        GhostArt art = pool.get(player.getRandom().nextInt(pool.size()));
        if (!SackGhostLoadoutService.deliver(player, new ItemStack(SparkDlcItems.ghostArt(art)))) {
            player.sendMessage(Text.translatable(DRAW_INVENTORY_FULL_KEY).formatted(Formatting.RED), true);
            return;
        }
        SackGhostLoadoutService.sendInventory(player);
        if (art == GhostArt.SHROUD) {
            state.setShroudDrawn(true);
        }
        state.setDrawCooldown(SackGhostRules.drawCooldownTicks(state.population()));
        player.sendMessage(Text.translatable(DRAWN_KEY, Text.translatable(art.nameKey()))
                .formatted(Formatting.LIGHT_PURPLE), true);
        player.playSoundToPlayer(SoundEvents.ITEM_BUNDLE_INSERT, SoundCategory.PLAYERS, 0.7F, 0.75F);
        NbtCompound extra = new NbtCompound();
        extra.putString(REPLAY_ART, art.id());
        GameRecordManager.recordSkillUse(player, SackGhostRules.DRAW_SKILL_ID, null, extra);
    }

    /**
     * How many ghost arts {@code player} holds, for the cap of {@link SackGhostRules#MAX_ART_ITEMS}: the main
     * inventory, the armour slots, the offhand and the cursor. / {@code player} 持有多少件诡物，用于
     * {@link SackGhostRules#MAX_ART_ITEMS} 的上限：主背包、护甲栏、副手与鼠标上的物品。
     */
    static int artsHeld(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int held = artCount(player.currentScreenHandler.getCursorStack());
        for (int slot = 0; slot < inventory.size(); slot++) {
            held += artCount(inventory.getStack(slot));
        }
        return held;
    }

    private static int artCount(ItemStack stack) {
        return stack.getItem() instanceof GhostArtItem ? stack.getCount() : 0;
    }

    /** The replay line of a draw: who drew which art. / 抽取的回放行：谁抽到了哪件诡物。 */
    static @Nullable Text formatDrawReplay(GameRecordEvent event, GameRecordManager.MatchRecord match,
                                           ServerWorld world) {
        NbtCompound data = event.data();
        if (!data.containsUuid("actor")) {
            return null;
        }
        GhostArt drawn = null;
        for (GhostArt art : GhostArt.values()) {
            if (art.id().equals(data.getString(REPLAY_ART))) {
                drawn = art;
            }
        }
        if (drawn == null) {
            return null;
        }
        return Text.translatable(DRAW_REPLAY_KEY,
                ReplayGenerator.formatPlayerName(data.getUuid("actor"), ReplayGenerator.getPlayerInfoCache(match)),
                Text.translatable(drawn.nameKey()));
    }

    // ---- Soul devour / 魂噬 ----

    /**
     * Whether a left click of {@code ghost} on {@code target} is a soul devour: the role's powers answer, the realm is
     * closed (in the realm the click is the realm melee, the realm stream's), the melee interval has passed, and the
     * target is a role enemy with real mood at 15 SAN or less, within 3.3 blocks feet to feet and in sight. The held
     * item does not matter.
     * {@code ghost} 对 {@code target} 的左键是否构成魂噬：职业能力可用，里世界未开启（里世界中的左键是里世界近战，属于里世界部分），
     * 近战间隔已过，且目标是拥有真实心情值、SAN 不高于 15 的敌人，脚对脚距离不超过 3.3 格并在视线内。手持物品无关紧要。
     */
    static boolean canDevour(ServerPlayerEntity ghost, ServerPlayerEntity target) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        GameWorldComponent game = GameWorldComponent.KEY.get(ghost.getWorld());
        return canUsePowers(ghost, state, game)
                && !GrandWitchFearService.isPlayerFeared(ghost)
                && !SackGhostRealmService.isOpen(ghost)
                && state.hitCooldown() <= 0
                && SackGhostTargets.roleEnemy(ghost, target, game)
                && SackGhostMood.hasRealMood(target)
                && SackGhostRules.canDevour(SackGhostMood.mood(target))
                && ghost.squaredDistanceTo(target) <= SackGhostRules.MELEE_REACH * SackGhostRules.MELEE_REACH
                && ghost.canSee(target);
    }

    /**
     * The left click, default phase (the realm melee listens in a phase before it): a click that is no soul devour,
     * an uncharged swing included, is passed on untouched, so the ghost's ordinary attack stays what it was. A devour
     * takes the click: a swing a trait stops is spent for nothing; otherwise the melee interval starts, a Shroud
     * breaks, and ONE attack is struck through the attack core. It is an outright kill in both damage modes (it
     * carries no pool damage), goes through every shield, and still leaves immunities and death-savers their answer.
     * Only a death pays the reward. The victim's inventory is left alone (design 1.5).
     * 左键，默认阶段（里世界近战在其之前的阶段监听）：不构成魂噬的点击（包括未蓄满的挥击）原样放行，因此布袋鬼的普通攻击保持不变。
     * 魂噬会接管这次点击：被词条阻止的挥击白白消耗；否则开始近战间隔、打破隐身，并经攻击核心打出<b>一次</b>攻击。它在两种伤害模式下
     * 都是直接击杀（不带血量池伤害），穿透一切护盾，免疫与免死仍可作答。只有死亡才结算奖励。受害者的物品栏不动（设计 1.5）。
     */
    static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity target,
                                 @Nullable EntityHitResult hitResult) {
        if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity ghost)
                || !(target instanceof ServerPlayerEntity victim) || !canDevour(ghost, victim)) {
            return ActionResult.PASS;
        }
        if (ghost.getAttackCooldownProgress(0.5F) < 1.0F) {
            // An uncharged swing is no devour, and stays whatever it was. / 未蓄满的挥击不是魂噬，原样放行。
            return ActionResult.PASS;
        }
        ItemStack stack = ghost.getStackInHand(hand);
        ghost.resetLastAttackedTicks();
        if (SparkTraitsApi.blocksWeaponAction(ghost, stack)
                || SparkTraitsApi.shouldCancelMeleeAttack(ghost, victim, stack)) {
            return ActionResult.FAIL;
        }
        SackGhostComponent.KEY.get(ghost).setHitCooldown(SackGhostRules.HIT_INTERVAL_TICKS);
        SackGhostForms.breakShroud(ghost);
        ServerWorld serverWorld = ghost.getServerWorld();
        Attacks.strike(BodyHit
                        .of(victim, serverWorld.getDamageSources().playerAttack(ghost), ghost,
                                SparkDlcDeathReasons.SOUL_DEVOUR)
                        .onEachPart(new float[BodyPart.values().length])
                        .from(ghost.getEyePos())
                        .outright()
                        .piercing(Integer.MAX_VALUE)
                        .ignoringShields()
                        .whenVictimDies(() -> devoured(ghost, victim))
                        .build(),
                () -> GameFunctions.killPlayer(victim, true, ghost, SparkDlcDeathReasons.SOUL_DEVOUR));
        return ActionResult.SUCCESS;
    }

    /**
     * What a devoured soul pays: 50 coins, the souls and the two sounds. The 50 is all the ghost earns for this kill:
     * Wathe's own kill money is not paid for this death reason ({@code GameFunctionsSackGhostDevourRewardMixin}).
     * 魂噬得手的结算：50 金币、灵魂粒子与两段音效。这 50 就是布袋鬼此次击杀的全部所得：该死因不支付 Wathe 自带的击杀奖金
     * （{@code GameFunctionsSackGhostDevourRewardMixin}）。
     */
    private static void devoured(ServerPlayerEntity ghost, ServerPlayerEntity victim) {
        if (!ghost.isRemoved()) {
            PlayerShopComponent.KEY.get(ghost).addToBalance(SackGhostRules.DEVOUR_REWARD);
        }
        ServerWorld world = victim.getServerWorld();
        world.spawnParticles(ParticleTypes.SCULK_SOUL, victim.getX(), victim.getBodyY(0.5D), victim.getZ(),
                DEVOUR_PARTICLES, 0.3D, 0.5D, 0.3D, 0.02D);
        world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ENTITY_WARDEN_DEATH,
                SoundCategory.HOSTILE, 0.9F, 0.7F);
        world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.PARTICLE_SOUL_ESCAPE,
                SoundCategory.HOSTILE, 0.65F, 0.6F);
    }

    // ---- Cleanup / 清理 ----

    /**
     * Clears everything the role and the arts keep on {@code player}: the three components. Called on role
     * assignment, Wathe's {@code ResetPlayer}, for every player when a round ends, and by the ticker for a Sack Ghost
     * who lost the role, died or has no round.
     * 清空职业与诡物记在 {@code player} 身上的一切：三个组件。在身份分配、Wathe 的 {@code ResetPlayer}、回合结束时对每名玩家，以及计时器
     * 发现布袋鬼失去身份、死亡或没有对局时调用。
     */
    public static void reset(ServerPlayerEntity player) {
        // During a Lone Walker Moment the cooldowns about to be wiped are remembered: its rewind never shortens one.
        // 孤行者时刻进行中，先记下即将被清空的冷却：时刻的回溯绝不缩短冷却。
        SackGhostRewind.beforeReset(player);
        // Ends an open realm first (body, marks, speed modifiers, the closing realm payload) and drops the
        // shade; arts stream: drop effigies, motions and effects this player owns (add the call here).
        // 核心部分：先结束开启中的里世界（本体、标记、速度修饰符、关闭里世界的数据包）并解除鬼影；诡物部分：清除该玩家的草人、位移与效果。
        SackGhostRealmService.end(player, false);
        SackGhostEscape.end(player);
        // Arts: Shroud, pending Echo, Wail, Parasites, movements and the effigy of this player, before the component
        // is wiped. / 诡物：该玩家的隐身、待返回回响、怨声、寄生、位移与草人，在组件清空之前处理。
        dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtUpkeep.clear(player);
        SackGhostComponent.KEY.get(player).clear();
        SackGhostFormComponent.KEY.get(player).clear();
        SackGhostVictimComponent.KEY.get(player).clear();
    }
}
