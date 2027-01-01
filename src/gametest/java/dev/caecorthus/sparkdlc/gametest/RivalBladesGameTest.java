package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.component.FactionRoundEndComponent;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPresentation;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesVictoryInputs;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelClock;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelShields;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelVictory;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import java.util.EnumSet;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.command.settings.GameSettingsCommandRules;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.client.role.jiahao.insider.InsiderHighlightRules;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy.InstinctResult;
import dev.caecorthus.sparkdlc.faction.api.FactionWinContext;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.faction.collision.EntityCollisionExemptions;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.faction.witch.WitchWinConditions;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeForm;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.jiahao.insider.JiahaoTeamWinSeam;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelService;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.round.end.FactionWinnerCollector;
import dev.caecorthus.sparkdlc.tablet.TabletAccess;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.selection.TraitRoleEligibility;
import dev.caecorthus.sparkdlc.trait.selection.TraitSelector;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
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
import net.minecraft.world.GameMode;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The Rival Blades foundation (owner 2026-12-08): its registration (a neutral dealt as a group of two in one neutral
 * slot from 12 players, StarRailExpress's own identity colour, the 【联动-残月】 listRoles section),
 * the pure rules with every other role outside, the round-start pairing (two dealt Rival Blades pair up; an odd one out
 * takes exactly one plain Civilian seat and never a killer, police, special or neutral one; a lone one without such a
 * seat wins at once), what each duellist gets (shields = half the starting count, one awakened longblade, the cloak,
 * the glow), the two components' sync packets and the round-end clear.
 *
 * <p>The harness is that of {@code MaidSakuyaGameTest}: real server players that never join, put into the world and
 * listed as online for the test's span, one server task per test and a {@code finally} that puts every global back.</p>
 *
 * 对立双刃的基础部分（所有者 2026-12-08）：注册（12 人起以一个中立名额两人一组发放的中立职业、残月原版
 * 身份色、listRoles 的【联动-残月】分区）、证明其他职业都在其外的纯规则、开局配对（两名发放的对立双刃配成一对；落单者恰好占用一个
 * 普通平民座位，绝不占杀手、警察、特殊或中立座位；找不到这种座位的落单者直接胜出）、每名决斗者得到的东西（护盾 = 开局人数的一半、一把
 * 觉醒长刀、披风、发光）、两个组件的同步数据包，以及对局结束时的清空。
 *
 * <p>测试支架沿用 {@code MaidSakuyaGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试一个服务器任务，
 * 并在 {@code finally} 中恢复所有全局状态。</p>
 */
public final class RivalBladesGameTest implements FabricGameTest {
    private static final String CROSSOVER_HEADER = "commands.sparkdlc.listroles.crossover.starrail";
    /** Players a default-phase test saver cancels every death of. / 默认阶段测试拯救会取消其一切死亡的玩家。 */
    private static final java.util.Set<UUID> DEFAULT_PHASE_SAVED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean defaultSaverRegistered;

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
     * A crossover role keeps its StarRailExpress identity colour (owner 2026-12-08): #E63946.
     * 联动职业保留其残月身份色（所有者 2026-12-08）：#E63946。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoleKeepsStarRailsColour(TestContext context) {
        check((SparkDlcRoles.rivalBlades().color() & 0xFFFFFF) == 0xE63946, "the Rival Blades is StarRail's #E63946");
        context.complete();
    }

    /**
     * {@code listRoles}: in the toggleable 【联动-残月】 section after the police-side crossover roles (the Maid Sakuya,
     * then Jotaro since 2026-12-09), in no faction section.
     * {@code listRoles}：位于可切换的【联动-残月】分区、警察一侧的联动职业（女仆长咲夜，2026-12-09 起其后还有承太郎）之后，
     * 不在任何阵营分区中。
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
                check(sakuya >= 0 && roles.indexOf(SparkDlcRoles.jotaro()) == sakuya + 1
                                && roles.indexOf(role) == sakuya + 2,
                        "right after the Maid Sakuya and Jotaro: " + roles.stream().map(Role::identifier).toList());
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
        check(RivalBladesRules.startingShields(15) == 7 && RivalBladesRules.startingShields(40) == 20,
                "shields = half the starting count, no cap");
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
     * Two dealt Rival Blades pair up as 红刃 and 蓝刃; no other seat changes; each gets half the starting count in
     * shields, one awakened longblade, the cloak and the glow.
     * 两名发放的对立双刃配成红刃与蓝刃；其他座位都不变；每人得到开局人数一半的护盾、一把觉醒长刀、披风与发光。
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
     * A lone Rival Blades with no plain Civilian seat to take wins on the first ACTIVE tick: WON_PENDING, no rival, one shield, a blank
     * longblade, told so.
     * 没有普通平民座位可占的落单对立双刃在第一个 ACTIVE 刻胜出：WON_PENDING、没有宿敌、一层护盾、一把白板长刀，并收到提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLoneOneWithNoSeatWinsAtOnce(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity lone = stage.join("rb_solo", SparkDlcRoles.rivalBlades(), -2.0, 0.0, heard);
            ServerPlayerEntity killer = stage.join("rb_solo_k", WatheRoles.KILLER, 2.0, 0.0, null);
            ServerPlayerEntity cop = stage.join("rb_solo_v", WatheRoles.VIGILANTE, 0.0, 2.0, null);
            RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(stage.world);
            // Dealt while STARTING, it waits: the faction pick would be refused before the round is ACTIVE.
            // 在 STARTING 时发牌则等待：对局 ACTIVE 之前阵营选择会被拒绝。
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            RivalDuelService.pairRound(stage.world, stage.game);
            duel.serverTick();
            check(RivalDuelWorldComponent.entry(lone) == null, "no winner while the round is STARTING");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            duel.serverTick();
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

    // ---- The duel: shields, isolation, rescue, clock / 决斗：护盾、隔离、救回、时钟 ----

    /**
     * A rival's kill costs one shield, refills the duel's ×5 pool and cancels the death; anyone else's kill of a
     * duellist (an outsider holding the awakened longblade among them) is cancelled for free.
     * 宿敌的击杀消耗一层护盾、把决斗的 ×5 血量池回满并取消死亡；其他任何人对决斗者的击杀（包括手持觉醒长刀的局外人）免费取消。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRivalsKillCostsAShieldAndAnyoneElsesIsCancelled(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity first = stage.join("rb_sh_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_sh_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, heard);
            ServerPlayerEntity outsider = stage.join("rb_sh_out", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            int start = RivalBladesPlayerComponent.KEY.get(second).shields();
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(second);
            check(BodyPoolCoverage.covers(second) && pool.maxHealth(BodyPart.HEAD) == 175,
                    "the duel covers the pool at ×5: " + pool.maxHealth(BodyPart.HEAD));
            pool.setHealth(BodyPart.CHEST, 3);
            GameFunctions.killPlayer(second, true, first, SparkDlcDeathReasons.RIVAL_LONGBLADE);
            check(GameFunctions.isPlayerPlayingAndAlive(second), "the rival's kill is taken by a shield");
            check(RivalBladesPlayerComponent.KEY.get(second).shields() == start - 1, "one shield gone");
            check(pool.health(BodyPart.CHEST) == pool.maxHealth(BodyPart.CHEST), "the pool is refilled");
            check(heard.contains("message.sparkdlc.rival_blades.shield_break"), "told: " + heard);

            outsider.setStackInHand(Hand.MAIN_HAND, RivalLongbladeItem.createAwakened());
            GameFunctions.killPlayer(second, true, outsider, SparkDlcDeathReasons.RIVAL_LONGBLADE);
            GameFunctions.killPlayer(second, true, null, GameConstants.DeathReasons.GENERIC);
            check(GameFunctions.isPlayerPlayingAndAlive(second)
                    && RivalBladesPlayerComponent.KEY.get(second).shields() == start - 1,
                    "nobody but the rival kills a duellist, and it costs nothing");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A pool blow past zero keeps breaking shields while its overflow empties the struck part's maximum again; the rest
     * lands on the refilled part. / 越过零点的血量池一击，只要溢出仍能再次清空受击部位的上限就继续碎盾；余下部分落在回满的部位上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOverflowingBlowBreaksExtraShields(TestContext context) {
        check(java.util.Arrays.equals(RivalDuelShields.overflowCost(0, 53, 3), new int[]{1, 53})
                && java.util.Arrays.equals(RivalDuelShields.overflowCost(63, 53, 3), new int[]{2, 43})
                && RivalDuelShields.overflowCost(110, 53, 2) == null
                && RivalDuelShields.overflowCost(5, 53, 0) == null, "the overflow rule");
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("rb_of_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_of_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalBladesPlayerComponent.KEY.get(second).setShields(2);
            int start = RivalBladesPlayerComponent.KEY.get(second).shields();
            BodyHit hit = BodyHit.of(second, stage.world.getDamageSources().playerAttack(first), first,
                    SparkDlcDeathReasons.RIVAL_LONGBLADE).unarmored(EnumSet.of(BodyPart.HEAD), 360).build();
            Attacks.strike(hit, () -> GameFunctions.killPlayer(second, true, first, SparkDlcDeathReasons.RIVAL_LONGBLADE));
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(second);
            check(GameFunctions.isPlayerPlayingAndAlive(second), "alive");
            check(RivalBladesPlayerComponent.KEY.get(second).shields() == start - 2,
                    "360 on a 175 head breaks two shields: " + RivalBladesPlayerComponent.KEY.get(second).shields());
            check(pool.health(BodyPart.HEAD) == 165, "the last 10 land on the refilled head: " + pool.health(BodyPart.HEAD));
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Both directions, every action: a duellist affects its rival only, and nobody else affects a duellist.
     * 双向、所有动作：决斗者只能影响宿敌，其他人也影响不到决斗者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDuelIsSealedOffFromEveryoneElse(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("rb_iso_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_iso_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("rb_iso_c", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ServerPlayerEntity killer = stage.join("rb_iso_k", WatheRoles.KILLER, 0.0, -2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            Identifier action = SparkDLC.id("gametest_any_action");
            check(SparkFactionApi.canAffectPlayer(first, second, action)
                    && SparkFactionApi.canAffectPlayer(second, first, action), "the rivals reach each other");
            for (ServerPlayerEntity outside : List.of(civilian, killer)) {
                check(!SparkFactionApi.canAffectPlayer(outside, first, action)
                        && !SparkFactionApi.canAffectPlayer(first, outside, action), "sealed off from " + outside.getName());
            }
            check(SparkFactionApi.canAffectPlayer(civilian, killer, action), "outsiders are untouched by the duel");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A fall off the train saves the duellist: one shield, the pool refilled, told so; at no shield it is free.
     * 坠出列车会救回决斗者：一层护盾、血量池回满、收到提示；没有护盾时免费。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFallOffTheTrainIsARescue(TestContext context) {
        Stage stage = new Stage(context);
        // The test world has no rooms: the rescue falls back beside the rival, who must stand in the play area.
        // 测试世界没有房间：救回退而落在宿敌身边，宿敌必须站在游戏区域内。
        MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(stage.world);
        Box playAreaBefore = map.getPlayArea();
        map.setPlayArea(new Box(stage.centre, stage.centre).expand(16.0));
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity first = stage.join("rb_fall_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, heard);
            ServerPlayerEntity second = stage.join("rb_fall_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(first);
            int start = state.shields();
            GameFunctions.killPlayer(first, true, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            check(GameFunctions.isPlayerPlayingAndAlive(first) && state.shields() == start - 1,
                    "rescued for one shield: " + state.shields());
            check(heard.contains("message.sparkdlc.rival_blades.rescued"), "told: " + heard);
            state.setShields(0);
            GameFunctions.killPlayer(first, true, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            check(GameFunctions.isPlayerPlayingAndAlive(first) && state.shields() == 0, "free with no shield left");
            check(RivalDuelWorldComponent.isDuelPair(first, second), "the duel goes on");
        } finally {
            map.setPlayArea(playAreaBefore);
            stage.restore();
        }
        context.complete();
    }

    /**
     * The clock: tiers unlock on time (message, attack speed from tier 2), tactical items come with combat, and after
     * the grace 30 s without an exchange costs 2 shields; with fewer than 2 the drain kills and the rival wins.
     * 时钟：阶位按时解锁（提示，阶位 2 起加攻速），交战带来战术道具；宽限之后 30 秒不交手扣 2 层护盾；不足 2 层时脱战致死，宿敌胜出。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDuelClockUnlocksGrantsAndDrains(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity first = stage.join("rb_clk_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, heard);
            ServerPlayerEntity second = stage.join("rb_clk_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(stage.world);
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(first);

            state.setDuelElapsedTicks(RivalBladesRules.TIER_UNLOCK_TICKS[0] - 1);
            duel.serverTick();
            check(state.tier() == 1 && heard.contains("message.sparkdlc.rival_blades.tier.1"), "tier I at 0:40");
            check(attackSpeedModifier(first) == null, "no attack speed bonus at tier I");
            state.setDuelElapsedTicks(RivalBladesRules.TIER_UNLOCK_TICKS[1] - 1);
            duel.serverTick();
            check(state.tier() == 2 && attackSpeedModifier(first) != null, "tier II adds the attack speed");

            RivalDuelService.markCombat(first, second);
            state.setCombatActiveTicks(RivalBladesRules.ITEM_GRANT_TICKS[0] - 1);
            duel.serverTick();
            check(first.getInventory().contains(new ItemStack(SparkDlcItems.slimeGrenade()))
                    || first.getInventory().contains(new ItemStack(SparkDlcItems.incendiaryGrenade())),
                    "20 s of combat grant a slime or incendiary grenade");

            state.setShields(RivalBladesRules.DRAIN_SHIELDS);
            int shields = state.shields();
            state.setDuelElapsedTicks(RivalBladesRules.DRAIN_GRACE_TICKS - 1);
            state.setLastCombatTick(0L);
            state.setOutOfCombatTicks(RivalBladesRules.DRAIN_AFTER_TICKS - 1);
            duel.serverTick();
            check(state.shields() == shields - RivalBladesRules.DRAIN_SHIELDS,
                    "30 s idle after the grace costs 2 shields: " + state.shields());

            state.setShields(1);
            state.setOutOfCombatTicks(RivalBladesRules.DRAIN_AFTER_TICKS + RivalBladesRules.DRAIN_INTERVAL_TICKS - 1);
            duel.serverTick();
            check(!GameFunctions.isPlayerPlayingAndAlive(first), "the drain kills with fewer than 2 shields");
            check(RivalDuelWorldComponent.phase(second) == Phase.WON_PENDING, "and the rival wins");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Only an active duellist gets the 15 s throw cooldown. / 仅决斗中投掷手雷的冷却为 15 秒。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDuellistCanThrowTheReplenishedGrenade(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("rb_gr_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_gr_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            ServerPlayerEntity outsider = stage.join("rb_gr_k", WatheRoles.KILLER, 0.0, 2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalDuelService.markCombat(first, second);
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(first);
            RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(stage.world);
            // Keep both area grenades so the first refill replaces the spent Wathe grenade.
            // 留着粘液弹和燃烧弹，让首次补给补回用掉的 Wathe 手雷。
            for (int grant = 0; grant <= 3; grant++) {
                state.setCombatActiveTicks(RivalDuelClock.dueTicks(grant) - 1);
                duel.serverTick();
            }
            throwGrenade(first, 300);
            for (int tick = 0; tick < RivalBladesRules.ITEM_REPLENISH_TICKS; tick++) {
                first.getItemCooldownManager().update();
            }
            state.setCombatActiveTicks(RivalDuelClock.dueTicks(4) - 1);
            duel.serverTick();
            throwGrenade(first, 300);

            int ordinary = GameConstants.ITEM_COOLDOWNS.get(WatheItems.GRENADE);
            outsider.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.GRENADE));
            throwGrenade(outsider, ordinary);
            RivalDuelVictory.declareWinner(stage.world, second, false, null);
            second.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.GRENADE));
            throwGrenade(second, ordinary);
        } finally {
            stage.world.getEntitiesByClass(GrenadeEntity.class, new Box(stage.centre, stage.centre).expand(8.0),
                    grenade -> stage.cast.contains(grenade.getOwner())).forEach(Entity::discard);
            stage.restore();
        }
        context.complete();
    }

    private static void throwGrenade(ServerPlayerEntity player, int expectedTicks) {
        PlayerInventory inventory = player.getInventory();
        int slot = inventory.getSlotWithStack(new ItemStack(WatheItems.GRENADE));
        check(PlayerInventory.isValidHotbarIndex(slot), "grenade in the hotbar");
        inventory.selectedSlot = slot;
        check(player.interactionManager.interactItem(player, player.getWorld(), player.getMainHandStack(),
                Hand.MAIN_HAND).isAccepted() && player.getMainHandStack().isEmpty(), "grenade thrown and consumed");
        int ticks = ExactItemCooldowns.remainingTicks(player, WatheItems.GRENADE);
        check(ticks == expectedTicks, "expected " + expectedTicks + " ticks after throwing, got " + ticks);
    }

    /**
     * A pair that never fights drains in step: when both drains kill on the same tick, both die and nobody wins (the
     * seat order used to hand the duel to 蓝刃).
     * 从不交战的一对同步受罚：双方的惩罚在同一刻致死时，两人都死且无人胜出（过去由座位顺序把决斗判给蓝刃）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPassivePairDrainedTogetherBothDie(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("rb_tie_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity second = stage.join("rb_tie_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            for (ServerPlayerEntity player : List.of(first, second)) {
                RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(player);
                state.setShields(1);
                state.setDuelElapsedTicks(RivalBladesRules.DRAIN_GRACE_TICKS + 1000);
                state.setLastCombatTick(0L);
                state.setOutOfCombatTicks(RivalBladesRules.DRAIN_AFTER_TICKS - 1);
            }
            RivalDuelWorldComponent.KEY.get(stage.world).serverTick();
            check(!GameFunctions.isPlayerPlayingAndAlive(first) && !GameFunctions.isPlayerPlayingAndAlive(second),
                    "both die to the drain");
            check(RivalDuelWorldComponent.entry(first) == null && RivalDuelWorldComponent.entry(second) == null,
                    "and nobody wins the duel");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The win / 胜利 ----

    /**
     * The rival's death ends the duel: the winner keeps only a blank longblade and one shield, the attack-speed bonus
     * and the glow go, the pool is back to base and no longer covered; everyone is told.
     * 宿敌死亡结束决斗：胜者只剩一把白板长刀与一层护盾，攻速加成与发光移除，血量池恢复基础且不再被覆盖；所有人都会收到通知。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killingTheRivalWinsTheDuel(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity winner = stage.join("rb_win_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            ServerPlayerEntity loser = stage.join("rb_win_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("rb_win_c", WatheRoles.CIVILIAN, 0.0, 2.0, heard);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalBladesPlayerComponent.KEY.get(winner).setDuelElapsedTicks(RivalBladesRules.TIER_UNLOCK_TICKS[1] - 1);
            RivalDuelWorldComponent.KEY.get(stage.world).serverTick();
            check(attackSpeedModifier(winner) != null, "the bonus before the win");
            winner.getInventory().insertStack(new ItemStack(Items.STICK));
            RivalBladesPlayerComponent.KEY.get(loser).setShields(0);
            GameFunctions.killPlayer(loser, true, winner, SparkDlcDeathReasons.RIVAL_LONGBLADE);
            check(!GameFunctions.isPlayerPlayingAndAlive(loser), "no shield left: the loser dies");
            check(RivalDuelWorldComponent.entry(loser) == null, "the loser's row is gone");
            Duellist row = RivalDuelWorldComponent.entry(winner);
            check(row != null && row.phase() == Phase.WON_PENDING, "the winner is pending: " + row);
            check(RivalBladesPlayerComponent.KEY.get(winner).shields() == RivalBladesRules.WINNER_SHIELDS, "one shield");
            List<ItemStack> blades = longblades(winner);
            check(blades.size() == 1 && RivalLongbladeItem.isBlank(blades.getFirst())
                    && !winner.getInventory().contains(new ItemStack(Items.STICK)), "only a blank longblade is left");
            check(attackSpeedModifier(winner) == null && !winner.hasStatusEffect(StatusEffects.GLOWING),
                    "no bonus, no glow");
            // Owner 2026-12-12: the outline goes with the duel (the cloak stays), and the tablet is back from the win.
            // 所有者 2026-12-12：描边随决斗结束（战袍保留），平板从胜出起就补回。
            check(row.cloak() && !RivalBladesPresentation.glows(row)
                    && !RivalBladesPresentation.tracksMapWide(winner, civilian), "the winner's outline is cleared");
            check(winner.getInventory().count(SparkDlcItems.tablet()) == 1 && TabletAccess.carriesTablet(winner),
                    "one usable tablet from the win on");
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(winner);
            check(pool.maxHealth(BodyPart.HEAD) == BodyPart.HEAD.maxHealth() && !BodyPoolCoverage.extraCovered(winner),
                    "the pool is back to base and no longer covered by the duel");
            check(heard.contains(RivalDuelVictory.VICTORY_DIRECT_KEY), "everyone is told: " + heard);
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.NONE);
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.WITCH);
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.KILLER);
            List<String> picks = heard.stream().filter(key -> key.startsWith(RivalDuelVictory.CHOSE_KEY_PREFIX)).toList();
            check(picks.equals(List.of(RivalDuelVictory.CHOSE_KEY_PREFIX + "witch")),
                    "the civilian hears only the accepted pick, once: " + picks);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The civilian pick: +1 shield, the civilians' effective faction (小脑 applies), wins with the passengers only.
     * 选择平民：+1 层护盾，有效阵营为平民（适用小脑），只随乘客方获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCivilianPickWinsWithTheCivilians(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lone = loneWinner(stage, "rb_civpick");
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.CIVILIAN);
            Duellist row = RivalDuelWorldComponent.entry(lone);
            check(row.phase() == Phase.WON_DECIDED && row.chosen() == Choice.CIVILIAN, "decided: " + row);
            check(RivalBladesPlayerComponent.KEY.get(lone).shields() == RivalBladesRules.WINNER_SHIELDS + 1, "+1 shield");
            check(RivalBladesFactions.choseCivilian(lone) && RivalBladesFactions.punishesFriendlyFire(lone)
                    && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(lone, stage.game)),
                    "a good player now");
            check(RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.PASSENGERS, null)
                    && RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.TIME, null)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.KILLERS, null)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, FactionIds.NEUTRAL),
                    "the civilians' wins");
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.KILLER);
            check(RivalDuelWorldComponent.entry(lone).chosen() == Choice.CIVILIAN
                    && stage.game.getRole(lone) == SparkDlcRoles.rivalBlades(), "a pick is final");
            checkFactionKit(lone, Choice.CIVILIAN);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The neutral pick: +1 shield, wins only beside another independent winner; never a good player.
     * 选择中立：+1 层护盾，只与另一名独立胜者一同获胜；不算好人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNeutralPickWinsBesideAnIndependentWinner(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lone = loneWinner(stage, "rb_neupick");
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.NEUTRAL);
            checkFactionKit(lone, Choice.NEUTRAL);
            Duellist row = RivalDuelWorldComponent.entry(lone);
            check(row.phase() == Phase.WON_DECIDED && row.chosen() == Choice.NEUTRAL && RivalDuelWorldComponent.seesAll(lone),
                    "decided neutral: " + row);
            check(RivalBladesPlayerComponent.KEY.get(lone).shields() == RivalBladesRules.WINNER_SHIELDS + 1, "+1 shield");
            check(!RivalBladesFactions.punishesFriendlyFire(lone), "no 小脑");
            check(RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, FactionIds.NEUTRAL)
                    && RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.LOOSE_END, FactionIds.NEUTRAL)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, null)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.PASSENGERS, null), "independent wins only");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWitchPickUsesWitchSightButKeepsTheBladeColour(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity blade = pickBeside(stage, Choice.WITCH, SparkDlcRoles.grandWitch(), SparkDlcFactions.WITCH);
            ServerPlayerEntity witch = stage.cast.getFirst();
            ServerPlayerEntity killer = stage.join("rb_sight_k", WatheRoles.KILLER, 0.0, 2.0, null);
            InstinctResult ally = FactionInstinctRules.policyResultOrNull(blade, witch, stage.game);
            InstinctResult enemy = FactionInstinctRules.policyResultOrNull(blade, killer, stage.game);
            InstinctResult seen = FactionInstinctRules.policyResultOrNull(witch, blade, stage.game);
            check(ally != null && ally.requiresKeybind() && ally.color() == SparkDlcRoles.grandWitch().color()
                    && enemy != null && enemy.requiresKeybind() && enemy.color() == WitchFactionRules.NON_WITCH_INSTINCT_COLOR,
                    "the Blade sees a teammate's role colour but not an enemy's faction");
            check(seen != null && seen.requiresKeybind() && seen.color() == RivalBladesRules.COLOR,
                    "witches see the Blade's own role colour");
            check(FactionInstinctRules.policyResultOrNull(killer, blade, stage.game) == null
                    && !stage.game.canUseKillerFeatures(blade), "Wathe keeps the ordinary green non-killer outline");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWitchPickFollowsTheWitchesWithoutBlockingThem(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity winner = pickBeside(stage, Choice.WITCH, SparkDlcRoles.grandWitch(), SparkDlcFactions.WITCH);
            FactionWinContext win = new FactionWinContext(stage.world, stage.game, GameFunctions.WinStatus.NONE,
                    SparkDlcFactions.WITCH);
            check(SparkDlcFactions.WITCH.equals(WitchWinConditions.checkWin(win).winningFaction()),
                    "a living follower does not block the witches");
            check(FactionWinnerCollector.collectFactionWinners(stage.world, stage.game, SparkDlcFactions.WITCH)
                    .contains(winner.getUuid()), "included in the witch win");
            Duellist row = RivalDuelWorldComponent.entry(winner);
            check(RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, SparkDlcFactions.WITCH)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, SparkDlcFactions.MURDEROUS_WITCH)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, SparkDlcFactions.JIAHAO),
                    "only the witch faction");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLastWitchPickBlocksPassengersAndCanWin(TestContext context) {
        Stage stage = new Stage(context);
        FactionRoundEndComponent end = FactionRoundEndComponent.KEY.get(stage.world.getScoreboard());
        try {
            ServerPlayerEntity winner = pickBeside(stage, Choice.WITCH, SparkDlcRoles.grandWitch(), SparkDlcFactions.WITCH);
            ServerPlayerEntity civilian = stage.join("rb_passenger", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            stage.game.markPlayerDead(stage.cast.getFirst().getUuid());
            CheckWinCondition wins = CheckWinCondition.EVENT.invoker();
            CheckWinCondition.WinResult blocked = wins.checkWin(stage.world, stage.game, GameFunctions.WinStatus.PASSENGERS);
            check(blocked != null && blocked.status() == GameFunctions.WinStatus.NONE, "the witch pick keeps playing");
            stage.game.markPlayerDead(civilian.getUuid());
            CheckWinCondition.WinResult alone = wins.checkWin(stage.world, stage.game, GameFunctions.WinStatus.KILLERS);
            check(alone != null && alone.status() == GameFunctions.WinStatus.NEUTRAL
                    && SparkDlcFactions.WITCH.equals(end.getWinningFaction()) && end.didWin(winner.getUuid()),
                    "the last surviving witch wins for the team");
        } finally {
            end.clearCustomWin();
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aJiahaoPickSharesOnlyTheTeamWin(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity winner = pickBeside(stage, Choice.JIAHAO, SparkDlcRoles.insider(), SparkDlcFactions.JIAHAO);
            check(!JiahaoTeamWinSeam.countsTowardAliveCount(true, winner), "not an opponent in the Cop's count");
            Role role = stage.game.getRole(winner);
            check(!FactionInstinctRules.hasCustomInstinctViewer(winner, stage.game)
                    && FactionInstinctRules.policyResultOrNull(winner, stage.cast.getFirst(), stage.game) == null
                    && InsiderHighlightRules.viewer(role, true, false) == InsiderHighlightRules.Viewer.NONE,
                    "the Jiahao pick grants no instinct");
            check(InsiderHighlightRules.color(InsiderHighlightRules.Viewer.CORRUPT_COP, true, false, role) == null,
                    "no special partner outline for the Cop");
            GameRoundEndComponent.PlayerEndStatus alive = GameRoundEndComponent.PlayerEndStatus.ALIVE;
            GameRoundEndComponent.RoundEndData insider = new GameRoundEndComponent.RoundEndData(
                    stage.cast.getFirst().getGameProfile(), SparkDlcRoles.insider().identifier(), alive, true);
            List<GameRoundEndComponent.RoundEndData> rows = new ArrayList<>();
            rows.add(new GameRoundEndComponent.RoundEndData(winner.getGameProfile(), RivalBladesRules.ROLE_ID, alive, false));
            rows.add(insider);
            RivalBladesFactions.completeRoundEndRows(List.of(stage.world), rows, GameFunctions.WinStatus.NEUTRAL, null);
            check(rows.getFirst() == insider && rows.getLast().isWinner(), "shares the win without taking the title");
            Duellist row = RivalDuelWorldComponent.entry(winner);
            check(!RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, SparkDlcFactions.WITCH)
                    && !RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.NEUTRAL, FactionIds.NEUTRAL),
                    "not a witch or solo neutral win");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aJiahaoPickWithoutTeamSeatsBlocksKillersOnlyWhileAlive(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity winner = loneWinner(stage, "rb_jiahao");
            ServerPlayerEntity killer = stage.cast.getLast();
            CheckWinCondition wins = CheckWinCondition.EVENT.invoker();
            check(wins.checkWin(stage.world, stage.game, GameFunctions.WinStatus.KILLERS).status()
                    == GameFunctions.WinStatus.KILLERS, "a pending winner does not block killers");
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.JIAHAO);
            CheckWinCondition.WinResult blocked = wins.checkWin(stage.world, stage.game, GameFunctions.WinStatus.KILLERS);
            check(blocked != null && blocked.status() == GameFunctions.WinStatus.NONE, "the Jiahao pick keeps playing");
            stage.game.markPlayerDead(killer.getUuid());
            CheckWinCondition.WinResult alone = wins.checkWin(stage.world, stage.game, GameFunctions.WinStatus.KILLERS);
            check(alone != null && alone.status() == GameFunctions.WinStatus.NEUTRAL && alone.winner() == winner,
                    "the Jiahao pick can represent the team alone");
            List<GameRoundEndComponent.RoundEndData> rows = new ArrayList<>();
            rows.add(new GameRoundEndComponent.RoundEndData(winner.getGameProfile(), RivalBladesRules.ROLE_ID,
                    GameRoundEndComponent.PlayerEndStatus.ALIVE, true));
            RivalBladesFactions.completeRoundEndRows(List.of(stage.world), rows, alone.status(), null);
            check(rows.getFirst().isWinner(), "the explicit Jiahao winner keeps the win without a native role row");
            ((GameWorldComponentAccessor) stage.game).sparkdlc$getDeadPlayers().remove(killer.getUuid());
            stage.game.markPlayerDead(winner.getUuid());
            check(wins.checkWin(stage.world, stage.game, GameFunctions.WinStatus.KILLERS).status()
                    == GameFunctions.WinStatus.KILLERS, "a dead Jiahao pick no longer blocks killers");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static ServerPlayerEntity pickBeside(Stage stage, Choice choice, Role ally, Identifier faction) {
        stage.join("rb_ally", ally, 2.0, 0.0, null);
        ServerPlayerEntity winner = stage.join("rb_pick", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
        RivalDuelService.pairRound(stage.world, stage.game);
        RivalDuelWorldComponent.KEY.get(stage.world).serverTick();
        RivalBladesVictoryInputs.chooseFaction(winner, choice);
        check(stage.game.getRole(winner) == SparkDlcRoles.rivalBlades()
                && faction.equals(SparkFactionApi.resolveEffectiveFaction(winner, stage.game)), "joined " + faction);
        check(RivalBladesPlayerComponent.KEY.get(winner).shields() == RivalBladesRules.WINNER_SHIELDS + 1
                && !RivalDuelWorldComponent.seesAll(winner), "one bonus shield, no neutral see-all");
        return winner;
    }

    /**
     * The killer pick makes a real Wathe Killer with 150 coins and no extra shield; an undecided winner wins nothing.
     * 选择杀手会成为真正的 Wathe 杀手，获得 150 金币，没有额外护盾；未选择的胜者什么也赢不到。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKillerPickBecomesARealKiller(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lone = loneWinner(stage, "rb_kilpick");
            check(!RivalBladesFactions.winsWith(RivalDuelWorldComponent.entry(lone), GameFunctions.WinStatus.PASSENGERS,
                    null), "pending wins nothing");
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.NONE);
            check(RivalDuelWorldComponent.phase(lone) == Phase.WON_PENDING, "NONE is refused");
            check(lone.getInventory().count(SparkDlcItems.tablet()) == 1
                    && lone.getInventory().count(SparkDlcItems.powerAscender()) == 0,
                    "the tablet is back from the win, no ascender before a valid pick");
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.KILLER);
            Duellist row = RivalDuelWorldComponent.entry(lone);
            check(row.phase() == Phase.WON_DECIDED && row.chosen() == Choice.KILLER, "decided killer: " + row);
            check(stage.game.getRole(lone) == WatheRoles.KILLER, "a real Killer: " + stage.game.getRole(lone));
            check(lone.isInvisible() && SparkTraitsApi.isKillerInteractionBlocked(lone),
                    "changing role to Killer still grants the escape");
            checkFactionKit(lone, Choice.KILLER);
            check(PlayerShopComponent.KEY.get(lone).getBalance() == RivalBladesRules.KILLER_CHOICE_COINS,
                    "150 coins: " + PlayerShopComponent.KEY.get(lone).getBalance());
            check(RivalBladesPlayerComponent.KEY.get(lone).shields() == RivalBladesRules.WINNER_SHIELDS, "no bonus shield");
            check(RivalBladesFactions.winsWith(row, GameFunctions.WinStatus.KILLERS, null)
                    && !RivalDuelWorldComponent.seesAll(lone), "wins with the killers, no see-all");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFactionPickGivesTenSecondsToEscapeButNotAttack(TestContext context) {
        Stage stage = new Stage(context);
        ServerWorldProperties clock = (ServerWorldProperties) stage.world.getLevelProperties();
        long start = stage.world.getTime();
        try {
            ServerPlayerEntity winner = loneWinner(stage, "rb_escape");
            ServerPlayerEntity other = stage.cast.getLast();
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.NONE);
            check(!winner.isInvisible() && !SparkTraitsApi.isKillerInteractionBlocked(winner), "no escape while pending");
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.CIVILIAN);
            StatusEffectInstance speed = winner.getStatusEffect(StatusEffects.SPEED);
            check(speed != null && speed.getAmplifier() == 2 && speed.getDuration() == 200, "Speed III for ten seconds");
            check(SparkTraitsApi.isLastEscapeActive(winner) && !SparkTraitsApi.hasLastEscapeGrayscale(winner),
                    "escape protection without lasting grayscale");
            int shields = RivalBladesPlayerComponent.KEY.get(winner).shields();
            GameFunctions.killPlayer(winner, true, other, GameConstants.DeathReasons.GUN);
            check(GameFunctions.isPlayerPlayingAndAlive(winner)
                    && RivalBladesPlayerComponent.KEY.get(winner).shields() == shields, "immune before shields");
            check(!other.isInvisible() && !SparkTraitsApi.isKillerInteractionBlocked(other), "only the winner escapes");
            BlockState door = Blocks.OAK_DOOR.getDefaultState();
            BlockPos pos = winner.getBlockPos().east();
            ItemStack blade = longblades(winner).getFirst();
            clock.setTime(start + 199);
            check(winner.isInvisible() && EntityCollisionExemptions.shouldCancelCollision(other, winner)
                    && door.getCollisionShape(stage.world, pos, ShapeContext.of(winner)).isEmpty(), "still passes through");
            check(SparkTraitsApi.blocksOrCancelsMeleeAttack(winner, other, blade)
                    && SparkTraitsApi.isRoleSkillBlocked(winner), "cannot strike or cast while invisible");
            RivalBladesVictoryInputs.chooseFaction(winner, Choice.KILLER);
            clock.setTime(start + 200);
            check(!winner.isInvisible() && !EntityCollisionExemptions.shouldCancelCollision(other, winner)
                    && !door.getCollisionShape(stage.world, pos, ShapeContext.of(winner)).isEmpty()
                    && !SparkTraitsApi.blocksWeaponAction(winner, blade) && !SparkTraitsApi.isRoleSkillBlocked(winner),
                    "the rejected second choice did not extend the escape");
        } finally {
            clock.setTime(start);
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKillerPickDoesNotDuplicateGearAcquiredWhilePending(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lone = loneWinner(stage, "rb_kit");
            // The tablet the win gave back now sits in the second row. / 胜出时补回的平板现在放在第二行。
            lone.getInventory().remove(stack -> stack.isOf(SparkDlcItems.tablet()), 64, lone.getInventory());
            lone.getInventory().setStack(27, new ItemStack(SparkDlcItems.tablet()));
            lone.setStackInHand(Hand.OFF_HAND, new ItemStack(SparkDlcItems.powerAscender()));
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.KILLER);
            check(stage.game.getRole(lone) == WatheRoles.KILLER, "the pick succeeded");
            checkFactionKit(lone, Choice.KILLER);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Owner 2026-12-12 / 所有者 2026-12-12 ----

    /**
     * A Rival Blades never drops the gun, in a duel or after a civilian pick: shooting an innocent with Wathe's revolver
     * is not punished, and Wathe's death drop keeps his guns on him. A Civilian still is and still drops.
     * 对立双刃永不掉枪，决斗中与选择平民后都是：用 Wathe 左轮射杀无辜者不受罚，Wathe 的死亡掉落也把他的枪留在他身上。平民仍会
     * 受罚、仍会掉枪。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRivalBladesNeverDropsTheGun(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity duellist = stage.join("rb_gun_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
            stage.join("rb_gun_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            ServerPlayerEntity victim = stage.join("rb_gun_c", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ServerPlayerEntity civilian = stage.join("rb_gun_d", WatheRoles.CIVILIAN, 0.0, -2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            ShouldPunishGunShooter.PunishResult plain =
                    ShouldPunishGunShooter.EVENT.invoker().shouldPunish(civilian, victim);
            check(plain == null || plain.shouldPunish(), "a Civilian is still punished");
            check(GameFunctions.shouldDropOnDeath(new ItemStack(WatheItems.REVOLVER), civilian),
                    "a Civilian's revolver still drops on death");
            checkKeepsTheGun(duellist, victim, "a duellist");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** The civilian pick keeps the gun too. / 选择平民后同样不掉枪。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCivilianPickNeverDropsTheGun(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity lone = loneWinner(stage, "rb_gun_civ");
            ServerPlayerEntity victim = stage.join("rb_gun_civ_v", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            RivalBladesVictoryInputs.chooseFaction(lone, Choice.CIVILIAN);
            check(RivalBladesFactions.choseCivilian(lone), "a civilian pick");
            checkKeepsTheGun(lone, victim, "the civilian pick");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * No Pig or Childish through the draw, locks, the partner seat or a live assignment.
     * 抽取、锁定、补位和局中换身份都不会让对立双刃带上猪或幼稚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRivalBladesNeverHasPigOrChildish(TestContext context) {
        Stage stage = new Stage(context);
        try {
            Role role = SparkDlcRoles.rivalBlades();
            ServerPlayerEntity lone = stage.join("rb_ch_lone", role, -2.0, 0.0, null);
            ServerPlayerEntity small = stage.join("rb_ch_small", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            ServerPlayerEntity pig = stage.join("rb_ch_pig", WatheRoles.CIVILIAN, 0.0, -2.0, null);
            List<Identifier> sizes = List.of(TraitIds.PIG, TraitIds.CHILDISH);
            TraitWorldComponent pool = new TraitWorldComponent(stage.world);
            pool.setTraitSlotRollChance(1.0F);
            List<Identifier> others = TraitRegistry.values().stream().map(Trait::id).filter(id -> !sizes.contains(id)).toList();
            check(TraitSelector.selectRandomTraits(stage.world, stage.game, pool, lone, new Random(1), 3, List.of(), others)
                    .isEmpty(), "a Blade rolls neither Pig nor Childish even as the only candidates");
            for (Identifier id : sizes) {
                Trait trait = TraitRegistry.get(id);
                check(!SparkTraitsApi.canLockTraitForRole(trait, role)
                        && SparkTraitsApi.canLockTraitForRole(trait, WatheRoles.CIVILIAN), "only civilians can lock it here: " + id);
            }
            check(!TraitRoleEligibility.canReceiveTrait(role, TraitRegistry.get(TraitIds.REFUGEE)),
                    "conditional settlement does not make a duellist eligible for Refugee");
            SparkTraitsApi.grantActiveTraitForRuntime(small, TraitIds.CHILDISH);
            SparkTraitsApi.grantActiveTraitForRuntime(pig, TraitIds.PIG);
            check(SparkTraitsApi.hasChildishBody(small) && SparkTraitsApi.hasPigBody(pig), "both civilians are resized");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            RivalDuelService.pairRound(stage.world, stage.game);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : List.of(small, pig)) {
                check(stage.game.getRole(player) == WatheRoles.CIVILIAN, "the partner seat skips resized civilians");
                stage.game.addRole(player, role);
                RoleAssigned.EVENT.invoker().assignRole(player, role);
                check(!SparkTraitsApi.hasActiveTrait(player, TraitIds.CHILDISH) && !SparkTraitsApi.hasChildishBody(player)
                        && !SparkTraitsApi.hasActiveTrait(player, TraitIds.PIG) && !SparkTraitsApi.hasPigBody(player),
                        "a new Blade returns to normal size");
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void checkKeepsTheGun(ServerPlayerEntity shooter, ServerPlayerEntity victim, String who) {
        shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
        ShouldPunishGunShooter.PunishResult result = ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, victim);
        check(result != null && !result.shouldPunish() && !result.hasCustomPunishment(),
                who + " is not punished for shooting an innocent");
        check(!GameFunctions.shouldDropOnDeath(new ItemStack(WatheItems.REVOLVER), shooter)
                && !GameFunctions.shouldDropOnDeath(new ItemStack(WatheItems.DERRINGER), shooter),
                who + " keeps his guns on death");
    }

    /**
     * 「角争」: 5 s of glow for participants on all sides, not Wraiths or living spectators; 45 s cooldown.
     * 「角争」：各阵营参战者发光 5 秒，冤魂和存活旁观者除外；冷却 45 秒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void jiaoZhengOnlyMarksParticipants(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity lone = stage.join("rb_jz", SparkDlcRoles.rivalBlades(), -2.0, 0.0, heard);
            ServerPlayerEntity killer = stage.join("rb_jz_k", WatheRoles.KILLER, 2.0, 0.0, null);
            ServerPlayerEntity cop = stage.join("rb_jz_v", WatheRoles.VIGILANTE, 0.0, 2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalDuelWorldComponent.KEY.get(stage.world).serverTick();
            ServerPlayerEntity wraith = stage.join("rb_jz_w", SparkDlcRoles.wraith(), 0.0, -2.0, null);
            WraithPlayerComponent.KEY.get(wraith).activate(WraithState.Alignment.GOOD);
            ServerPlayerEntity held = stage.join("rb_jz_held", WatheRoles.CIVILIAN, 2.0, 2.0, null);
            check(held.changeGameMode(GameMode.SPECTATOR) && GameFunctions.isPlayerPlayingAndAlive(held),
                    "a living participant held in spectator mode");
            check(!killer.hasStatusEffect(StatusEffects.GLOWING), "nobody glows yet");
            RivalBladesVictoryInputs.jiaoZheng(lone);
            check(!wraith.hasStatusEffect(StatusEffects.GLOWING), "Jiao Zheng must not mark an active Wraith");
            check(held.changeGameMode(GameMode.ADVENTURE) && !held.hasStatusEffect(StatusEffects.GLOWING),
                    "a released player must not carry a glow from spectator mode");
            for (ServerPlayerEntity player : List.of(lone, killer, cop)) {
                StatusEffectInstance glow = player.getStatusEffect(StatusEffects.GLOWING);
                check(glow != null && glow.getDuration() == RivalBladesRules.JIAO_ZHENG_GLOW_TICKS,
                        player.getName().getString() + " glows 5 s");
            }
            check(RivalBladesPlayerComponent.KEY.get(lone).jiaoZhengCooldownRemaining(stage.world.getTime())
                    == RivalBladesRules.JIAO_ZHENG_COOLDOWN_TICKS, "45 s cooldown");
            killer.removeStatusEffect(StatusEffects.GLOWING);
            RivalBladesVictoryInputs.jiaoZheng(lone);
            check(!killer.hasStatusEffect(StatusEffects.GLOWING)
                    && heard.contains(RivalDuelVictory.JIAO_ZHENG_COOLDOWN_KEY), "cooling down: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
        // The DUELING refusal: see below. / 决斗中的拒绝见下。
    }

    /** 「角争」 is refused while DUELING. / 决斗中「角争」被拒绝。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void jiaoZhengIsRefusedInADuel(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity first = stage.join("rb_jzd_a", SparkDlcRoles.rivalBlades(), -2.0, 0.0, heard);
            stage.join("rb_jzd_b", SparkDlcRoles.rivalBlades(), 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("rb_jzd_c", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            RivalDuelService.pairRound(stage.world, stage.game);
            RivalBladesVictoryInputs.jiaoZheng(first);
            check(!civilian.hasStatusEffect(StatusEffects.GLOWING)
                    && heard.contains(RivalDuelVictory.JIAO_ZHENG_REFUSED_KEY), "refused: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * In classic mode a winner's shield answers only after the default phase, so another protection's classic hook
     * (here a test saver standing in for Guardian Angel and the like) is asked first and the shield is kept; with no
     * such protection the shield answers.
     * 原模式下胜者的护盾只在默认阶段之后回应，因此其他保护的原模式钩子（此处用测试拯救代替守护天使等）先被询问，护盾得以保留；
     * 没有这类保护时由护盾回应。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherProtectionAnswersBeforeAWinnersShield(TestContext context) {
        Stage stage = new Stage(context);
        try {
            registerDefaultPhaseSaver();
            ServerPlayerEntity lone = loneWinner(stage, "rb_order");
            check(!BodyPoolCoverage.covers(lone), "the winner is off the pool (classic)");
            RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(lone);
            DEFAULT_PHASE_SAVED.add(lone.getUuid());
            GameFunctions.killPlayer(lone, true, null, GameConstants.DeathReasons.GENERIC);
            check(GameFunctions.isPlayerPlayingAndAlive(lone) && state.shields() == RivalBladesRules.WINNER_SHIELDS,
                    "the other protection answers and the shield is kept: " + state.shields());
            DEFAULT_PHASE_SAVED.remove(lone.getUuid());
            GameFunctions.killPlayer(lone, true, null, GameConstants.DeathReasons.GENERIC);
            check(GameFunctions.isPlayerPlayingAndAlive(lone) && state.shields() == RivalBladesRules.WINNER_SHIELDS - 1,
                    "with nothing else the shield answers: " + state.shields());
        } finally {
            DEFAULT_PHASE_SAVED.clear();
            stage.restore();
        }
        context.complete();
    }

    private static synchronized void registerDefaultPhaseSaver() {
        if (defaultSaverRegistered) {
            return;
        }
        defaultSaverRegistered = true;
        dev.doctor4t.wathe.api.event.KillPlayer.BEFORE.register((victim, killer, reason) ->
                DEFAULT_PHASE_SAVED.contains(victim.getUuid())
                        ? dev.doctor4t.wathe.api.event.KillPlayer.KillResult.cancel() : null);
    }

    private static ServerPlayerEntity loneWinner(Stage stage, String name) {
        ServerPlayerEntity lone = stage.join(name, SparkDlcRoles.rivalBlades(), -2.0, 0.0, null);
        stage.join(name + "_k", WatheRoles.KILLER, 2.0, 0.0, null);
        lone.giveItemStack(new ItemStack(SparkDlcItems.tablet()));
        RivalDuelService.pairRound(stage.world, stage.game);
        RivalDuelWorldComponent.KEY.get(stage.world).serverTick();
        check(RivalDuelWorldComponent.phase(lone) == Phase.WON_PENDING, "a pending winner");
        return lone;
    }

    private static void checkFactionKit(ServerPlayerEntity winner, Choice choice) {
        PlayerInventory inventory = winner.getInventory();
        check(inventory.count(SparkDlcItems.powerAscender()) == (choice == Choice.KILLER ? 1 : 0),
                choice + ": only the killer gets an ascender");
        check(inventory.count(SparkDlcItems.tablet()) == 1 && TabletAccess.carriesTablet(winner),
                choice + ": one usable tablet after the pick");
    }

    private static @Nullable EntityAttributeModifier attackSpeedModifier(ServerPlayerEntity player) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_SPEED);
        return speed == null ? null : speed.getModifier(RivalDuelClock.ATTACK_SPEED_MODIFIER_ID);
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
        int starting = stage.game.getAllPlayers().size() / 2;
        for (ServerPlayerEntity player : List.of(first, second)) {
            check(RivalBladesPlayerComponent.KEY.get(player).shields() == starting,
                    "shields = half the starting count " + starting + ": "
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
                TraitWorldComponent.KEY.get(world).lastEscape().onDeath(uuid);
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
