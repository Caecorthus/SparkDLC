package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.role.DioJotaroPairingRules;
import dev.caecorthus.sparkdlc.role.DioJotaroPairingRules.PairingAction;
import dev.caecorthus.sparkdlc.role.DioJotaroPairingService;
import dev.caecorthus.sparkdlc.role.civilian.judge.PoliceSlotAssignmentService;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceRoleCategory;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Dio + Jotaro deal (owner 2026-12-09, {@code role.DioJotaroPairingService}): a dealt Dio brings exactly one
 * Jotaro on a seat that is no killer's, and takes one killer slot like any special killer; with no seat left, or with
 * Jotaro switched off, a forced Dio falls back to the plain killer; Jotaro is never drawn without a Dio; and both
 * roles carry the profile the design gives them.
 *
 * <p>Every draw is Wathe's real one ({@code MurderGameMode.assignRolesAndGetKillerCount} with every SparkDLC hook on
 * it), dealt to fake players standing inside the test structure. Everything the draw touches on the shared game test
 * server (role map, profiles, forced roles, role history, role switches, the trait roll chance) is put back at the
 * end; each test runs within one server task.</p>
 *
 * 迪奥 + 承太郎的发牌（所有者 2026-12-09，{@code role.DioJotaroPairingService}）：发出迪奥时恰好带出一名承太郎，其座位不属于
 * 杀手；迪奥与其他特殊杀手一样只占一个杀手位；没有空座位或承太郎被关闭时，被强制指定的迪奥退回普通杀手；没有迪奥时永远抽不到
 * 承太郎；两个职业的属性与设计一致。
 *
 * <p>每次抽取都是 Wathe 的真实发牌（{@code MurderGameMode.assignRolesAndGetKillerCount} 及其上的全部 SparkDLC 钩子），发给
 * 站在测试结构内的假玩家。抽取在共享游戏测试服务器上触及的一切（身份表、档案、强制身份、身份历史、职业开关、词条抽取概率）都会在
 * 结束时恢复；每个测试在一个服务器任务内完成。</p>
 */
public final class DioJotaroPairingGameTest implements FabricGameTest {

    // ---- Profile and pure rules / 属性与纯规则 ----

