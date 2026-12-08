package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.command.settings.GameSettingsCommandRules;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeForm;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Rival Blades foundation (owner 2026-12-08): its registration (a neutral dealt as a group of two in one neutral
 * slot from 12 players, an identity colour at least ΔE00 10 from every other role, the 【联动-残月】 listRoles section),
 * the pure rules with every other role outside, the round-start pairing (two dealt Rival Blades pair up; an odd one out
 * takes exactly one plain Civilian seat and never a killer, police, special or neutral one; a lone one without such a
 * seat wins at once), what each duellist gets (shields = the starting player count, one awakened longblade, the cloak,
 * the glow), the two components' sync packets and the round-end clear.
 *
 * <p>The harness is that of {@code MaidSakuyaGameTest}: real server players that never join, put into the world and
 * listed as online for the test's span, one server task per test and a {@code finally} that puts every global back.</p>
 *
 * 对立双刃的基础部分（所有者 2026-12-08）：注册（12 人起以一个中立名额两人一组发放的中立职业、与其他每个职业色差至少 ΔE00 10 的
 * 身份色、listRoles 的【联动-残月】分区）、证明其他职业都在其外的纯规则、开局配对（两名发放的对立双刃配成一对；落单者恰好占用一个
 * 普通平民座位，绝不占杀手、警察、特殊或中立座位；找不到这种座位的落单者直接胜出）、每名决斗者得到的东西（护盾 = 开局人数、一把
 * 觉醒长刀、披风、发光）、两个组件的同步数据包，以及对局结束时的清空。
 *
 * <p>测试支架沿用 {@code MaidSakuyaGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试一个服务器任务，
 * 并在 {@code finally} 中恢复所有全局状态。</p>
 */
public final class RivalBladesGameTest implements FabricGameTest {
    private static final String CROSSOVER_HEADER = "commands.sparkdlc.listroles.crossover.starrail";

    // ---- Registration / 注册 ----

    /**
     * A Wathe-native neutral with StarRailExpress's numbers, dealt in pairs from 12 players.
     * 沿用 StarRailExpress 数值的 Wathe 原生中立职业，12 人起成对发放。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRivalBladesIsAPairedNeutral(TestContext context) {
        Role role = SparkDlcRoles.rivalBlades();
        check(RivalBladesRules.ROLE_ID.equals(role.identifier()) && SparkDlcRoles.RIVAL_BLADES_ID.equals(role.identifier()),
                "the role id is sparkdlc:rival_blades: " + role.identifier());
        check(WatheRoles.ROLES.contains(role) && !WatheRoles.SPECIAL_ROLES.contains(role), "an ordinary Wathe role");
        check(FactionIds.NEUTRAL.equals(SparkFactionApi.resolveBaseFaction(role)) && role.getFaction() == Faction.NEUTRAL
                && !role.isInnocent() && !role.canUseKiller(), "a neutral, neither innocent nor killer");
        check(role.getMoodType() == Role.MoodType.FAKE, "FAKE mood: " + role.getMoodType());
        check(role.getMaxSprintTime() < 0 && role.canSeeTime(), "unlimited sprint and sees the time");
        check(role.color() == RivalBladesRules.COLOR, "the role colour");
        check(role.getSpawnGroupSize() == 2 && role.getSlotCost() == 1, "two players for one neutral slot");
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        check(!role.shouldAppear(new RoleSelectionContext(world, game, List.of(), 11, 2, 1, 1))
                && role.shouldAppear(new RoleSelectionContext(world, game, List.of(), 12, 2, 1, 1)),
                "drawn from 12 players");
        context.complete();
    }

    /**
     * The 2026-12-07 identity-colour rule: CIEDE2000 ΔE at least 10 from every other registered role's colour.
     * 2026-12-07 身份色规则：与其他每个已注册职业颜色的 CIEDE2000 色差至少为 10。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoleColourIsFarFromEveryOtherRole(TestContext context) {
        Role role = SparkDlcRoles.rivalBlades();
        for (Role other : WatheRoles.ROLES) {
            if (other == role) {
                continue;
            }
            double distance = MaidSakuyaGameTest.deltaE00(role.color(), other.color());
            check(distance >= 10.0, String.format("ΔE00 %.2f from %s (#%06X)", distance, other.identifier(),
                    other.color() & 0xFFFFFF));
        }
        context.complete();
    }

    /**
     * {@code listRoles}: in the toggleable 【联动-残月】 section after the Maid Sakuya, in no faction section.
     * {@code listRoles}：位于可切换的【联动-残月】分区、女仆长咲夜之后，不在任何阵营分区中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void listRolesPutsTheRivalBladesInTheCrossoverSection(TestContext context) {
        Role role = SparkDlcRoles.rivalBlades();
        List<GameSettingsCommandRules.RoleListSection> sections =
                GameSettingsCommandRules.roleListSections(WatheRoles.ROLES, WatheRoles.SPECIAL_ROLES, r -> true);
        for (GameSettingsCommandRules.RoleListSection section : sections) {
            boolean crossover = RoleListCategories.CROSSOVER_STARRAIL.id().equals(section.factionId());
            List<Role> roles = section.entries().stream().map(GameSettingsCommandRules.RoleListEntry::role).toList();
            if (crossover) {
                check(CROSSOVER_HEADER.equals(section.headerTranslationKey()) && section.toggleable(), "the header");
                int sakuya = roles.indexOf(SparkDlcRoles.maidSakuya());
                check(sakuya >= 0 && roles.indexOf(role) == sakuya + 1, "right after the Maid Sakuya: " + roles);
            } else {
                check(!roles.contains(role), "in no other section: " + section.factionId());
            }
        }
        context.complete();
    }

    // ---- Pure rules / 纯规则 ----

    /**
     * Tiers, scaling, damage, shields and the drain clock; every other role is no Rival Blades, and a player outside the
     * table is no duellist. / 阶位、缩放、伤害、护盾与脱战计时；其他每个职业都不是对立双刃，表外的玩家也不是决斗者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePureRulesKeepOtherRolesOut(TestContext context) {
        check(RivalBladesRules.tierAt(0) == 0 && RivalBladesRules.tierAt(799) == 0 && RivalBladesRules.tierAt(800) == 1
                && RivalBladesRules.tierAt(3199) == 3 && RivalBladesRules.tierAt(4200) == 5
                && RivalBladesRules.tierAt(99_999) == RivalBladesRules.MAX_TIER, "the tier schedule");
        check(RivalBladesRules.scaledStaggerTicks(24, 2) == 24 && RivalBladesRules.scaledStaggerTicks(24, 3) == 12
                && RivalBladesRules.scaledStaggerTicks(24, 5) == 8 && RivalBladesRules.scaledStaggerTicks(14, 4) == 7
                && RivalBladesRules.scaledStaggerTicks(14, 5) == 5, "stagger scaling");
        check(RivalBladesRules.comboDamage(0, 0) == 6 && RivalBladesRules.comboDamage(3, 4) == 10
                && RivalBladesRules.comboDamage(3, 5) == 12 && RivalBladesRules.lungeDamage(5) == 10
                && RivalBladesRules.heavyDamage(4) == 16 && RivalBladesRules.heavyDamage(5) == 20, "damage");
        check(RivalBladesRules.parryCooldownTicks(2) == 24 && RivalBladesRules.parryCooldownTicks(3) == 14
                && RivalBladesRules.dodgeIFrameTicks(5) == 9 && RivalBladesRules.dodgeCooldownTicks(4) == 80
                && RivalBladesRules.attackSpeedBonus(1) == 0.0 && RivalBladesRules.attackSpeedBonus(5) == 0.5,
                "tier perks");
        check(RivalBladesRules.startingShields(14) == 14 && RivalBladesRules.startingShields(40) == 40,
                "shields = the starting player count, no cap");
        check(!RivalBladesRules.drainsNow(2399, 600) && RivalBladesRules.drainsNow(2400, 600)
                && !RivalBladesRules.drainsNow(2400, 700) && RivalBladesRules.drainsNow(2400, 800)
                && RivalBladesRules.drainWarningNow(2400, 400), "the drain after 30 s, then every 10 s");
        Role role = SparkDlcRoles.rivalBlades();
        check(RivalBladesRules.isRivalBlades(role) && !RivalBladesRules.isRivalBlades(null), "the role predicate");
        for (Role other : WatheRoles.ROLES) {
            if (other != role) {
                check(!RivalBladesRules.isRivalBlades(other), other.identifier() + " is no Rival Blades");
            }
        }
        ServerPlayerEntity outsider = newPlayer(context.getWorld(), "rb_outsider", null);
        check(!RivalDuelWorldComponent.isDueling(outsider) && !RivalDuelWorldComponent.seesAll(outsider)
                && RivalDuelWorldComponent.phase(outsider) == null && RivalDuelWorldComponent.rivalOf(outsider) == null
                && RivalDuelWorldComponent.side(outsider) == RivalBladesRules.NO_SIDE
                && !RivalDuelWorldComponent.isDuelPair(outsider, outsider), "no row, no duel");
        context.complete();
    }

    // ---- Pairing / 配对 ----

    /**
     * Two dealt Rival Blades pair up as 红刃 and 蓝刃; no other seat changes; each gets the starting player count of
     * shields, one awakened longblade, the cloak and the glow.
     * 两名发放的对立双刃配成红刃与蓝刃；其他座位都不变；每人得到等于开局人数的护盾、一把觉醒长刀、披风与发光。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void twoDealtRivalBladesPairUpAndAreArmed(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("rb_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("rb_civ", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ServerPlayerEntity killer = stage.join("rb_killer", WatheRoles.KILLER, 0.0, -2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            check(stage.game.getRole(civilian) == WatheRoles.CIVILIAN && stage.game.getRole(killer) == WatheRoles.KILLER,
                    "no seat changes when the pair is whole");
            checkArmedPair(stage, first, second);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * An odd one out takes exactly one plain Civilian seat as its rival, never a killer, police, special civilian or
     * neutral one; the converted player is told.
     * 落单者恰好占用一个普通平民座位作为宿敌，绝不占杀手、警察、特殊平民或中立座位；被转换的玩家会收到提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOddOneTakesExactlyOnePlainCivilianSeat(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lone = stage.join("rb_lone", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            List<ServerPlayerEntity> others = new ArrayList<>();
            List<Role> fixed = List.of(WatheRoles.KILLER, WatheRoles.VIGILANTE, SparkDlcRoles.maidSakuya(),
                    SparkDlcRoles.prophet(), SparkDlcRoles.koko());
            int n = 0;
            for (Role role : fixed) {
                others.add(stage.join("rb_fixed" + n, role, 2.0, n, null));
                n++;
            }
            List<String> heardA = new ArrayList<>();
            List<String> heardB = new ArrayList<>();
            ServerPlayerEntity civA = stage.join("rb_civ_a", WatheRoles.CIVILIAN, 0.0, 2.0, heardA);
            ServerPlayerEntity civB = stage.join("rb_civ_b", WatheRoles.CIVILIAN, 0.0, -2.0, heardB);
            RivalDuelService.pairRound(stage.world, stage.game);
            for (int i = 0; i < fixed.size(); i++) {
                check(stage.game.getRole(others.get(i)) == fixed.get(i),
                        fixed.get(i).identifier() + " keeps its seat");
            }
            boolean aTaken = stage.game.getRole(civA) == SparkDlcRoles.rivalBlades();
            boolean bTaken = stage.game.getRole(civB) == SparkDlcRoles.rivalBlades();
            check(aTaken ^ bTaken, "exactly one plain Civilian seat is taken: " + aTaken + " " + bTaken);
            ServerPlayerEntity partner = aTaken ? civA : civB;
            check(stage.game.getRole(aTaken ? civB : civA) == WatheRoles.CIVILIAN, "the other stays a Civilian");
            check((aTaken ? heardA : heardB).contains("message.sparkdlc.rival_blades.partner_seat"),
                    "the converted player is told");
            checkArmedPair(stage, lone, partner);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A lone Rival Blades with no plain Civilian seat to take wins at once: WON_PENDING, no rival, one shield, a blank
     * longblade, told so.
     * 没有普通平民座位可占的落单对立双刃直接胜出：WON_PENDING、没有宿敌、一层护盾、一把白板长刀，并收到提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLoneOneWithNoSeatWinsAtOnce(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity lone = stage.join("rb_solo", SparkDlcRoles.rivalBlades(), -2.0, 0.0, heard);
            ServerPlayerEntity killer = stage.join("rb_solo_k", WatheRoles.KILLER, 2.0, 0.0, null);
            ServerPlayerEntity cop = stage.join("rb_solo_v", WatheRoles.VIGILANTE, 0.0, 2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            check(stage.game.getRole(killer) == WatheRoles.KILLER && stage.game.getRole(cop) == WatheRoles.VIGILANTE,
                    "no killer or police seat is taken");
            Duellist row = RivalDuelWorldComponent.entry(lone);
            check(row != null && row.phase() == Phase.WON_PENDING && row.rival() == null && row.chosen() == Choice.NONE,
                    "the lone one is a pending winner: " + row);
            check(!RivalDuelWorldComponent.isDueling(lone) && RivalDuelWorldComponent.seesAll(lone), "a winner");
            check(RivalBladesPlayerComponent.KEY.get(lone).shields() == RivalBladesRules.WINNER_SHIELDS, "one shield");
            List<ItemStack> blades = longblades(lone);
            check(blades.size() == 1 && RivalLongbladeItem.isBlank(blades.getFirst()), "one blank longblade");
            check(heard.contains("message.sparkdlc.rival_blades.no_rival"), "told so: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Sync and round end / 同步与对局结束 ----

    /**
     * The table reaches every client whole; the duel state reaches the owner whole and a tracker only in its public
     * bits; the round end clears both.
     * 配对表完整地送达每个客户端；决斗状态完整地送达本人，送达追踪者的只有公开部分；对局结束清空两者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStateSyncsAndTheRoundEndClearsIt(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("rb_sync_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_sync_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(stage.world);

            RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            duel.writeSyncPacket(buf, second);
            RivalDuelWorldComponent mirror = new RivalDuelWorldComponent(stage.world);
            mirror.applySyncPacket(buf);
            check(List.copyOf(mirror.duellists()).equals(List.copyOf(duel.duellists())) && mirror.duellists().size() == 2,
                    "the client table equals the server's: " + mirror.duellists());

            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(first);
            long now = stage.world.getTime();
            state.setParryUntil(now + 16);
            state.setInClash(true);
            state.setComboStep(2);
            state.setTier(3);
            RegistryByteBuf owner = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            state.writeSyncPacket(owner, first);
            RivalBladesPlayerComponent ownerView = new RivalBladesPlayerComponent(first);
            ownerView.applySyncPacket(owner);
            check(ownerView.shields() == state.shields() && ownerView.tier() == 3 && ownerView.inClash()
                    && ownerView.comboStep() == 2 && ownerView.parrying(now), "the owner gets every field");
            RegistryByteBuf tracker = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            state.writeSyncPacket(tracker, second);
            RivalBladesPlayerComponent trackerView = new RivalBladesPlayerComponent(first);
            trackerView.applySyncPacket(tracker);
            check(trackerView.inClash() && trackerView.comboStep() == 2 && trackerView.parrying(now)
                    && trackerView.shields() == 0 && trackerView.tier() == 0, "a tracker gets only the public bits");

            RivalDuelService.clearRound(stage.world);
            check(duel.isEmpty() && !RivalDuelWorldComponent.isDueling(first), "the round end empties the table");
            check(RivalBladesPlayerComponent.KEY.get(first).shields() == 0
                    && !RivalBladesPlayerComponent.KEY.get(first).inClash(), "and every duel state");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    private static void checkArmedPair(Stage stage, ServerPlayerEntity first, ServerPlayerEntity second) {
        Duellist a = RivalDuelWorldComponent.entry(first);
        Duellist b = RivalDuelWorldComponent.entry(second);
        check(a != null && b != null && a.dueling() && b.dueling() && a.cloak() && b.cloak(),
                "both are DUELING with the cloak: " + a + " " + b);
        check(second.getUuid().equals(a.rival()) && first.getUuid().equals(b.rival())
                && RivalDuelWorldComponent.isDuelPair(first, second) && RivalDuelWorldComponent.isDuelPair(second, first),
                "each other's rival");
        check(a.side() != b.side() && (a.side() == RivalBladesRules.SIDE_CRIMSON || b.side() == RivalBladesRules.SIDE_CRIMSON),
                "红刃 and 蓝刃: " + a.side() + " " + b.side());
        int starting = stage.game.getAllPlayers().size();
        for (ServerPlayerEntity player : List.of(first, second)) {
            check(RivalBladesPlayerComponent.KEY.get(player).shields() == starting,
                    "shields = the starting player count " + starting + ": "
                            + RivalBladesPlayerComponent.KEY.get(player).shields());
            List<ItemStack> blades = longblades(player);
            check(blades.size() == 1 && RivalLongbladeItem.form(blades.getFirst()) == RivalLongbladeForm.AWAKENED,
                    "one awakened longblade");
            check(player.hasStatusEffect(StatusEffects.GLOWING), "glowing");
            check(!RivalDuelWorldComponent.seesAll(player), "no see-all while DUELING");
        }
    }

    private static List<ItemStack> longblades(ServerPlayerEntity player) {
        List<ItemStack> found = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(SparkDlcItems.rivalLongblade())) {
                found.add(stack);
            }
        }
        return found;
    }

    /**
     * One faked running round and its cast. Everything it changes is put back in {@link #restore}.
     * 一场伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            RivalDuelService.clearRound(world);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    /** Vanilla's list of online players ({@code PlayerManager#getPlayerList}). / 原版在线玩家列表。 */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-rival-blades-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (heard != null && packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
