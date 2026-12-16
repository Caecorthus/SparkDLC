package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightKit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightLoadoutComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightLoadouts;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightSettingsComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The Rain-Prayer Village mode, {@code sparkdlc:rain_village} (祈雨村, owner 2026-12-13, its round 2026-12-15): the
 * Sack Ghost and its Vengeful Souls (怨魂) keep the Operators (干员) from escaping the village. This class is the
 * round's frame: registration, sides and roles, kits, the rules other features ask, the end. Its two worlds are
 * {@link RainVillagePhaseService}, coming back to life is {@link RainVillageRevivalService}, the Operators' objectives
 * are {@link RainVillageRiteService}, every number is in {@link RainVillageRules}. What a round is:
 * <ul>
 *     <li><b>Start</b> ({@link #begin}, inside Wathe's {@code initializeGame}): players are shuffled;
 *     {@link RainVillageRules#soulCount} of them are Vengeful Souls (the map's count,
 *     {@code /sparkdlc rainVillage souls}, else one), everyone else is an Operator. Exactly one soul is the Sack Ghost
 *     ({@code role.killer.sackghost}), every other soul a Vengeful Spirit ({@link VengefulSpiritRole}); an Operator
 *     is the team fight's {@link OperatorRole} with the Operator's part maxima
 *     ({@link TeamFightSettingsComponent#partMax}).</li>
 *     <li><b>Surface world</b>: both sides prepare and buy, and no member can affect another. <b>Underworld</b>: the
 *     hunt. Friendly fire is off in both (one {@code PlayerAffectPolicy}, which every guarded action and every
 *     body-health hit obeys).</li>
 *     <li><b>Life</b>: an Operator has the nine body parts and one life; a soul has one HP number behind a recovering
 *     shield ({@code health.vitality}), larger the more players the round started with, and comes back when killed. A
 *     killed Operator and whoever joins later become Vengeful Spirits.</li>
 *     <li><b>Body health</b> (owner: "必须开启血量系统"): the whole system is on for as long as a round runs. The
 *     round requires the server-wide switch ({@link HealthModeComponent#requireForRound}) at the start and on every
 *     tick, because the part hit boxes, the medical items, the tablet's medical shop and the health-mode halves of a
 *     few traits read that switch. A switch a round had to turn on is owed beside the switch
 *     ({@link HealthModeComponent#isForcedByRound}), not in the round's world, which may be a disposable copy, and is
 *     paid ({@link #releaseBodyHealth}) at the end of the round, or by a check on every server tick for a round that
 *     never reached its end. An administrator's {@code /sparkdlc healthMode on} during a round is the server's own
 *     setting and stays. One {@code BodyPoolCoverage} rule also keeps every member on the pool whatever the switch
 *     says.</li>
 *     <li><b>Kit</b> ({@link #handOutKits}): an Operator loses Wathe's letter and room key and gets the saved team
 *     fight loadout ({@link TeamFightKit}); coins and mana for everybody. The team fight's shop, which answers the
 *     Operator's role, is emptied for members: this mode sells through the village's merchants.</li>
 *     <li><b>Instinct</b>: the key outlines living members of the own side in the side's colour, above the team
 *     fight's policy (which skips everything for an Operator); everything else is left to the other policies.</li>
 *     <li><b>End</b> ({@link RainVillageRules#result}): the souls win when no Operator is alive or the underworld's
 *     time is up; the Operators win by finishing the rite at the altar ({@link RainVillageRiteService}), or when no
 *     soul is left at all. {@code /sparkdlc rainVillage escape}, for an administrator or a command block, ends the
 *     round the way the rite does ({@link #escape}).</li>
 * </ul>
 * 祈雨村模式 {@code sparkdlc:rain_village}（所有者 2026-12-13，对局内容 2026-12-15）：布袋鬼与它的怨魂阻止干员逃离村庄。本类是对局的
 * 框架：注册、阵营与身份、装备、供其他功能询问的规则、结束。两个世界见 {@link RainVillagePhaseService}，死后归来见
 * {@link RainVillageRevivalService}，干员的目标见 {@link RainVillageRiteService}，全部数值在 {@link RainVillageRules}。一局的构成：
 * <ul>
 *     <li><b>开局</b>（{@link #begin}，位于 Wathe 的 {@code initializeGame} 内）：玩家洗牌；其中
 *     {@link RainVillageRules#soulCount} 人为怨魂（取地图的设定 {@code /sparkdlc rainVillage souls}，否则一名），其余都是干员。
 *     怨魂中恰好一人是布袋鬼（{@code role.killer.sackghost}），其余怨魂都是怨灵（{@link VengefulSpiritRole}）；干员即团队战的
 *     {@link OperatorRole}，并采用干员的部位上限（{@link TeamFightSettingsComponent#partMax}）。</li>
 *     <li><b>表世界</b>：双方准备与购物，成员之间谁也影响不了谁。<b>里世界</b>：猎杀。两个世界都关闭友伤（一条
 *     {@code PlayerAffectPolicy}，所有受守卫的动作和每一次部位伤害都遵守它）。</li>
 *     <li><b>生命</b>：干员有九个部位、一条命；怨魂只有一个血量数值，挡在可恢复的护盾之后（{@code health.vitality}），开局人数越多
 *     越厚，被杀后会归来。被杀的干员与之后加入的人成为怨灵。</li>
 *     <li><b>部位血量</b>（所有者：“必须开启血量系统”）：对局进行期间整套系统都开启。对局在开局与每个 tick 都要求开启全服开关
 *     （{@link HealthModeComponent#requireForRound}），因为部位判定箱、医疗物品、平板的医疗商店以及若干词条的血量模式部分读取的都是
 *     它。不得不由对局打开的开关是记在开关旁边的欠账（{@link HealthModeComponent#isForcedByRound}），而不是记在对局的世界里——那
 *     可能是用完即弃的副本；它在对局结束时归还（{@link #releaseBodyHealth}），没能走到结束的对局则由每个服务端 tick 的检查归还。
 *     管理员在对局期间执行的 {@code /sparkdlc healthMode on} 是服务器自己的设定，会保留。另有一条 {@code BodyPoolCoverage} 规则，
 *     让每名成员无论开关如何都使用血量池。</li>
 *     <li><b>装备</b>（{@link #handOutKits}）：干员失去 Wathe 的信件与房间钥匙，并获得已保存的团队战配装（{@link TeamFightKit}）；
 *     所有人获得金币与魔力。按干员身份作答的团队战商店对成员会被清空：本模式通过村中的商人出售物品。</li>
 *     <li><b>本能</b>：按键以阵营颜色勾勒己方存活的成员，优先级高于团队战的策略（后者对干员跳过一切）；其余一概交给其他策略。</li>
 *     <li><b>结束</b>（{@link RainVillageRules#result}）：没有存活的干员，或里世界时间耗尽，怨魂获胜；干员在祭坛完成仪式
 *     （{@link RainVillageRiteService}），或一名怨魂也不剩，干员获胜。供管理员或命令方块使用的
 *     {@code /sparkdlc rainVillage escape} 以与仪式相同的方式结束对局（{@link #escape}）。</li>
 * </ul>
 */
public final class RainVillageService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("rain_village");
    /** The id of the mode's body-pool coverage rule. / 本模式的血量池覆盖规则 id。 */
    public static final Identifier POOL_COVERAGE_ID = MODE_ID;

    // The outline of a living member of the viewer's own side, on the instinct key; shared, as the policy runs per
    // entity per frame. / 观察者己方存活成员的轮廓，需按住本能键；共用实例，因为该策略每帧对每个实体运行。
    private static final FactionInstinctPolicy.InstinctResult OPERATOR_OUTLINE =
            FactionInstinctPolicy.InstinctResult.show(RainVillageSide.OPERATORS.color(), true,
                    RainVillageRules.INSTINCT_PRIORITY);
    private static final FactionInstinctPolicy.InstinctResult SOUL_OUTLINE =
            FactionInstinctPolicy.InstinctResult.show(RainVillageSide.VENGEFUL_SOULS.color(), true,
                    RainVillageRules.INSTINCT_PRIORITY);

    /**
     * How long after the last tick of a round the periodic check still takes the switch as needed, in server ticks.
     * It covers a round whose world is not among the server's worlds, and the gap between two ticks of a round.
     * 对局最后一次 tick 之后，周期检查仍认为开关被需要的时长（服务端 tick）。它兜住所在世界不在服务器世界列表中的对局，以及
     * 对局两次 tick 之间的间隙。
     */
    static final int RELEASE_GRACE_TICKS = 40;
    private static final int NO_ROUND_TICK = -1;

    private static GameMode mode;
    // The server tick at which a round last required the switch; transient, server thread only.
    // 对局最近一次要求开启开关时的服务端 tick；不存盘，只在服务端线程上读写。
    private static int lastRoundTick = NO_ROUND_TICK;

    private RainVillageService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new RainVillageGameMode(MODE_ID));

        // Read on both sides and on every hit: the synced round alone answers it.
        // 两端都会读取，且每次受击都会读取：只由已同步的对局作答。
        BodyPoolCoverage.register(POOL_COVERAGE_ID, RainVillageService::onBodyPool);
        SparkFactionApi.registerPlayerAffectPolicy(RainVillageService::canAffect);
        SparkFactionApi.registerInstinctPolicy(RainVillageService::instinctHighlight);
        GameEvents.ON_FINISH_INITIALIZE.register(RainVillageService::handOutKits);
        GameEvents.ON_FINISH_FINALIZE.register(RainVillageService::afterRound);
        // After the team fight's listener (TeamFightService.register runs first, and both are in the default phase,
        // which Fabric runs in registration order): it empties what that one built. On both sides, as the shop is.
        // 位于团队战的监听器之后（TeamFightService.register 先运行，二者都在默认阶段，Fabric 按注册顺序执行）：它清空的正是
        // 那个监听器构建的内容。与商店一样在两端运行。
        BuildShopEntries.EVENT.register(RainVillageService::closeOperatorShop);
        // Wathe shows coins to killers only; here every living member has some to spend.
        // Wathe 只向杀手显示金币；而这里每名存活成员都有金币可花。
        CanSeeMoney.EVENT.register(player -> onBodyPool(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                ? CanSeeMoney.Result.ALLOW : null);
        RainVillagePhaseService.register();
        RainVillageRevivalService.register();
        RainVillageReplay.register();
        // The round is saved with the world like Wathe's game; one whose game is gone after a restart is dropped,
        // so its sides do not go on deciding who may hurt whom, and who is on the body-health pool, in the lobby.
        // A switch such a round still owes is paid by the check below, on the first tick.
        // 对局与 Wathe 的游戏一样随世界存盘；重启后游戏已不存在的对局会被丢弃，以免它的阵营继续在大厅里决定谁能伤害谁、
        // 谁使用部位血量池。这样的对局仍欠着的开关由下面的检查在第一个 tick 归还。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            // A tick count of another server run (an integrated server started again) means nothing here.
            // 另一次服务器运行（再次启动的内置服务器）留下的 tick 计数在这里毫无意义。
            lastRoundTick = NO_ROUND_TICK;
            for (ServerWorld world : server.getWorlds()) {
                RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
                GameWorldComponent game = GameWorldComponent.KEY.get(world);
                if (round.active() && (!isRainVillage(game)
                        || game.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE)) {
                    round.clear();
                }
            }
        });
        // The periodic half of the body-health debt (see releaseBodyHealth): one boolean read while nothing is owed.
        // 部位血量欠账的周期检查部分（见 releaseBodyHealth）：没有欠账时只读一个布尔值。
        ServerTickEvents.END_SERVER_TICK.register(server -> reconcileBodyHealth(server, server.getTicks()));
    }

    /** Whether the game is a Rain-Prayer Village round. / 该对局是否为祈雨村对局。 */
    public static boolean isRainVillage(GameWorldComponent game) {
        GameMode current = game.getGameMode();
        // Identity, as Wathe's modes are singletons. / 按同一性比较，因为 Wathe 的模式都是单例。
        return current != null && current == mode;
    }

    // ---- round ----

    static void begin(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        List<ServerPlayerEntity> order = new ArrayList<>(players);
        Collections.shuffle(order, new Random(world.getRandom().nextLong()));
        int souls = RainVillageRules.soulCount(order.size(), RainVillageMapComponent.KEY.get(world).souls());

        // The first `souls` of the shuffled players are the Vengeful Souls, and the first of them is the Sack Ghost.
        // 洗牌后的前 `souls` 名玩家是怨魂，其中第一名是布袋鬼。
        Map<UUID, RainVillageSide> assigned = new LinkedHashMap<>();
        Map<UUID, Role> roles = new LinkedHashMap<>();
        Role sackGhost = SparkDlcRoles.sackGhost();
        for (int index = 0; index < order.size(); index++) {
            UUID id = order.get(index).getUuid();
            boolean soul = index < souls;
            assigned.put(id, soul ? RainVillageSide.VENGEFUL_SOULS : RainVillageSide.OPERATORS);
            roles.put(id, !soul ? OperatorRole.ROLE : index == 0 ? sackGhost : VengefulSpiritRole.ROLE);
        }
        // The sides first: from here on every member is on the body-health pool, and whatever listens to the role
        // assignments below already finds the round it happens in. Then the whole body-health system, before any
        // role is dealt.
        // 先写入阵营：从这里起每名成员都使用部位血量池，下面的身份分配所触发的监听器也已能看到所处的对局。随后在发放任何身份之前
        // 打开整套部位血量系统。
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        int[] operatorMax = TeamFightSettingsComponent.get(world.getServer()).partMax();
        round.begin(assigned, BodyHealthRules.total(operatorMax));
        RainVillageRiteService.begin(world);
        requireBodyHealth(world.getServer());

        // As Wathe's murder mode does: every role is stored before the first assignment is announced, so a listener
        // that looks at the other players sees the final roles. addRole stores the role without telling anybody; the
        // event is what the rest of the mod listens to (the Sack Ghost's reset and Wathe's own killer start).
        // 与 Wathe 的谋杀模式相同：先存好所有身份，再通知第一个分配，这样查看其他玩家的监听器看到的就是最终身份。addRole 只存储
        // 身份而不通知任何人；模组其余部分监听的是这个事件（布袋鬼的重置与 Wathe 自身的杀手开局）。
        for (ServerPlayerEntity player : order) {
            game.addRole(player, roles.get(player.getUuid()));
        }
        for (ServerPlayerEntity player : order) {
            Role role = roles.get(player.getUuid());
            RoleAssigned.EVENT.invoker().assignRole(player, role);
            if (assigned.get(player.getUuid()) == RainVillageSide.OPERATORS) {
                BodyHealthComponent.KEY.get(player).setBaseMaxHealth(operatorMax);
            } else {
                RainVillageRevivalService.startSoulLife(world, round, player);
            }
        }
        RainVillagePhaseService.beginSurface(world, order);

        for (ServerPlayerEntity player : order) {
            RainVillageSide side = assigned.get(player.getUuid());
            announce(player, side, roles.get(player.getUuid()));
            player.sendMessage(RainVillageRiteService.task(world, round, side), false);
        }
    }

    static void tick(ServerWorld world, GameWorldComponent game) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        if (round.active()) {
            // One boolean read while it is on. / 开关开着时只读一个布尔值。
            requireBodyHealth(world.getServer());
        }
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        if (!round.active() || round.decided()) {
            return;
        }
        RainVillageRevivalService.countAway(world, round);
        // Wathe does not end a mode when its clock runs out; the mode asks the clock. On the surface its end is the
        // switch to the underworld, not the end of the round.
        // Wathe 不会在时钟耗尽时替模式结束对局；由模式自己询问时钟。在表世界，时钟耗尽意味着切换到里世界，而不是对局结束。
        RainVillageSide winner = RainVillageRules.result(
                alive(world, round, RainVillageSide.OPERATORS),
                RainVillageRevivalService.soulsLeft(round),
                round.inUnderworld() && !GameTimeComponent.KEY.get(world).hasTime()).winner();
        if (winner != null) {
            finish(world, round, winner);
            return;
        }
        if (round.onSurface()) {
            RainVillagePhaseService.tickSurface(world, game, round);
        } else {
            RainVillagePhaseService.raiseGhostStage(world, round);
        }
        RainVillageRevivalService.tick(world, round);
        // Last, as it may end the round. / 放在最后，因为它可能结束对局。
        RainVillageRiteService.tick(world, round);
    }

    /**
     * Ends the running round of {@code world} as the Operators' win: their rite is finished, or an administrator says
     * so. False when no round runs there that is still undecided.
     * 以干员获胜结束 {@code world} 中进行的对局：他们的仪式已完成，或由管理员宣布。那里没有尚未分出胜负的对局时返回 false。
     */
    public static boolean escape(ServerWorld world) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        if (!round.active() || round.decided() || GameWorldComponent.KEY.get(world).getGameStatus()
                != GameWorldComponent.GameStatus.ACTIVE) {
            return false;
        }
        finish(world, round, RainVillageSide.OPERATORS);
        return true;
    }

    /**
     * The members of {@code side} who are online in {@code world}, playing and alive.
     * {@code side} 阵营中在 {@code world} 内在线、在局且存活的成员数。
     */
    public static int alive(ServerWorld world, RainVillageRoundComponent round, RainVillageSide side) {
        int alive = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (round.sideOf(player) == side && GameFunctions.isPlayerPlayingAndAlive(player)) {
                alive++;
            }
        }
        return alive;
    }

    /**
     * Ends the round with {@code winner} as the winning side, announced to everyone in chat and as a title. Whoever
     * waits to come back as a Vengeful Spirit becomes one first, so a killed Operator wins or loses with the souls.
     * 以 {@code winner} 为获胜阵营结束对局，并在聊天栏与标题中向所有人公告。等待以怨灵归来的人会先成为怨灵，因此被杀的干员与怨魂
     * 同胜同败。
     */
    private static void finish(ServerWorld world, RainVillageRoundComponent round, RainVillageSide winner) {
        round.markDecided();
        RainVillageRevivalService.settleWaiting(world, round);
        List<UUID> winners = new ArrayList<>();
        round.sides().forEach((uuid, side) -> {
            if (side == winner) {
                winners.add(uuid);
            }
        });
        // The collection overload: the WinStatus one is rewritten for the murder mode's factions.
        // 使用集合重载：WinStatus 重载会被谋杀模式的阵营逻辑改写。
        GameRoundEndComponent.KEY.get(world.getScoreboard()).setRoundEndData(world, winners);
        Text result = Text.translatable("message.sparkdlc.rain_village.win", sideName(winner))
                .formatted(Formatting.GOLD);
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.sendMessage(result, false);
            title(player, result, Text.empty());
        }
        GameFunctions.stopGame(world);
    }

    // Registered after the team fight's listener, so after the tablet grant too: the kit goes on top of what every
    // real role gets. Of the team fight's start only the loadout applies here: no shop (closeOperatorShop), no
    // issued-armor record.
    // 注册在团队战的监听器之后，因而也在发放平板之后：装备是在每个真实身份都会获得的物品之上发放的。团队战的开局在这里只有配装
    // 适用：没有商店（closeOperatorShop）、不记录已发放的护甲套。
    private static void handOutKits(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        if (!isRainVillage(game)) {
            // A game of another mode has just started here, so whatever round this world still holds is stale: the
            // sides of a round that was saved with the world (a map copy made from a world in the middle of a round)
            // and never ended. Left alone it would go on deciding friendly fire and the body-health pool among its
            // former members for the whole game. A no-op when there is none.
            // 这里刚开始了另一个模式的游戏，因此这个世界里还留着的对局必然是过期的：随世界存盘（由一个对局中途的世界复制出的
            // 地图副本）却从未结束的对局所留下的阵营。放着不管的话，它会在整局游戏里继续决定其旧成员之间的友伤与部位血量池。
            // 没有这样的对局时什么也不做。
            round.clear();
            return;
        }
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(serverWorld.getServer()).armorSets();
        GunCatalog catalog = TeamFightLoadouts.catalog();
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (!round.isMember(player)) {
                continue;
            }
            WitchPlayerComponent.KEY.get(player).setMana(RainVillageRules.START_MANA);
            if (round.sideOf(player) != RainVillageSide.OPERATORS) {
                // The Sack Ghost's own start, a later phase of this event, sets its coins.
                // 布袋鬼的金币由它自己的开局（本事件更晚的阶段）设定。
                PlayerShopComponent.KEY.get(player).setBalance(RainVillageRules.SPIRIT_COINS);
                continue;
            }
            PlayerShopComponent.KEY.get(player).setBalance(RainVillageRules.OPERATOR_COINS);
            // Wathe's letter and room key belong to the murder story and would only take an Operator's hotbar slots,
            // as in the team fight. / Wathe 的信件与房间钥匙属于谋杀剧情，与团队战一样，在这里只会占用干员的快捷栏位。
            player.getInventory().remove(stack -> stack.isOf(WatheItems.LETTER) || stack.isOf(WatheItems.KEY), -1,
                    player.playerScreenHandler.getCraftingInput());
            Loadout loadout = TeamFightLoadouts.orDefault(
                    TeamFightLoadoutComponent.KEY.get(player).loadout(), catalog, armorSets);
            TeamFightKit.give(player, loadout, armorSets);
        }
    }

    // Wathe has reset every player by now, which ended the Operators' part maxima (ResetPlayer); what is left is the
    // round itself, and with it the pool coverage and friendly fire, and then the switch the round may owe. Fired
    // for the end of every mode's game: only the end of a round of this mode pays at once, anything else is left to
    // the periodic check, which knows about a round ticking elsewhere.
    // 此时 Wathe 已重置所有玩家，干员的部位上限随之结束（ResetPlayer）；剩下的只有对局本身，以及随它而来的血量池覆盖与友伤规则，
    // 然后是对局可能欠着的开关。每个模式的游戏结束时都会触发：只有本模式对局的结束才会立即归还，其余情况留给周期检查处理，
    // 后者知道别处是否还有对局在 tick。
    private static void afterRound(World world, GameWorldComponent game) {
        if (world instanceof ServerWorld serverWorld) {
            RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
            boolean ended = round.active();
            round.clear();
            if (ended) {
                // The ticks of this very round are the newest stamp: it must not hold the switch for the grace.
                // 最新的时间戳正是这一局自己的 tick：不能让它在宽限期内继续占着开关。
                releaseBodyHealth(serverWorld.getServer(), false, 0);
            }
        }
    }

    // ---- the body-health switch ----

    // The mode needs the whole body-health system, so a round requires the server-wide switch: a switch that is off
    // is turned on, and the component remembers that a round did it. Called at the start and on every tick of a
    // running round: whatever turned the switch off in between (an administrator's command, a team fight in another
    // world ending and taking back the switch it had turned on) is undone, and the switch is owed from then on. Each
    // call also stamps the server tick, which is how the periodic check knows a round is being played.
    // 本模式需要整套部位血量系统，因此对局会要求开启全服开关：关着的开关会被打开，并由组件记下这是对局所为。在开局以及进行中
    // 对局的每个 tick 调用：期间无论是谁关掉了开关（管理员的命令、另一个世界的团队战结束并收回它打开的开关），都会被撤销，开关从
    // 此成为欠账。每次调用还会记下服务端 tick，周期检查据此得知有对局正在进行。
    private static void requireBodyHealth(MinecraftServer server) {
        lastRoundTick = server.getTicks();
        HealthModeComponent.KEY.get(server.getScoreboard()).requireForRound();
    }

    // Every server tick. A debt that is never paid by the end of a round is paid here: after a crash the saved
    // switch still carries it and no round is there any more; a start that was aborted and a world that was thrown
    // away never fire ON_FINISH_FINALIZE. Package-private with the tick as a parameter for the game test, which
    // cannot wait out the grace inside one server tick.
    // 每个服务端 tick 调用。没能在对局结束时归还的欠账在这里归还：崩溃之后，已保存的开关仍带着这笔账，而对局已不存在；被中止
    // 的开局与被丢弃的世界都不会触发 ON_FINISH_FINALIZE。包内可见并以 tick 为参数，供游戏测试使用——测试无法在同一个服务端
    // tick 内等过宽限期。
    static void reconcileBodyHealth(MinecraftServer server, int tick) {
        if (HealthModeComponent.KEY.get(server.getScoreboard()).isForcedByRound()) {
            releaseBodyHealth(server, true, tick);
        }
    }

    // Pays the debt of the switch once no Rain-Prayer Village round needs it any more. A round needs it while it is
    // active in one of the server's worlds; for the periodic check (`grace`) also while a round has ticked within
    // RELEASE_GRACE_TICKS before `tick`, which covers a round in a world the server does not list. When nothing
    // needs it: a team fight round still running takes the debt into its own saved flag
    // (TeamFightSettingsComponent#healthModeForced, which its own end reads and turns the switch off by), otherwise
    // the switch is turned off. An explicit setting has no debt, so it is never touched here.
    // 一旦没有任何祈雨村对局还需要开关，就归还这笔欠账。对局在服务器的某个世界里处于进行中时需要它；对周期检查（`grace`）而言，
    // 在 `tick` 之前 RELEASE_GRACE_TICKS 内有对局 tick 过也算需要，这兜住了位于服务器未列出的世界中的对局。没有任何对局需要时：
    // 若仍有团队战对局在进行，就把这笔账记进它自己已保存的标记（TeamFightSettingsComponent#healthModeForced，它自己的结束流程
    // 会读取并据此关掉开关），否则关掉开关。明确的设定没有欠账，因此这里永远不会动它。
    private static void releaseBodyHealth(MinecraftServer server, boolean grace, int tick) {
        HealthModeComponent health = HealthModeComponent.KEY.get(server.getScoreboard());
        if (!health.isForcedByRound()) {
            return;
        }
        if (grace && lastRoundTick != NO_ROUND_TICK && tick >= lastRoundTick
                && tick - lastRoundTick <= RELEASE_GRACE_TICKS) {
            return;
        }
        boolean teamFight = false;
        for (ServerWorld world : server.getWorlds()) {
            if (RainVillageRoundComponent.KEY.get(world).active()) {
                return;
            }
            teamFight |= TeamFightRoundComponent.KEY.get(world).active();
        }
        if (teamFight) {
            TeamFightSettingsComponent.get(server).setHealthModeForced(true);
            health.forgetRoundDebt();
            return;
        }
        health.releaseFromRound();
    }

    // ---- rules other features ask ----

    // A member of a running round is on the body-health pool, whatever the server-wide switch says: the round keeps
    // the switch on (requireBodyHealth), and this rule covers the moment in between should something turn it off.
    // 进行中对局的成员使用部位血量池，与全服开关无关：对局会让开关保持开启（requireBodyHealth），这条规则则兜住开关万一被关掉
    // 的那一刻。
    private static boolean onBodyPool(PlayerEntity player) {
        return RainVillageRoundComponent.KEY.get(player.getWorld()).isMember(player);
    }

    // The team fight's shop answers the Operator role in any mode, so an Operator of this mode would be offered it,
    // with an armor refill that can never work here (no armor set is recorded as issued). The village's merchants
    // sell instead: for an Operator who is a member of a running round the entries are emptied. Every other role's
    // shop (the Sack Ghost's) and an Operator outside this mode's rounds are left alone.
    // 团队战的商店在任何模式下都按干员身份作答，因此本模式的干员也会看到它，其中的护甲补充在这里永远无法生效（没有已发放护甲套
    // 的记录）。这里改由村中的商人出售：对进行中对局里身为干员的成员，条目会被清空。其他身份的商店（布袋鬼的）以及本模式对局之外的
    // 干员都不受影响。
    private static void closeOperatorShop(PlayerEntity player, BuildShopEntries.ShopContext context) {
        World world = player.getWorld();
        if (RainVillageRoundComponent.KEY.get(world).isMember(player)
                && GameWorldComponent.KEY.get(world).isRole(player, OperatorRole.ROLE)) {
            context.clearEntries();
        }
    }

    // Deny wins among the policies; this one only ever denies between two members: of the same side always, of either
    // side on the surface.
    // 各策略中“拒绝”优先；本策略只会在两名成员之间拒绝：同一阵营始终拒绝，表世界里则不分阵营。
    private static boolean canAffect(PlayerEntity actor, PlayerEntity target, Identifier actionId,
                                     GameWorldComponent game) {
        if (actor == target) {
            return true;
        }
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(target.getWorld());
        return !round.sameSide(actor, target)
                && !(round.onSurface() && round.isMember(actor) && round.isMember(target));
    }

    // Runs on every client several times per visible entity per frame, and on the entity-culling thread: one map
    // lookup for anybody outside a round, no allocation but the result.
    // 在每个客户端上对每个可见实体每帧运行数次，也会在实体剔除线程上运行：对局之外的人只做一次映射查找，除结果外不做任何分配。
    private static FactionInstinctPolicy.@Nullable InstinctResult instinctHighlight(
            PlayerEntity viewer, Entity target, GameWorldComponent game) {
        if (!(target instanceof PlayerEntity other) || other == viewer) {
            return null;
        }
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(viewer.getWorld());
        RainVillageSide side = round.sideOf(viewer);
        if (side == null || side != round.sideOf(other) || GameFunctions.isPlayerSpectatingOrCreative(other)) {
            return null;
        }
        return side == RainVillageSide.OPERATORS ? OPERATOR_OUTLINE : SOUL_OUTLINE;
    }

    // ---- messages ----

    /** The name of a side in its colour. / 以阵营颜色显示的阵营名称。 */
    public static Text sideName(RainVillageSide side) {
        return Text.translatable(side.nameKey()).withColor(side.color());
    }

    private static Text roleName(Role role) {
        return Text.translatable(RoleDisplayTextRules.roleTranslationKey(role)).withColor(role.color());
    }

    /** Tells a player the side and the role just dealt. / 告知玩家刚分配到的阵营与身份。 */
    static void announce(ServerPlayerEntity player, RainVillageSide side, Role role) {
        Text sideText = sideName(side);
        Text roleText = roleName(role);
        player.sendMessage(Text.translatable("message.sparkdlc.rain_village.start", sideText, roleText), false);
        title(player, sideText, roleText);
    }

    static void title(ServerPlayerEntity player, Text title, Text subtitle) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 60, 20));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }
}