    /**
     * Dio is a killer with fake mood, unlimited sprint and the clock, in one killer slot; Jotaro is an innocent of the
     * police side that no draw of its own can deal, without the gun police traits; neither is a cop-slot variant.
     * 迪奥是伪装情绪、无限冲刺、可见时间的杀手，占一个杀手位；承太郎是警察一侧的好人，任何单独的抽取都发不到他，也没有枪械警类
     * 天赋；两者都不是警位变体。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePairHasItsProfile(TestContext test) {
        Role dio = SparkDlcRoles.dio();
        Role jotaro = SparkDlcRoles.jotaro();
        require(dio.identifier().equals(Identifier.of("sparkdlc", "dio"))
                && jotaro.identifier().equals(Identifier.of("sparkdlc", "jotaro")), "the ids are sparkdlc:dio / jotaro");
        require(dio.color() == 0xFFD700 && jotaro.color() == 0xFFFF00, "StarRailExpress's colours: "
                + Integer.toHexString(dio.color()) + " " + Integer.toHexString(jotaro.color()));
        require(dio.getFaction() == Faction.KILLER && dio.canUseKiller() && !dio.isInnocent()
                        && dio.getMoodType() == Role.MoodType.FAKE && dio.getMaxSprintTime() == -1 && dio.canSeeTime(),
                "Dio is a killer with fake mood, unlimited sprint and the clock");
        require(Math.max(1, dio.getSlotCost()) == 1 && Math.max(1, dio.getSpawnGroupSize()) == 1,
                "Dio takes one killer slot and is dealt alone: " + dio.getSlotCost() + " " + dio.getSpawnGroupSize());
        require(jotaro.getFaction() == Faction.CIVILIAN && jotaro.isInnocent() && !jotaro.canUseKiller()
                        && jotaro.getMoodType() == Role.MoodType.REAL,
                "Jotaro is an innocent civilian with real mood");
        require(FactionIds.KILLER.equals(SparkFactionApi.resolveBaseFaction(dio))
                && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(jotaro)), "the base factions");
        require(PoliceRoles.contains(jotaro) && PoliceRoleCategory.isPolice(jotaro), "Jotaro is of the police side");
        require(!PoliceRoleCategory.canReceiveGunPoliceTraits(jotaro) && !PoliceRoleCategory.canReceiveNikoTrait(jotaro),
                "Jotaro starts without a gun and rolls none of the four gun police traits");
        require(PoliceRoleCategory.canReceiveGunPoliceTraits(SparkDlcRoles.maidSakuya()),
                "the Maid Sakuya keeps them");
        require(!PoliceSlotAssignmentService.isVariant(jotaro) && !PoliceSlotAssignmentService.isVariant(dio),
                "neither is dealt through a cop slot");
        require(!PoliceRoles.contains(dio), "Dio is no police role");
        require(DioJotaroPairingService.bringsPartnerAtDeal(dio) && !DioJotaroPairingService.bringsPartnerAtDeal(jotaro)
                        && !DioJotaroPairingService.bringsPartnerAtDeal(SparkDlcRoles.hunter())
                        && !DioJotaroPairingService.bringsPartnerAtDeal(WatheRoles.KILLER)
                        && !DioJotaroPairingService.bringsPartnerAtDeal(null),
                "only Dio brings his partner at the deal");
        require(WatheRoles.ROLES.contains(jotaro) && WatheRoles.ROLES.contains(dio)
                        && !WatheRoles.SPECIAL_ROLES.contains(jotaro) && !WatheRoles.SPECIAL_ROLES.contains(dio),
                "both are registered, ordinary Wathe roles");
        test.complete();
    }

    /** The pure verdicts of the pairing. / 配对的纯判定。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePairingRulesDecideEachCase(TestContext test) {
        require(DioJotaroPairingRules.canRandomDioAppear(true, 2) && DioJotaroPairingRules.canRandomDioAppear(true, 40),
                "Dio can be drawn at every player count that leaves a seat for Jotaro");
        require(!DioJotaroPairingRules.canRandomDioAppear(true, 1) && !DioJotaroPairingRules.canRandomDioAppear(false, 12),
                "but not alone, and not while Jotaro is switched off");
        require(DioJotaroPairingRules.pairingAction(0, 0, 10, true) == PairingAction.NONE, "no Dio: nothing");
        require(DioJotaroPairingRules.pairingAction(0, 1, 10, true) == PairingAction.NONE,
                "a forced Jotaro without a Dio is left as forced");
        require(DioJotaroPairingRules.pairingAction(1, 1, 10, true) == PairingAction.NONE, "a whole pair: nothing");
        require(DioJotaroPairingRules.pairingAction(1, 0, 1, true) == PairingAction.ASSIGN_JOTARO,
                "a Dio and a free seat: Jotaro");
        require(DioJotaroPairingRules.pairingAction(2, 0, 5, true) == PairingAction.ASSIGN_JOTARO,
                "two forced Dios still bring one Jotaro");
        require(DioJotaroPairingRules.pairingAction(1, 0, 0, true) == PairingAction.DEMOTE_DIOS,
                "no free seat: the plain killer");
        require(DioJotaroPairingRules.pairingAction(1, 0, 5, false) == PairingAction.DEMOTE_DIOS,
                "Jotaro switched off: the plain killer");
        test.complete();
    }

    // ---- The real draw / 真实发牌 ----

    /**
     * With Dio the only special killer left switched on, every draw deals him once, exactly one Jotaro beside him on
     * an innocent seat, and as many killers as the same table gets without him.
     * 只开启迪奥这一个特殊杀手时，每次抽取都发出一名迪奥，旁边恰好一名承太郎（坐在好人座位上），杀手人数与关闭迪奥时同一桌的
     * 杀手人数相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDealtDioBringsExactlyOneJotaroAndTakesOneKillerSlot(TestContext test) {
        try (Table table = new Table(test)) {
            Role dio = SparkDlcRoles.dio();
            Role jotaro = SparkDlcRoles.jotaro();
            List<ServerPlayerEntity> players = table.add(12);

            table.onlySpecialKiller(null);
            table.game.setRoleEnabled(jotaro, true);
            table.draw(players);
            int killersWithoutDio = table.count(players, Faction.KILLER);
            require(killersWithoutDio >= 1, "a table of twelve has a killer: " + table.describe(players));
            require(table.count(players, dio) == 0 && table.count(players, jotaro) == 0,
                    "Dio switched off: neither is dealt: " + table.describe(players));

            table.onlySpecialKiller(dio);
            require(dio.shouldAppear(table.context(players)), "Dio can appear at twelve players with Jotaro enabled");
            for (int run = 0; run < 8; run++) {
                table.draw(players);
                String dealt = "run " + run + ": " + table.describe(players);
                require(table.count(players, dio) == 1, "the only special killer is dealt once, " + dealt);
                require(table.count(players, jotaro) == 1, "a dealt Dio brings exactly one Jotaro, " + dealt);
                ServerPlayerEntity jotaroSeat = table.holder(players, jotaro);
                ServerPlayerEntity dioSeat = table.holder(players, dio);
                require(jotaroSeat != dioSeat && !table.game.getRole(jotaroSeat).canUseKiller()
                                && table.game.getRole(jotaroSeat).isInnocent()
                                && !table.game.canUseKillerFeatures(jotaroSeat),
                        "Jotaro sits on a seat that is no killer's, " + dealt);
                require(table.count(players, Faction.KILLER) == killersWithoutDio,
                        "the killer count is what it is without Dio (" + killersWithoutDio + "), " + dealt);
                for (ServerPlayerEntity player : players) {
                    Role role = table.game.getRole(player);
                    require(role != null && role != WatheRoles.NO_ROLE, "everyone is seated, " + dealt);
                }
            }
        }
        test.complete();
    }

    /**
     * A forced Dio gets his Jotaro from the free seats; with every other seat forced, or with Jotaro switched off, he
     * is the plain killer instead and no Jotaro exists. A switched-off Jotaro also keeps Dio out of the random pool.
     * 被强制指定的迪奥从空座位中得到承太郎；其余座位全被强制占用，或承太郎被关闭时，他改为普通杀手，且不存在承太郎。承太郎被关闭时
     * 迪奥也不会进入随机抽取池。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withoutAFreeSeatDioIsThePlainKiller(TestContext test) {
        try (Table table = new Table(test)) {
            Role dio = SparkDlcRoles.dio();
            Role jotaro = SparkDlcRoles.jotaro();
            List<ServerPlayerEntity> players = table.add(6);
            ServerPlayerEntity forced = players.get(0);
            table.onlySpecialKiller(dio);
            table.game.setRoleEnabled(jotaro, true);

            // A forced Dio with free seats. / 被强制指定的迪奥，有空座位。
            table.selector.addForcedRole(dio, forced.getUuid());
            table.draw(players);
            require(table.game.getRole(forced) == dio && table.count(players, dio) == 1
                            && table.count(players, jotaro) == 1,
                    "a forced Dio keeps the role and brings one Jotaro: " + table.describe(players));

            // Every other seat forced too: no seat for Jotaro. / 其余座位也全被强制占用：没有承太郎的座位。
            table.selector.addForcedRole(dio, forced.getUuid());
            for (ServerPlayerEntity other : players.subList(1, players.size())) {
                table.selector.addForcedRole(WatheRoles.CIVILIAN, other.getUuid());
            }
            table.draw(players);
            require(table.game.getRole(forced) == WatheRoles.KILLER, "with no free seat Dio is the plain killer: "
                    + table.describe(players));
            require(table.count(players, dio) == 0 && table.count(players, jotaro) == 0,
                    "and neither half of the pair is left: " + table.describe(players));
            require(table.count(players, Faction.KILLER) == 1, "the killer seat is still a killer's");

            // Jotaro switched off. / 承太郎被关闭。
            table.game.setRoleEnabled(jotaro, false);
            require(!dio.shouldAppear(table.context(players)), "Dio is not drawn while Jotaro is switched off");
            table.selector.addForcedRole(dio, forced.getUuid());
            table.draw(players);
            require(table.game.getRole(forced) == WatheRoles.KILLER && table.count(players, jotaro) == 0
                            && table.count(players, dio) == 0,
                    "a forced Dio without an enabled Jotaro is the plain killer: " + table.describe(players));
            for (int run = 0; run < 4; run++) {
                table.draw(players);
                require(table.count(players, dio) == 0 && table.count(players, jotaro) == 0,
                        "no random Dio and no Jotaro while Jotaro is switched off: " + table.describe(players));
            }
        }
        test.complete();
    }

    /**
     * Jotaro is never drawn on his own: his appearance condition is false, a table without Dio never has him, and in
     * ordinary draws with every role switched on he is there exactly when Dio is. Only an admin's forced role seats
     * him alone, and then the pairing adds no second one.
     * 承太郎从不单独抽到：他的出现条件恒为 false，没有迪奥的牌桌上永远没有他；开启全部职业的普通抽取中，他当且仅当迪奥在场时在场。
     * 只有管理员强制指定才会让他单独入座，此时配对也不会再发第二名。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void jotaroIsNeverDrawnWithoutDio(TestContext test) {
        try (Table table = new Table(test)) {
            Role dio = SparkDlcRoles.dio();
            Role jotaro = SparkDlcRoles.jotaro();
            List<ServerPlayerEntity> players = table.add(16);
            table.game.setRoleEnabled(jotaro, true);
            require(!jotaro.shouldAppear(table.context(players)), "Jotaro's own appearance condition is false");

            // Dio switched off: no Jotaro, whatever else is dealt. / 迪奥被关闭：无论发出什么，都没有承太郎。
            table.game.setRoleEnabled(dio, false);
            for (int run = 0; run < 6; run++) {
                table.draw(players);
                require(table.count(players, dio) == 0 && table.count(players, jotaro) == 0,
                        "run " + run + ": no Dio, no Jotaro: " + table.describe(players));
            }

            // Ordinary draws, both switched on, among every other role of the table.
            // 普通抽取，两者都开启，与牌桌上的其他职业一起。
            table.game.setRoleEnabled(dio, true);
            for (int run = 0; run < 24; run++) {
                table.draw(players);
                int dios = table.count(players, dio);
                int jotaros = table.count(players, jotaro);
                require(dios <= 1, "run " + run + ": Dio is dealt at most once: " + table.describe(players));
                require(jotaros == dios, "run " + run + ": Jotaro is there exactly when Dio is: "
                        + table.describe(players));
            }

            // A forced Jotaro stays, alone or beside a forced Dio; never two. / 被强制指定的承太郎保留，无论是否有迪奥；绝不会有两名。
            table.game.setRoleEnabled(dio, false);
            table.selector.addForcedRole(jotaro, players.get(0).getUuid());
            table.draw(players);
            require(table.game.getRole(players.get(0)) == jotaro && table.count(players, jotaro) == 1
                            && table.count(players, dio) == 0,
                    "an admin's forced Jotaro is left as forced: " + table.describe(players));
            table.game.setRoleEnabled(dio, true);
            table.selector.addForcedRole(jotaro, players.get(0).getUuid());
            table.selector.addForcedRole(dio, players.get(1).getUuid());
            table.draw(players);
            require(table.game.getRole(players.get(0)) == jotaro && table.game.getRole(players.get(1)) == dio
                            && table.count(players, jotaro) == 1 && table.count(players, dio) == 1,
                    "a forced pair is whole as it is: " + table.describe(players));
        }
        test.complete();
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * A table for real draws: fake players inside the test structure, no random traits (Conscience compensation
     * would otherwise turn a civilian into one more killer), and every global the draw touches remembered so that
     * {@link #close} puts it back.
     * 真实发牌用的牌桌：测试结构内的假玩家，不抽随机词条（否则善良补偿会把一名平民变成额外的杀手），并记住抽取会触及的每个全局
     * 状态，由 {@link #close} 恢复。
     */
    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final ScoreboardRoleSelectorComponent selector;
        final RoleHistoryComponent history;
        final TraitWorldComponent traits;
        private final BlockPos anchor;
        private final GameWorldComponent.GameStatus previousStatus;
        private final Map<UUID, Role> previousRoles;
        private final Map<UUID, GameProfile> previousProfiles;
        private final Map<Role, List<UUID>> previousForced;
        private final Set<Identifier> previousDisabled;
        private final NbtCompound previousHistory = new NbtCompound();
        private final float previousTraitChance;
        private final List<ServerPlayerEntity> connected = new ArrayList<>();

