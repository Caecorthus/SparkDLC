package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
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
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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
 * The Rain-Prayer Village mode, {@code sparkdlc:rain_village} (祈雨村, owner 2026-12-13): two sides, the Operators
 * (干员) and the Vengeful Souls (怨魂), with the body-health system on for everyone in the round. For now it is the
 * registration and a round that starts, deals sides and roles, and ends; the owner adds the mode's mechanics later.
 * What a round is:
 * <ul>
 *     <li><b>Start</b> ({@link #begin}, inside Wathe's {@code initializeGame}): players are shuffled;
 *     {@link RainVillageRules#soulCount} of them are Vengeful Souls (the map's count,
 *     {@code /sparkdlc rainVillage souls}, else one in four), everyone else is an Operator. Exactly one soul is the
 *     Sack Ghost ({@code role.killer.sackghost}, with everything that role does in any round), every other soul is a
 *     Vengeful Spirit ({@link VengefulSpiritRole}); an Operator is the team fight's {@link OperatorRole} with the
 *     Operator's part maxima ({@link TeamFightSettingsComponent#partMax}).</li>
 *     <li><b>Body health</b> (owner: "必须开启血量系统"): the whole system is on for as long as a round runs. The
 *     round turns the server-wide switch ({@code HealthModeComponent}) on, as the team fight does, because the part
 *     hit boxes, the medical items, the tablet's medical shop and the health-mode halves of a few traits read that
 *     switch; it is checked again every tick, so nothing (a command, a team fight ending in another world) turns it
 *     off under a running round. A round that had to turn it on remembers that
 *     ({@link RainVillageRoundComponent#healthModeForced}) and turns it back off when it ends, unless another round
 *     that needs it is still running, which then inherits the debt. One {@code BodyPoolCoverage} rule also keeps
 *     every member on the pool whatever the switch says. An Operator's maxima end with Wathe's
 *     {@code ResetPlayer}.</li>
 *     <li><b>Kit</b> ({@code ON_FINISH_INITIALIZE}, after Wathe's shops and letters and after the tablet): an
 *     Operator loses Wathe's letter and room key and gets the saved team fight loadout ({@link TeamFightKit}). A
 *     soul has what its role's own services give.</li>
 *     <li><b>Friendly fire off</b>: two members of the same side cannot affect each other (one
 *     {@code PlayerAffectPolicy}, which every guarded action and every body-health hit obeys). There is no truce and
 *     no zone.</li>
 *     <li><b>Instinct</b>: the key outlines living members of the own side in the side's colour, above the team
 *     fight's policy (which skips everything for an Operator); everything else is left to the other policies.</li>
 *     <li><b>End</b> ({@link RainVillageRules#result}): a side with nobody alive loses and the other wins; nobody
 *     alive, or the time running out, is a draw. Written like the team fight's end, and the winning side is
 *     announced by this class.</li>
 * </ul>
 * 祈雨村模式 {@code sparkdlc:rain_village}（所有者 2026-12-13）：两个阵营，干员与怨魂，对局中的每个人都启用部位血量系统。目前只有
 * 注册，以及能够开始、分配阵营与身份并结束的一局；模式的机制由所有者日后添加。一局的构成：
 * <ul>
 *     <li><b>开局</b>（{@link #begin}，位于 Wathe 的 {@code initializeGame} 内）：玩家洗牌；其中
 *     {@link RainVillageRules#soulCount} 人为怨魂（取地图的设定 {@code /sparkdlc rainVillage souls}，否则每四人一名），其余
 *     都是干员。怨魂中恰好一人是布袋鬼（{@code role.killer.sackghost}，该身份在任何对局中的行为照常），其余怨魂都是怨灵
 *     （{@link VengefulSpiritRole}）；干员即团队战的 {@link OperatorRole}，并采用干员的部位上限
 *     （{@link TeamFightSettingsComponent#partMax}）。</li>
 *     <li><b>部位血量</b>（所有者：“必须开启血量系统”）：对局进行期间整套系统都开启。与团队战一样，对局会打开全服开关
 *     （{@code HealthModeComponent}），因为部位判定箱、医疗物品、平板的医疗商店以及若干词条的血量模式部分读取的都是这个开关；
 *     每 tick 都会再检查一次，因此进行中的对局不会被任何东西（命令、另一个世界里结束的团队战）关掉血量系统。由本局打开开关时会
 *     记下这一点（{@link RainVillageRoundComponent#healthModeForced}），对局结束时把它关回去；若此时还有别的需要它的对局在
 *     进行，这笔账就转给那一局。另有一条 {@code BodyPoolCoverage} 规则，让每名成员无论开关如何都使用血量池。干员的上限随
 *     Wathe 的 {@code ResetPlayer} 结束。</li>
 *     <li><b>装备</b>（{@code ON_FINISH_INITIALIZE}，在 Wathe 的商店与信件之后，也在平板之后）：干员失去 Wathe 的信件与房间
 *     钥匙，并获得已保存的团队战配装（{@link TeamFightKit}）。怨魂拥有其身份自身服务发放的东西。</li>
 *     <li><b>关闭友伤</b>：同一阵营的两名成员无法互相影响（一条 {@code PlayerAffectPolicy}，所有受守卫的动作和每一次部位伤害都
 *     遵守它）。没有非交战时间，也没有缩圈。</li>
 *     <li><b>本能</b>：按键以阵营颜色勾勒己方存活的成员，优先级高于团队战的策略（后者对干员跳过一切）；其余一概交给其他策略。</li>
 *     <li><b>结束</b>（{@link RainVillageRules#result}）：无人存活的阵营落败、另一方获胜；双方都无人存活或时间耗尽为平局。写法与
 *     团队战的结束相同，获胜阵营由本类公告。</li>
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

    private static GameMode mode;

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
        // The round is saved with the world like Wathe's game; one whose game is gone after a restart is dropped,
        // so its sides do not go on deciding who may hurt whom, and who is on the body-health pool, in the lobby.
        // 对局与 Wathe 的游戏一样随世界存盘；重启后游戏已不存在的对局会被丢弃，以免它的阵营继续在大厅里决定谁能伤害谁、
        // 谁使用部位血量池。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (ServerWorld world : server.getWorlds()) {
                RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
                GameWorldComponent game = GameWorldComponent.KEY.get(world);
                if (round.active() && (!isRainVillage(game)
                        || game.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE)) {
                    round.clear();
                }
                // Also for a round that was already gone when the server stopped before giving the switch back.
                // 也处理这种情况：对局已经不在，但服务器在归还开关之前就停了。
                if (!round.active()) {
                    releaseBodyHealth(world, round);
                }
            }
        });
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
        RainVillageRoundComponent started = RainVillageRoundComponent.KEY.get(world);
        started.begin(assigned);
        requireBodyHealth(world, started);

        // As Wathe's murder mode does: every role is stored before the first assignment is announced, so a listener
        // that looks at the other players sees the final roles. addRole stores the role without telling anybody; the
        // event is what the rest of the mod listens to (the Sack Ghost's reset and Wathe's own killer start).
        // 与 Wathe 的谋杀模式相同：先存好所有身份，再通知第一个分配，这样查看其他玩家的监听器看到的就是最终身份。addRole 只存储
        // 身份而不通知任何人；模组其余部分监听的是这个事件（布袋鬼的重置与 Wathe 自身的杀手开局）。
        for (ServerPlayerEntity player : order) {
            game.addRole(player, roles.get(player.getUuid()));
        }
        int[] operatorMax = TeamFightSettingsComponent.get(world.getServer()).partMax();
        for (ServerPlayerEntity player : order) {
            Role role = roles.get(player.getUuid());
            RoleAssigned.EVENT.invoker().assignRole(player, role);
            // Souls keep the default maxima. / 怨魂保持默认上限。
            if (assigned.get(player.getUuid()) == RainVillageSide.OPERATORS) {
                BodyHealthComponent.KEY.get(player).setBaseMaxHealth(operatorMax);
            }
        }

        for (ServerPlayerEntity player : order) {
            Text side = sideName(assigned.get(player.getUuid()));
            Text role = roleName(roles.get(player.getUuid()));
            player.sendMessage(Text.translatable("message.sparkdlc.rain_village.start", side, role), false);
            title(player, side, role);
        }
    }

    static void tick(ServerWorld world, GameWorldComponent game) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        if (round.active()) {
            // One boolean read while it is on. / 开关开着时只读一个布尔值。
            requireBodyHealth(world, round);
        }
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        if (!round.active() || round.decided()) {
            return;
        }
        // Wathe does not end a mode when its clock runs out; the mode asks the clock, as the team fight does.
        // Wathe 不会在时钟耗尽时替模式结束对局；与团队战一样，由模式自己询问时钟。
        RainVillageRules.Result result = RainVillageRules.result(
                alive(world, round, RainVillageSide.OPERATORS),
                alive(world, round, RainVillageSide.VENGEFUL_SOULS),
                !GameTimeComponent.KEY.get(world).hasTime());
        if (result.decided()) {
            finish(world, round, result.winner());
        }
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
     * Ends the round: {@code winner} is the winning side, or null for a draw. The result is announced to everyone
     * in chat and as a title.
     * 结束对局：{@code winner} 为获胜阵营，null 为平局。结果会在聊天栏并以标题向所有人公告。
     */
    static void finish(ServerWorld world, RainVillageRoundComponent round, @Nullable RainVillageSide winner) {
        round.markDecided();
        List<UUID> winners = new ArrayList<>();
        if (winner != null) {
            round.sides().forEach((uuid, side) -> {
                if (side == winner) {
                    winners.add(uuid);
                }
            });
        }
        // The collection overload: the WinStatus one is rewritten for the murder mode's factions. With no winner
        // Wathe's end title stays empty and only the announcement below is shown.
        // 使用集合重载：WinStatus 重载会被谋杀模式的阵营逻辑改写。没有胜者时 Wathe 的结算标题留空，只显示下面的公告。
        GameRoundEndComponent.KEY.get(world.getScoreboard()).setRoundEndData(world, winners);
        Text result = winner != null
                ? Text.translatable("message.sparkdlc.rain_village.win", sideName(winner)).formatted(Formatting.GOLD)
                : Text.translatable("message.sparkdlc.rain_village.draw").formatted(Formatting.GRAY);
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.sendMessage(result, false);
            title(player, result, Text.empty());
        }
        GameFunctions.stopGame(world);
    }

    // Registered after the team fight's listener, so after the tablet grant too: the kit goes on top of what every
    // real role gets. Nothing else of the team fight's start applies here: no coins, no shop change, no issued-armor
    // record.
    // 注册在团队战的监听器之后，因而也在发放平板之后：装备是在每个真实身份都会获得的物品之上发放的。团队战开局的其他内容在这里
    // 都不适用：不发金币、不改商店、不记录已发放的护甲套。
    private static void handOutKits(World world, GameWorldComponent game) {
        if (!(world instanceof ServerWorld serverWorld) || !isRainVillage(game)) {
            return;
        }
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(serverWorld.getServer()).armorSets();
        GunCatalog catalog = TeamFightLoadouts.catalog();
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (round.sideOf(player) != RainVillageSide.OPERATORS) {
                continue;
            }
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
    // round itself, and with it the pool coverage and friendly fire.
    // 此时 Wathe 已重置所有玩家，干员的部位上限随之结束（ResetPlayer）；剩下的只有对局本身，以及随它而来的血量池覆盖与友伤规则。
    private static void afterRound(World world, GameWorldComponent game) {
        if (world instanceof ServerWorld serverWorld) {
            RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
            round.clear();
            releaseBodyHealth(serverWorld, round);
        }
    }

    // ---- the body-health switch ----

    // The mode needs the whole body-health system, so a round turns the server-wide switch on and remembers that it
    // did. Called at the start and on every tick of a running round: whatever turned the switch off in between (an
    // administrator's command, a team fight in another world ending and taking back the switch it had turned on) is
    // undone, and the round that did so now owes turning it back off.
    // 本模式需要整套部位血量系统，因此对局会打开全服开关，并记下是自己打开的。在开局以及进行中对局的每个 tick 调用：期间无论是谁
    // 关掉了开关（管理员的命令、另一个世界的团队战结束并收回它打开的开关），都会被撤销，而撤销它的这一局从此负责把开关关回去。
    private static void requireBodyHealth(ServerWorld world, RainVillageRoundComponent round) {
        HealthModeComponent health = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
        if (!health.isEnabled()) {
            health.setEnabled(true);
            round.setHealthModeForced(true);
        }
    }

    // Gives the switch back after the round of `world` is over: off again when this round had turned it on, unless
    // another round that needs it still runs. Another Rain-Prayer Village round inherits the debt in its own
    // component, a team fight round in the team fight's saved flag (TeamFightSettingsComponent#healthModeForced,
    // which its own end reads); either way the switch is turned off by whichever round ends last.
    // 在 `world` 的对局结束后归还开关：若开关是本局打开的，就把它关回去，除非还有别的需要它的对局在进行。另一局祈雨村把这笔账
    // 记进它自己的组件，团队战对局则记进团队战已保存的标记（TeamFightSettingsComponent#healthModeForced，它自己的结束流程会读
    // 取）；无论哪种情况，开关都由最后结束的那一局关闭。
    private static void releaseBodyHealth(ServerWorld world, RainVillageRoundComponent round) {
        if (!round.healthModeForced()) {
            return;
        }
        round.setHealthModeForced(false);
        MinecraftServer server = world.getServer();
        boolean teamFight = false;
        for (ServerWorld other : server.getWorlds()) {
            RainVillageRoundComponent running = RainVillageRoundComponent.KEY.get(other);
            if (running != round && running.active()) {
                running.setHealthModeForced(true);
                return;
            }
            teamFight |= TeamFightRoundComponent.KEY.get(other).active();
        }
        if (teamFight) {
            TeamFightSettingsComponent.get(server).setHealthModeForced(true);
            return;
        }
        HealthModeComponent.KEY.get(server.getScoreboard()).setEnabled(false);
    }

    // ---- rules other features ask ----

    // A member of a running round is on the body-health pool, whatever the server-wide switch says: the round keeps
    // the switch on (requireBodyHealth), and this rule covers the moment in between should something turn it off.
    // 进行中对局的成员使用部位血量池，与全服开关无关：对局会让开关保持开启（requireBodyHealth），这条规则则兜住开关万一被关掉
    // 的那一刻。
    private static boolean onBodyPool(PlayerEntity player) {
        return RainVillageRoundComponent.KEY.get(player.getWorld()).isMember(player);
    }

    // Deny wins among the policies; this one only ever denies two members of the same side.
    // 各策略中“拒绝”优先；本策略只会拒绝同一阵营的两名成员。
    private static boolean canAffect(PlayerEntity actor, PlayerEntity target, Identifier actionId,
                                     GameWorldComponent game) {
        return actor == target || !RainVillageRoundComponent.KEY.get(target.getWorld()).sameSide(actor, target);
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

    private static void title(ServerPlayerEntity player, Text title, Text subtitle) {
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 60, 20));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(subtitle));
        player.networkHandler.sendPacket(new TitleS2CPacket(title));
    }
}