        Table(TestContext test) {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
            history = RoleHistoryComponent.KEY.get(world.getScoreboard());
            traits = TraitWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            previousStatus = game.getGameStatus();
            previousRoles = new HashMap<>(game.getRoles());
            previousProfiles = new HashMap<>(game.getGameProfiles());
            previousForced = copy(selector.forcedRoles);
            previousDisabled = new HashSet<>(game.getDisabledRoles());
            history.writeToNbt(previousHistory, world.getRegistryManager());
            previousTraitChance = traits.getTraitSlotRollChance();
            traits.setTraitSlotRollChance(0.0f);
        }

        /** Fake players standing inside the 8x8 test structure. / 站在 8x8 测试结构内的假玩家。 */
        List<ServerPlayerEntity> add(int count) {
            List<ServerPlayerEntity> added = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                ServerPlayerEntity player = FakePlayer.get(world,
                        new GameProfile(UUID.randomUUID(), "dj-" + connected.size()));
                Vec3d at = Vec3d.ofBottomCenter(anchor.add(i % 4, 0, i / 4));
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
                world.onPlayerConnected(player);
                connected.add(player);
                added.add(player);
            }
            return added;
        }

        /** Switches every special killer off except {@code kept} (null: all off). / 关闭除 {@code kept} 以外的所有特殊杀手。 */
        void onlySpecialKiller(Role kept) {
            for (Role role : WatheRoles.ROLES) {
                if (role.getFaction() == Faction.KILLER && !WatheRoles.VANILLA_ROLES.contains(role)
                        && !WatheRoles.SPECIAL_ROLES.contains(role)) {
                    game.setRoleEnabled(role, role == kept);
                }
            }
        }

        /** One real draw; Wathe starts it by clearing every listed player's role. / 一次真实抽取；Wathe 先清空名单内每名玩家的身份。 */
        int draw(List<ServerPlayerEntity> players) {
            return MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(world, players, game);
        }

        RoleSelectionContext context(List<ServerPlayerEntity> players) {
            return selector.createSelectionContext(world, game, players);
        }

        int count(List<ServerPlayerEntity> players, Role role) {
            int count = 0;
            for (ServerPlayerEntity player : players) {
                if (game.getRole(player) == role) {
                    count++;
                }
            }
            return count;
        }

        int count(List<ServerPlayerEntity> players, Faction faction) {
            int count = 0;
            for (ServerPlayerEntity player : players) {
                Role role = game.getRole(player);
                if (role != null && role.getFaction() == faction) {
                    count++;
                }
            }
            return count;
        }

        ServerPlayerEntity holder(List<ServerPlayerEntity> players, Role role) {
            for (ServerPlayerEntity player : players) {
                if (game.getRole(player) == role) {
                    return player;
                }
            }
            throw new GameTestException("nobody holds " + role.identifier());
        }

        String describe(List<ServerPlayerEntity> players) {
            Map<String, Integer> dealt = new LinkedHashMap<>();
            for (ServerPlayerEntity player : players) {
                Role role = game.getRole(player);
                dealt.merge(role == null ? "nothing" : role.identifier().toString(), 1, Integer::sum);
            }
            return dealt.toString();
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : connected) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.getRoles().clear();
            game.getRoles().putAll(previousRoles);
            game.getGameProfiles().clear();
            game.getGameProfiles().putAll(previousProfiles);
            selector.forcedRoles.clear();
            selector.forcedRoles.putAll(copy(previousForced));
            history.readFromNbt(previousHistory, world.getRegistryManager());
            traits.setTraitSlotRollChance(previousTraitChance);
            for (Role role : WatheRoles.ROLES) {
                boolean enabledBefore = !previousDisabled.contains(role.identifier());
                if (game.isRoleEnabled(role) != enabledBefore) {
                    game.setRoleEnabled(role, enabledBefore);
                }
            }
            if (game.getGameStatus() != previousStatus) {
                game.setGameStatus(previousStatus);
            }
        }

        private static Map<Role, List<UUID>> copy(Map<Role, List<UUID>> forced) {
            Map<Role, List<UUID>> copy = new LinkedHashMap<>();
            forced.forEach((role, players) -> copy.put(role, new ArrayList<>(players)));
            return copy;
        }
    }
}
