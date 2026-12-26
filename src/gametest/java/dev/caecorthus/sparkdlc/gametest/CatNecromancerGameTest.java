package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerExpiryService;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerProtection;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerSpeech;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerComponent;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerReviveService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules.ReviveVerdict;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatReviveWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ProfilelessChatMessageS2CPacket;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.command.MessageCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.TeamMsgCommand;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The 猫娘召唤师 Cat Necromancer and 猫娘杀手 Cat Killer (owner 2026-12-09, StarRailExpress crossover killers): their
 * registration (the Necromancer from 12 players, the Cat Killer never dealt), the revival's gates as pure rules, a
 * refused click that spends nothing, the accepted revival (the dead stands up as a Cat Killer in psycho mode for
 * Wathe's timer × 1.1 with 200 coins; the body, one pool revival and the 120 s cooldown are gone), the pool's
 * accounting, the forced-cooldown store, a click by any other role doing nothing, the Cat Killer's death when its psycho
 * mode ends (once, with its reason, and never for a psycho end caused by its own death or outside an ACTIVE round), the
 * protection in classic kills (its two-mode parity is {@code ModeParityGameTest}) and both shops.
 *
 * <p>The accepted revival is driven as the consent callback drives it: a fake dead player cannot receive the offer
 * screen, so the private accepted branch is reached by reflection (production keeps it private and the rules forbid a
 * test-only accessor), as {@code AnyHolderFiveItemsGameTest} does for the T-Virus.</p>
 *
 * <p>The harness is that of {@code MaidSakuyaGameTest}: real server players that never join, put into the world and
 * listed as online for the test's span, and a {@code finally} that puts every global back.</p>
 *
 * 猫娘召唤师与猫娘杀手（所有者 2026-12-09，StarRailExpress 联动杀手）：注册（召唤师 12 人起、猫娘杀手从不发放）、作为纯规则的复活
 * 门槛、被拒绝的点击不花费任何东西、被接受的复活（死者以猫娘杀手身份站起，狂暴时长为 Wathe 计时 × 1.1，200 金币；尸体、复活池中的
 * 一次与 120 秒冷却都已用掉）、复活池记账、强制冷却存储、其他任何职业的点击都不起作用、猫娘杀手狂暴结束即死亡（只死一次、带其死因，
 * 由其自身死亡或在 ACTIVE 回合之外引起的狂暴结束绝不致死）、原模式击杀中的保护（其双模式对照见 {@code ModeParityGameTest}），以及两个
 * 职业的商店。被接受的复活按确认回调的方式驱动：假死者收不到确认界面，因此通过反射进入私有的“已接受”分支（生产代码保持其私有，
 * 规则又禁止只为测试添加访问器），与 {@code AnyHolderFiveItemsGameTest} 对 T病毒的做法相同。测试支架沿用 {@code MaidSakuyaGameTest}。
 */
public final class CatNecromancerGameTest implements FabricGameTest {
    private static final String COOLDOWN_KEY = "message.sparkdlc.cat_necromancer.revive.cooldown";
    private static final String NO_REVIVES_KEY = "message.sparkdlc.cat_necromancer.revive.no_revives";
    private static final String NO_SLOT_KEY = "message.sparkdlc.cat_necromancer.revive.no_slot";
    private static final String FAILED_KEY = "message.sparkdlc.cat_necromancer.revive.failed";
    private static final String OFFER_UNAVAILABLE = "message.sparkdlc.revive_offer.unavailable";
    private static final String BROADCAST_KEY = "message.sparkdlc.cat_necromancer.broadcast";

    /** Every death Wathe committed while a {@link Stage} was open. / {@link Stage} 打开期间 Wathe 落定的每一次死亡。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- Registration / 注册 ----

    /**
     * Both are Wathe-native killers with StarRailExpress's numbers; the Necromancer is drawn only from 12 players, the
     * Cat Killer never.
     * 两者都是沿用 StarRailExpress 数值的 Wathe 原生杀手；召唤师 12 人起才抽取，猫娘杀手从不抽取。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bothAreKillersAndOnlyTheNecromancerIsDealt(TestContext context) {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (Role role : List.of(SparkDlcRoles.catNecromancer(), SparkDlcRoles.catKiller())) {
            check(WatheRoles.ROLES.contains(role) && !WatheRoles.SPECIAL_ROLES.contains(role), "an ordinary Wathe role");
            check(FactionIds.KILLER.equals(SparkFactionApi.resolveBaseFaction(role)) && role.canUseKiller()
                    && !role.isInnocent(), role.identifier() + " is a killer");
            check(role.getMoodType() == Role.MoodType.FAKE && role.getMaxSprintTime() < 0 && role.canSeeTime(),
                    role.identifier() + ": FAKE mood, unlimited sprint, sees the time");
        }
        check((SparkDlcRoles.catNecromancer().color() & 0xFFFFFF) == 0xFFAEC9
                && (SparkDlcRoles.catKiller().color() & 0xFFFFFF) == 0xFF508C, "StarRailExpress's colours");
        Role necromancer = SparkDlcRoles.catNecromancer();
        check(!necromancer.shouldAppear(new RoleSelectionContext(world, game, List.of(), 11, 2, 1, 1))
                        && necromancer.shouldAppear(new RoleSelectionContext(world, game, List.of(), 12, 2, 1, 1)),
                "the Necromancer is drawn from 12 players");
        for (int players : new int[]{1, 12, 24, 64}) {
            check(!SparkDlcRoles.catKiller().shouldAppear(new RoleSelectionContext(world, game, List.of(), players, 3, 1, 1)),
                    "the Cat Killer is never dealt (" + players + " players)");
        }
        context.complete();
    }

    // ---- Pure rules / 纯规则 ----

    /**
     * The revival's gates in order, the corpse rules, the killer slot, the killer side, the protection pair and the
     * expiry: no other role is inside any of them.
     * 按顺序的复活门槛、尸体规则、杀手名额、杀手方、保护的配对与到期：其他职业都不在其中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePureRulesKeepOtherRolesOut(TestContext context) {
        check(CatNecromancerRules.reviveVerdict(false, true, true, false, false, false, true, 5, true, false, true)
                == ReviveVerdict.PASS, "another role's click passes");
        check(CatNecromancerRules.reviveVerdict(true, false, true, false, false, false, true, 5, true, false, true)
                == ReviveVerdict.PASS, "outside an ACTIVE round");
        check(CatNecromancerRules.reviveVerdict(true, true, false, false, false, false, true, 5, true, false, true)
                == ReviveVerdict.PASS, "a dead Necromancer");
        for (int lock = 0; lock < 3; lock++) {
            check(CatNecromancerRules.reviveVerdict(true, true, true, lock == 0, lock == 1, lock == 2, true, 5, true,
                    false, true) == ReviveVerdict.PASS, "a swallowed, stunned or blocked Necromancer: " + lock);
        }
        check(CatNecromancerRules.reviveVerdict(true, true, true, false, false, false, false, 0, false, true, false)
                == ReviveVerdict.COOLING_DOWN, "the cooldown first");
        check(CatNecromancerRules.reviveVerdict(true, true, true, false, false, false, true, 0, false, true, false)
                == ReviveVerdict.NO_REVIVES, "then the pool");
        check(CatNecromancerRules.reviveVerdict(true, true, true, false, false, false, true, 1, false, true, false)
                == ReviveVerdict.NO_KILLER_SLOT, "then the slot");
        check(CatNecromancerRules.reviveVerdict(true, true, true, false, false, false, true, 1, true, true, false)
                == ReviveVerdict.FEARED, "then Fear");
        check(CatNecromancerRules.reviveVerdict(true, true, true, false, false, false, true, 1, true, false, false)
                == ReviveVerdict.INVALID_BODY, "the corpse last");
        check(CatNecromancerRules.reviveVerdict(true, true, true, false, false, false, true, 1, true, false, true)
                == ReviveVerdict.OFFER, "everything holds: the offer");

        check(CatNecromancerRules.revivableBody(true, true, true, true, false, true, false, false, false),
                "a real, visible, newest corpse of a dead spectating participant");
        for (int flaw = 0; flaw < 9; flaw++) {
            check(!CatNecromancerRules.revivableBody(flaw != 0, flaw != 1, flaw != 2, flaw != 3, flaw == 4, flaw != 5,
                    flaw == 6, flaw == 7, flaw == 8), "a flawed corpse is refused: " + flaw);
        }
        check(CatNecromancerRules.hasKillerSlot(1, 2) && !CatNecromancerRules.hasKillerSlot(2, 2)
                && !CatNecromancerRules.hasKillerSlot(0, 0), "fewer living killers than the round started with");
        check(CatNecromancerRules.readyTickAfterRevive(100L, 0L) == 100L + CatNecromancerRules.REVIVE_COOLDOWN_TICKS
                && CatNecromancerRules.readyTickAfterRevive(100L, 99_999L) == 99_999L, "120 s, never below a forced tick");

        check(CatNecromancerRules.isKillerSide(WatheRoles.KILLER) && CatNecromancerRules.isKillerSide(SparkDlcRoles.catKiller())
                        && CatNecromancerRules.isKillerSide(SparkDlcRoles.catNecromancer()),
                "Wathe's killer and both cat roles are killer-side");
        for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.VIGILANTE, SparkDlcRoles.maidSakuya(),
                SparkDlcRoles.rivalBlades())) {
            check(!CatNecromancerRules.isKillerSide(other), other.identifier() + " is not killer-side");
        }
        // Owner 2026-12-11: a Conscience Cat Killer (or Necromancer) is on the good side. / 善良猫娘杀手（或召唤师）算好人。
        check(CatNecromancerRules.isKillerSide(SparkDlcRoles.catKiller(), false)
                        && !CatNecromancerRules.isKillerSide(SparkDlcRoles.catKiller(), true)
                        && !CatNecromancerRules.isKillerSide(SparkDlcRoles.catNecromancer(), true)
                        && !CatNecromancerRules.isKillerSide(WatheRoles.CIVILIAN, false),
                "Conscience takes a killer role off the killer side");
        // Owner 2026-12-11: a Conscience Necromancer revives at any time, with the revivals she bought (75 coins each).
        // 所有者 2026-12-11：善良猫娘召唤师任何时候都能复活，使用她买下的复活次数（每次 75 金币）。
        check(CatNecromancerRules.hasKillerSlot(true, 2, 2) && CatNecromancerRules.hasKillerSlot(true, 0, 0)
                        && !CatNecromancerRules.hasKillerSlot(false, 2, 2) && CatNecromancerRules.hasKillerSlot(false, 1, 2),
                "a Conscience Necromancer needs no killer slot");
        check(CatNecromancerRules.availableRevives(true, 5, 0) == 0
                        && CatNecromancerRules.availableRevives(true, 0, 2) == 2
                        && CatNecromancerRules.availableRevives(false, 3, 7) == 3
                        && CatNecromancerRules.CONSCIENCE_REVIVE_PRICE == 75,
                "a Conscience Necromancer uses her bought revivals, never the pool");

        Role cat = SparkDlcRoles.catKiller();
        Role necro = SparkDlcRoles.catNecromancer();
        check(CatKillerProtection.spares(cat, necro), "a Cat Killer spares a Cat Necromancer");
        check(!CatKillerProtection.spares(cat, WatheRoles.KILLER) && !CatKillerProtection.spares(cat, cat)
                        && !CatKillerProtection.spares(cat, WatheRoles.CIVILIAN)
                        && !CatKillerProtection.spares(WatheRoles.KILLER, necro)
                        && !CatKillerProtection.spares(necro, necro) && !CatKillerProtection.spares(null, necro),
                "and nobody else spares anyone");

        check(CatKillerRules.expires(true, true, true, 0), "a living Cat Killer without psycho dies");
        check(!CatKillerRules.expires(false, true, true, 0) && !CatKillerRules.expires(true, false, true, 0)
                && !CatKillerRules.expires(true, true, false, 0) && !CatKillerRules.expires(true, true, true, 1),
                "anyone else, outside ACTIVE, the dead and a running psycho do not");
        check(CatKillerRules.psychoTicks(1000) == 1100, "Wathe's timer × 1.1");
        context.complete();
    }

    // ---- Revival / 复活 ----

    /**
     * The accepted revival: a dead Civilian's newest corpse, one pool revival and a free killer slot. The click sends
     * the offer (a fake player cannot receive it: "unavailable") and spends nothing; the accepted branch raises the
     * dead as a Cat Killer: alive, the Cat Killer role, Wathe's psycho running for the scaled ticks with its bat, 200
     * coins and a lockpick-only shop; the body is gone, the pool spent, the 120 s cooldown set, and every player of the
     * world hears the line.
     * 被接受的复活：死去平民最新的尸体、复活池中有一次、有空余杀手名额。点击发出邀请（假玩家收不到：“无法发出”），不花费任何东西；
     * “已接受”分支让死者以猫娘杀手身份站起：存活、猫娘杀手身份、Wathe 狂暴以缩放后的刻数运行并带球棒、200 金币、只卖开锁器的商店；
     * 尸体消失、复活池已用、120 秒冷却已设置，世界里每名玩家都收到提示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAcceptedRevivalRaisesACatKillerInPsychoMode(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            List<String> bystanderHeard = new ArrayList<>();
            ServerPlayerEntity necro = stage.join("cn_necro", SparkDlcRoles.catNecromancer(), -1.0, 0.0, heard);
            ServerPlayerEntity dead = stage.join("cn_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            ServerPlayerEntity bystander = stage.join("cn_by", WatheRoles.CIVILIAN, 0.0, 3.0, bystanderHeard);
            stage.game.setStartingKillerCount(2);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(stage.world);
            check(pool.available() == 0, "a Civilian's death adds no revival");
            pool.add();

            ActionResult offered = CatNecromancerReviveService.tryRevive(necro, body);
            check(offered == ActionResult.FAIL && heard.contains(OFFER_UNAVAILABLE) && pool.available() == 1
                            && CatNecromancerComponent.KEY.get(necro).reviveReadyTick() == 0L
                            && stage.game.isPlayerDead(dead.getUuid()) && !body.isRemoved(),
                    "the click reaches the consent step and spends nothing: " + offered + " " + heard);

            heard.clear();
            long now = stage.world.getTime();
            check(acceptedRevival(necro, body) == ActionResult.SUCCESS, "the accepted revival succeeds: " + heard);
            check(GameFunctions.isPlayerPlayingAndAlive(dead) && !dead.isSpectator(), "the dead player lives again");
            check(stage.game.getRole(dead) == SparkDlcRoles.catKiller(), "as a Cat Killer: " + stage.game.getRole(dead));
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(dead);
            check(psycho.getPsychoTicks() == CatKillerRules.psychoTicks(GameConstants.PSYCHO_TIMER),
                    "psycho for Wathe's timer × 1.1: " + psycho.getPsychoTicks());
            check(count(dead, WatheItems.BAT) == 1, "with Wathe's bat");
            check(PlayerShopComponent.KEY.get(dead).getBalance() == CatKillerRules.REVIVE_BALANCE,
                    "200 coins: " + PlayerShopComponent.KEY.get(dead).getBalance());
            check(body.isRemoved() && stage.bodiesOf(dead).isEmpty(), "the corpse is gone");
            check(pool.available() == 0, "one revival spent");
            check(CatNecromancerComponent.KEY.get(necro).reviveCooldownRemaining(now)
                    == CatNecromancerRules.REVIVE_COOLDOWN_TICKS, "the 120 s cooldown");
            check(bystanderHeard.contains(BROADCAST_KEY) && heard.contains(BROADCAST_KEY),
                    "every player hears the line: " + bystanderHeard);
            check(stage.game.getRole(necro) == SparkDlcRoles.catNecromancer(), "the Necromancer's role is untouched");
            check(stage.game.getRole(bystander) == WatheRoles.CIVILIAN, "and so is a bystander's");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Refusals spend nothing and say nothing about the corpse's owner: a cooling-down Necromancer, an empty pool, a
     * full killer slot and a corpse whose owner is alive again each get their line; the dead stays dead, the pool and
     * the cooldown are unchanged. A role assignment clears the cooldown.
     * 拒绝不花费任何东西，也不透露尸体主人的任何信息：冷却中的召唤师、空的复活池、已满的杀手名额、主人已复活的尸体各得到对应提示；
     * 死者仍是死的，复活池与冷却不变。身份分配会清空冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusalsSpendNothing(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity necro = stage.join("cr_necro", SparkDlcRoles.catNecromancer(), -1.0, 0.0, heard);
            ServerPlayerEntity dead = stage.join("cr_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(stage.world);
            CatNecromancerComponent state = CatNecromancerComponent.KEY.get(necro);
            long now = stage.world.getTime();

            // Cooling down. / 冷却中。
            stage.game.setStartingKillerCount(2);
            pool.add();
            state.setReviveReadyTick(now + 200L);
            check(CatNecromancerReviveService.tryRevive(necro, body) == ActionResult.FAIL && heard.contains(COOLDOWN_KEY),
                    "a cooling-down Necromancer is told so: " + heard);
            check(state.reviveReadyTick() == now + 200L && pool.available() == 1, "and spends nothing");
            RoleAssigned.EVENT.invoker().assignRole(necro, SparkDlcRoles.catNecromancer());
            check(state.reviveReadyTick() == 0L, "a role assignment clears the cooldown");

            // An empty pool. / 复活池为空。
            heard.clear();
            pool.clear();
            check(CatNecromancerReviveService.tryRevive(necro, body) == ActionResult.FAIL && heard.contains(NO_REVIVES_KEY),
                    "an empty pool is told so: " + heard);

            // A full killer slot: the Necromancer alone is as many killers as the round started with.
            // 杀手名额已满：仅召唤师一人就等于本局开局杀手数。
            heard.clear();
            pool.add();
            stage.game.setStartingKillerCount(1);
            check(CatNecromancerReviveService.tryRevive(necro, body) == ActionResult.FAIL && heard.contains(NO_SLOT_KEY),
                    "a full killer slot is told so: " + heard);
            stage.game.setStartingKillerCount(2);

            // A corpse whose owner lives again: the generic line. / 主人已复活的尸体：通用提示。
            heard.clear();
            stage.alive(dead);
            check(CatNecromancerReviveService.tryRevive(necro, body) == ActionResult.FAIL && heard.contains(FAILED_KEY)
                            && !heard.contains(OFFER_UNAVAILABLE), "an unusable corpse gets the generic line: " + heard);
            check(pool.available() == 1 && state.reviveReadyTick() == 0L && !body.isRemoved()
                    && stage.game.getRole(dead) == WatheRoles.CIVILIAN, "nothing was spent by any refusal");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Any other role's click on a corpse does nothing (Wathe's killer, a Civilian, the Cat Killer), and the
     * Necromancer's own click with an item in hand or on the plain {@code interact} packet passes, so an item used on a
     * body is never swallowed; only the {@code interactAt} click with an empty hand is hers.
     * 其他任何职业点击尸体都不起作用（Wathe 杀手、平民、猫娘杀手）；召唤师手持物品的点击或普通 {@code interact} 数据包也放行，因此
     * 对尸体使用的物品永远不会被吞掉；只有空手的 {@code interactAt} 点击属于她。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void otherClicksOnACorpseDoNothing(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity dead = stage.join("co_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(stage.world);
            // Room for every killer-side player of this test (Wathe's killer, the Cat Killer, the Necromancer).
            // 为本测试的每名杀手方玩家（Wathe 杀手、猫娘杀手、召唤师）留足名额。
            stage.game.setStartingKillerCount(4);
            pool.add();
            EntityHitResult hit = new EntityHitResult(body);
            int n = 0;
            for (Role other : List.of(WatheRoles.KILLER, WatheRoles.CIVILIAN, SparkDlcRoles.catKiller())) {
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity player = stage.join("co_" + n++, other, -1.0, n, heard);
                check(CatNecromancerReviveService.tryRevive(player, body) == ActionResult.PASS
                                && useEntity(player, body, hit) == ActionResult.PASS && heard.isEmpty(),
                        other.identifier() + "'s click does nothing: " + heard);
            }
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity necro = stage.join("co_necro", SparkDlcRoles.catNecromancer(), -1.0, -1.0, heard);
            check(useEntity(necro, body, null) == ActionResult.PASS && heard.isEmpty(),
                    "the plain interact packet of her click passes");
            necro.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.tVirus()));
            check(useEntity(necro, body, hit) == ActionResult.PASS && heard.isEmpty(),
                    "an item in her hand is left to its own use on the body");
            necro.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            check(useEntity(necro, body, hit) == ActionResult.FAIL && heard.contains(OFFER_UNAVAILABLE),
                    "her empty-handed interactAt click asks the dead: " + heard);
            check(pool.available() == 1 && stage.game.isPlayerDead(dead.getUuid()) && !body.isRemoved(),
                    "nothing was spent");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Pool and cooldown store / 复活池与冷却存储 ----

    /**
     * The pool gains one for each killer-side death in an ACTIVE round (Wathe's killer, a Cat Killer, an Impostor),
     * none for anyone else, and the round boundary clears it.
     * ACTIVE 回合中每死一名杀手方玩家（Wathe 杀手、猫娘杀手、内鬼）复活池加一，其他人的死亡不加；回合边界清空它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePoolCountsKillerDeaths(TestContext context) {
        Stage stage = new Stage(context);
        try {
            CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(stage.world);
            check(pool.available() == 0, "an empty pool to begin with");
            int n = 0;
            for (Role role : List.of(WatheRoles.CIVILIAN, WatheRoles.VIGILANTE, SparkDlcRoles.maidSakuya(),
                    SparkDlcRoles.rivalBlades())) {
                ServerPlayerEntity player = stage.join("cp_o" + n++, role, 0.0, n, null);
                GameFunctions.killPlayer(player, true, null, GameConstants.DeathReasons.GUN);
            }
            check(pool.available() == 0, "no revival for the deaths of other sides: " + pool.available());
            ServerPlayerEntity killer = stage.join("cp_killer", WatheRoles.KILLER, -2.0, 0.0, null);
            GameFunctions.killPlayer(killer, true, null, GameConstants.DeathReasons.GUN);
            ServerPlayerEntity cat = stage.join("cp_cat", SparkDlcRoles.catKiller(), -2.0, 2.0, null);
            GameFunctions.killPlayer(cat, true, null, GameConstants.DeathReasons.GUN);
            check(pool.available() == 2, "one each for a killer and a Cat Killer: " + pool.available());
            ServerPlayerEntity impostor = stage.join("cp_impostor", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            SparkTraitsApi.grantActiveTraitForRuntime(impostor, TraitIds.IMPOSTOR);
            GameFunctions.killPlayer(impostor, true, null, GameConstants.DeathReasons.GUN);
            check(pool.available() == 3, "an Impostor's death adds one revival: " + pool.available());
            invokeStatic(CatNecromancerReviveService.class, "clearPool", new Class<?>[]{World.class}, stage.world);
            check(pool.available() == 0, "the round boundary clears the pool");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The forced-cooldown store {@code sparkdlc:cat_necromancer_revive} is a Cat Necromancer's slot only, with the 120 s
     * nominal, and a forced cooldown raises her ready tick.
     * 强制冷却存储 {@code sparkdlc:cat_necromancer_revive} 只是猫娘召唤师的槽位，标准冷却 120 秒，强制冷却会推后她的就绪刻。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedCooldownStoreIsHersAlone(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity necro = stage.join("cf_necro", SparkDlcRoles.catNecromancer(), -2.0, 0.0, null);
            CooldownSlot slot = ForcedCooldowns.slots(necro, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> CatNecromancerRules.REVIVE_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("the Cat Necromancer has the revival slot"));
            check(slot.nominalTicks().orElse(-1) == CatNecromancerRules.REVIVE_COOLDOWN_TICKS, "a 120 s nominal");
            int n = 0;
            for (Role other : List.of(WatheRoles.KILLER, WatheRoles.CIVILIAN, SparkDlcRoles.catKiller())) {
                ServerPlayerEntity player = stage.join("cf_" + n++, other, 2.0, n, null);
                check(ForcedCooldowns.slots(player, CooldownKind.ROLE_SKILL).stream()
                                .noneMatch(candidate -> CatNecromancerRules.REVIVE_SKILL_ID.equals(candidate.id())),
                        other.identifier() + " has no such slot");
            }
            check(ForcedCooldowns.raise(necro, slot, 600), "a forced cooldown writes");
            check(CatNecromancerComponent.KEY.get(necro).reviveCooldownRemaining(stage.world.getTime()) == 600,
                    "and raises the ready tick");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Cat Killer mute / 猫娘杀手禁言 ----

    /**
     * A living Cat Killer cannot speak (owner 2026-12-12): its chat line is refused with the action-bar line, and so
     * are its {@code /msg} and {@code /teammsg} lines, which vanilla delivers past Fabric's command-message event (a
     * killer's whisper still arrives); a killer, a civilian and a dead Cat Killer are not muted.
     * 存活的猫娘杀手不能说话（所有者 2026-12-12）：其聊天被拒绝并收到动作栏提示，原版绕过 Fabric 指令消息事件直接投递的
     * {@code /msg} 与 {@code /teammsg} 同样被拒绝（杀手的私聊仍能送达）；杀手、平民与死亡的猫娘杀手不被禁言。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLivingCatKillerCannotSpeak(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity cat = stage.join("cm_cat", SparkDlcRoles.catKiller(), -2.0, 0.0, heard);
            ServerPlayerEntity killer = stage.join("cm_killer", WatheRoles.KILLER, 2.0, 0.0, null);
            List<String> civilianHeard = new ArrayList<>();
            ServerPlayerEntity civilian = stage.join("cm_civilian", WatheRoles.CIVILIAN, 0.0, 2.0, civilianHeard);
            check(CatKillerSpeech.isMuted(cat), "a living Cat Killer is muted");
            check(!CatKillerSpeech.isMuted(killer) && !CatKillerSpeech.isMuted(civilian) && !CatKillerSpeech.isMuted(null),
                    "nobody else is");
            boolean allowed = ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(
                    SignedMessage.ofUnsigned(cat.getUuid(), "meow"), cat, MessageType.params(MessageType.CHAT, cat));
            check(!allowed && heard.contains(CatKillerSpeech.MUTED_KEY), "its chat line is refused, and it is told: "
                    + heard);
            // /msg, /tell, /w and /teammsg, /tm end in these two vanilla bodies. / 私聊与队伍消息都终于这两个原版方法体。
            heard.clear();
            whisper(cat, civilian);
            check(!civilianHeard.contains(CHAT_LINE) && heard.contains(CatKillerSpeech.MUTED_KEY),
                    "its whisper never arrives, and it is told: " + civilianHeard + " / " + heard);
            heard.clear();
            teamMessage(cat, civilian);
            check(!civilianHeard.contains(CHAT_LINE) && heard.contains(CatKillerSpeech.MUTED_KEY),
                    "nor does its team message: " + civilianHeard + " / " + heard);
            whisper(killer, civilian);
            check(civilianHeard.contains(CHAT_LINE), "a killer's whisper still arrives: " + civilianHeard);
            GameFunctions.killPlayer(cat, true, null, GameConstants.DeathReasons.GUN);
            check(!CatKillerSpeech.isMuted(cat), "a dead Cat Killer is a spectator like any other");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Cat Killer expiry / 猫娘杀手到期 ----

    /**
     * A living Cat Killer whose psycho mode ends dies once, of {@code sparkdlc:cat_killer_expired}, with no killer. One
     * killed while in psycho (the kill stops the psycho first) dies once, of its real death; one whose psycho ends
     * outside an ACTIVE round lives; Wathe's killer whose psycho ends lives.
     * 狂暴结束的存活猫娘杀手只死一次，死因 {@code sparkdlc:cat_killer_expired}，没有击杀者。狂暴中被杀的（击杀先停止狂暴）只死一次，
     * 死于真正的死因；在 ACTIVE 回合之外狂暴结束的存活；狂暴结束的 Wathe 杀手存活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCatKillerDiesOnceWhenItsPsychoEnds(TestContext context) {
        Stage stage = new Stage(context);
        try {
            MinecraftServer server = stage.world.getServer();
            ServerPlayerEntity expiring = stage.join("ce_exp", SparkDlcRoles.catKiller(), 0.0, 0.0, null);
            startPsycho(expiring);
            PlayerPsychoComponent.KEY.get(expiring).stopPsycho();
            settle(server);
            check(!GameFunctions.isPlayerPlayingAndAlive(expiring), "the Cat Killer died when its psycho ended");
            List<Kill> deaths = KILLS.stream().filter(kill -> kill.victim() == expiring).toList();
            check(deaths.size() == 1 && SparkDlcDeathReasons.CAT_KILLER_EXPIRED.equals(deaths.get(0).reason())
                    && deaths.get(0).killer() == null, "once, of the expiry, with no killer: " + deaths);

            ServerPlayerEntity knifed = stage.join("ce_knifed", SparkDlcRoles.catKiller(), 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("ce_civ", WatheRoles.CIVILIAN, 2.0, 2.0, null);
            startPsycho(knifed);
            PlayerPsychoComponent.KEY.get(knifed).setArmour(0);
            GameFunctions.killPlayer(knifed, true, civilian, GameConstants.DeathReasons.KNIFE);
            settle(server);
            List<Kill> knifeDeaths = KILLS.stream().filter(kill -> kill.victim() == knifed).toList();
            check(!GameFunctions.isPlayerPlayingAndAlive(knifed) && knifeDeaths.size() == 1
                            && GameConstants.DeathReasons.KNIFE.equals(knifeDeaths.get(0).reason()),
                    "a Cat Killer killed in psycho dies once, of the knife: " + knifeDeaths);

            ServerPlayerEntity resting = stage.join("ce_rest", SparkDlcRoles.catKiller(), -2.0, 0.0, null);
            startPsycho(resting);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            PlayerPsychoComponent.KEY.get(resting).stopPsycho();
            settle(server);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(resting), "a psycho ending outside an ACTIVE round kills nobody");

            ServerPlayerEntity killer = stage.join("ce_killer", WatheRoles.KILLER, -2.0, 2.0, null);
            startPsycho(killer);
            PlayerPsychoComponent.KEY.get(killer).stopPsycho();
            settle(server);
            check(GameFunctions.isPlayerPlayingAndAlive(killer), "Wathe's killer outlives its psycho mode");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Protection (classic kills) / 保护（原模式击杀） ----

    /**
     * Without Conscience a Cat Killer's kill of a Cat Necromancer is refused; its kill of anyone else and anyone else's
     * kill of a Cat Necromancer land. (Both damage modes: {@code ModeParityGameTest}.)
     * 不带善良的猫娘杀手对猫娘召唤师的击杀被拒绝；它对其他任何人的击杀、以及其他任何人对猫娘召唤师的击杀照常落定。（两种伤害模式见
     * {@code ModeParityGameTest}。）
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCatKillerWithoutConscienceSparesTheNecromancer(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity cat = stage.join("ck_cat", SparkDlcRoles.catKiller(), 0.0, 0.0, null);
            ServerPlayerEntity necro = stage.join("ck_necro", SparkDlcRoles.catNecromancer(), 2.0, 0.0, null);
            GameFunctions.killPlayer(necro, true, cat, GameConstants.DeathReasons.KNIFE);
            check(GameFunctions.isPlayerPlayingAndAlive(necro), "the Cat Killer's knife spares the Necromancer");
            GameFunctions.killPlayer(necro, true, cat, GameConstants.DeathReasons.GUN);
            check(GameFunctions.isPlayerPlayingAndAlive(necro), "and so does its gun");

            ServerPlayerEntity civilian = stage.join("ck_civ", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            GameFunctions.killPlayer(civilian, true, cat, GameConstants.DeathReasons.KNIFE);
            check(!GameFunctions.isPlayerPlayingAndAlive(civilian), "the Cat Killer kills a Civilian");
            ServerPlayerEntity killer = stage.join("ck_killer", WatheRoles.KILLER, -2.0, 0.0, null);
            GameFunctions.killPlayer(necro, true, killer, GameConstants.DeathReasons.KNIFE);
            check(!GameFunctions.isPlayerPlayingAndAlive(necro), "anyone else's kill of the Necromancer lands");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConscienceCatCanBatOnlyTheOpposingNecromancer(TestContext context) throws ReflectiveOperationException {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity cat = stage.join("cb_cat", SparkDlcRoles.catKiller(), 0.0, 0.0, null);
            ServerPlayerEntity ally = stage.join("cb_ally", SparkDlcRoles.catNecromancer(), -2.0, 0.0, null);
            ServerPlayerEntity enemy = stage.join("cb_enemy", SparkDlcRoles.catNecromancer(), 2.0, 0.0, null);
            SparkTraitsApi.grantActiveTraitForRuntime(cat, TraitIds.CONSCIENCE);
            SparkTraitsApi.grantActiveTraitForRuntime(ally, TraitIds.CONSCIENCE);
            startPsycho(cat);
            cat.setStackInHand(Hand.MAIN_HAND, WatheItems.BAT.getDefaultStack());
            Field charge = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            charge.setAccessible(true);
            charge.setInt(cat, 100);
            cat.attack(ally);
            check(GameFunctions.isPlayerPlayingAndAlive(ally), "the bat spares a Conscience Necromancer");
            charge.setInt(cat, 100);
            cat.attack(enemy);
            check(KILLS.contains(new Kill(enemy, cat, GameConstants.DeathReasons.BAT)),
                    "a Conscience Cat Killer's bat kills a Necromancer without Conscience");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Shops / 商店 ----

    /**
     * Both shops keep Wathe's lockpick price and stock of one. Only the Necromancer also sells the static rope
     * deployer (owner 2026-12-22). Wathe's killer keeps its whole shop.
     * 两个商店都保留 Wathe 开锁器的原价和一件库存，只有召唤师还卖包芯静力绳放置器（所有者 2026-12-22）。Wathe 杀手的商店保持完整。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bothShopsSellTheLockpickButOnlyTheNecromancerSellsTheDeployer(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity killer = stage.join("cs_killer", WatheRoles.KILLER, 0.0, 2.0, null);
            List<ShopEntry> killerShop = ShopUtils.getShopEntriesForPlayer(killer);
            ShopEntry watheLockpick = killerShop.stream().filter(entry -> "lockpick".equals(entry.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("Wathe's killer shop has its lockpick"));
            int base = watheLockpick.price();
            check(killerShop.size() > 2 && killerShop.stream().anyMatch(entry -> "knife".equals(entry.id()))
                            && killerShop.stream().anyMatch(entry -> StaticRopeRules.SHOP_ENTRY_ID.equals(entry.id())),
                    "Wathe's killer keeps its whole shop: " + killerShop.stream().map(ShopEntry::id).toList());

            ServerPlayerEntity necro = stage.join("cs_necro", SparkDlcRoles.catNecromancer(), -2.0, 0.0, null);
            ServerPlayerEntity cat = stage.join("cs_cat", SparkDlcRoles.catKiller(), 2.0, 0.0, null);
            check(base == 50, "Wathe's lockpick costs 50: " + base);
            checkLockpickShop(necro, List.of(CatNecromancerRules.LOCKPICK_ENTRY_ID, StaticRopeRules.SHOP_ENTRY_ID),
                    base, watheLockpick);
            checkLockpickShop(cat, List.of(CatKillerRules.LOCKPICK_ENTRY_ID), base, watheLockpick);

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(necro);
            shop.initializeShop(ShopUtils.getShopEntriesForPlayer(necro));
            shop.setBalance(100);
            shop.tryBuy(0);
            check(shop.getBalance() == 100 - base
                    && count(necro, WatheItems.LOCKPICK) == 1, "a lockpick for its price: " + shop.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Owner 2026-12-11: a Conscience Necromancer's shop adds a 75-coin revival row and each buy is one revival of her
     * own. With an empty pool and no killer slot left (a living killer, one starting killer) she still raises the dead,
     * spends her own revival (the pool is untouched), and the Cat Killer stands up holding Conscience.
     * 所有者 2026-12-11：善良猫娘召唤师的商店多一个 75 金币的复活条目，每买一次就是她自己的一次复活。复活池为空、也没有空余杀手
     * 名额（一名存活杀手、开局一名杀手）时她仍能复活死者，花费她自己的次数（复活池不变），猫娘杀手站起时带善良。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConscienceNecromancerBuysHerRevivalsAndPassesConscienceOn(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity necro = stage.join("cc_necro", SparkDlcRoles.catNecromancer(), -1.0, 0.0, null);
            stage.join("cc_killer", WatheRoles.KILLER, 0.0, 3.0, null);
            ServerPlayerEntity dead = stage.join("cc_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            stage.game.setStartingKillerCount(1);
            SparkTraitsApi.grantActiveTraitForRuntime(necro, TraitIds.CONSCIENCE);
            check(SparkTraitsApi.hasActiveTrait(necro, TraitIds.CONSCIENCE), "the Necromancer holds Conscience");

            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(necro);
            List<String> ids = entries.stream().map(ShopEntry::id).toList();
            check(ids.equals(List.of(CatNecromancerRules.LOCKPICK_ENTRY_ID, CatNecromancerRules.CONSCIENCE_REVIVE_ENTRY_ID))
                    && entries.get(1).price() == CatNecromancerRules.CONSCIENCE_REVIVE_PRICE,
                    "the lockpick, then the 75-coin revival: " + ids);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(necro);
            shop.initializeShop(entries);
            shop.setBalance(100);
            shop.tryBuy(1);
            CatNecromancerComponent state = CatNecromancerComponent.KEY.get(necro);
            check(shop.getBalance() == 100 - CatNecromancerRules.CONSCIENCE_REVIVE_PRICE && state.boughtRevives() == 1,
                    "one revival bought: balance " + shop.getBalance() + ", bought " + state.boughtRevives());

            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(stage.world);
            check(pool.available() == 0, "the shared pool is empty");
            check(acceptedRevival(necro, body) == ActionResult.SUCCESS,
                    "no pool and no killer slot, yet the revival succeeds");
            check(stage.game.getRole(dead) == SparkDlcRoles.catKiller()
                            && SparkTraitsApi.hasActiveTrait(dead, TraitIds.CONSCIENCE),
                    "the Cat Killer holds Conscience: " + SparkTraitsApi.getActiveTraitIds(dead));
            check(state.boughtRevives() == 0 && pool.available() == 0, "her own revival was spent, not the pool");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void checkLockpickShop(ServerPlayerEntity player, List<String> expected, int price,
                                          ShopEntry watheLockpick) {
        List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(player);
        List<String> ids = entries.stream().map(ShopEntry::id).toList();
        check(ids.equals(expected), "expected " + expected + ", got " + ids);
        ShopEntry row = entries.get(0);
        check(row.price() == price && row.stack().isOf(WatheItems.LOCKPICK)
                        && row.maxStock() == watheLockpick.maxStock(),
                "the lockpick at " + price + ": " + row.id() + " " + row.price() + " stock " + row.maxStock());
    }

    // ---- Helpers / 辅助 ----

    private static void startPsycho(ServerPlayerEntity player) {
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        check(psycho.startPsycho(PsychoType.PUBLIC) && psycho.getPsychoTicks() > 0, "the psycho mode starts");
    }

    private static void settle(MinecraftServer server) {
        invokeStatic(CatKillerExpiryService.class, "settle", new Class<?>[]{MinecraftServer.class}, server);
    }

    private static ActionResult acceptedRevival(ServerPlayerEntity user, PlayerBodyEntity body) {
        return (ActionResult) invoke(CatNecromancerReviveService.class, "handle",
                new Class<?>[]{ServerPlayerEntity.class, PlayerBodyEntity.class, boolean.class}, user, body, true);
    }

    private static ActionResult useEntity(ServerPlayerEntity player, PlayerBodyEntity body, @Nullable EntityHitResult hit) {
        return (ActionResult) invoke(CatNecromancerReviveService.class, "onUseEntity",
                new Class<?>[]{PlayerEntity.class, World.class, Hand.class, Entity.class, EntityHitResult.class},
                player, player.getWorld(), Hand.MAIN_HAND, body, hit);
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Vanilla's {@code /msg} body (private, so by reflection). / 原版 {@code /msg} 的方法体（私有，因此通过反射）。 */
    private static void whisper(ServerPlayerEntity sender, ServerPlayerEntity target) {
        invokeStatic(MessageCommand.class, "execute",
                new Class<?>[]{ServerCommandSource.class, Collection.class, SignedMessage.class},
                sender.getCommandSource(), List.of(target), SignedMessage.ofUnsigned(sender.getUuid(), "meow"));
    }

    /**
     * Vanilla's {@code /teammsg} body, to an unregistered team of the two (private, so by reflection).
     * 原版 {@code /teammsg} 的方法体，发往两人组成的未注册队伍（私有，因此通过反射）。
     */
    private static void teamMessage(ServerPlayerEntity sender, ServerPlayerEntity recipient) {
        Team team = new Team(sender.getServerWorld().getScoreboard(), "sparkdlc_cm_team");
        invokeStatic(TeamMsgCommand.class, "execute",
                new Class<?>[]{ServerCommandSource.class, Entity.class, Team.class, List.class, SignedMessage.class},
                sender.getCommandSource(), sender, team, List.of(sender, recipient),
                SignedMessage.ofUnsigned(sender.getUuid(), "meow"));
    }

    private static void invokeStatic(Class<?> owner, String name, Class<?>[] types, Object... args) {
        invoke(owner, name, types, args);
    }

    /**
     * A private or package-private body of a role service; reflection, since production keeps it so and the rules
     * forbid a test-only accessor. / 职业服务的私有或包私有方法体；生产代码保持如此，规则又禁止只为测试添加访问器，因此通过反射调用。
     */
    private static Object invoke(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name + " is gone; update this test", e);
        }
    }

    /**
     * One faked running round in classic mode and its cast. Everything it changes is put back in {@link #restore}.
     * 一场原模式下伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final HealthModeComponent mode;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int startingKillersBefore;
        private final int psychosBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            startingKillersBefore = game.getStartingKillerCount();
            psychosBefore = game.getPsychosActive();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            CatReviveWorldComponent.KEY.get(world).clear();
            startRecording();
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

        /** Takes a player off Wathe's dead list. / 把玩家移出 Wathe 的死亡名单。 */
        void alive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the player is alive again");
        }

        PlayerBodyEntity bodyOf(ServerPlayerEntity player) {
            List<PlayerBodyEntity> bodies = bodiesOf(player);
            check(bodies.size() == 1, "one corpse of " + player.getGameProfile().getName() + ": " + bodies.size());
            return bodies.get(0);
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                    corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                // Unlisted first, so the expiry this psycho end notes finds nobody to kill.
                // 先移出在线名单，使这次狂暴结束所记下的到期找不到可杀的人。
                online.remove(uuid, player);
                playerList.remove(player);
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                if (psycho.getPsychoTicks() > 0) {
                    psycho.stopPsycho();
                }
                bodiesOf(player).forEach(Entity::discard);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            CatReviveWorldComponent.KEY.get(world).clear();
            game.setStartingKillerCount(startingKillersBefore);
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            mode.setEnabled(modeBefore);
        }
    }

    /**
     * Records every death Wathe commits while a {@link Stage} is open. The listener is registered once and stays; it
     * does nothing outside a stage of this class.
     * 在 {@link Stage} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
     */
    private static synchronized void startRecording() {
        if (!listening) {
            listening = true;
            KillPlayer.AFTER.register((victim, killer, reason) -> {
                if (recording) {
                    KILLS.add(new Kill(victim, killer, reason));
                }
            });
        }
        recording = true;
        KILLS.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        KILLS.clear();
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-cat-necromancer-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** What {@link ListeningNetworkHandler} keeps for a player chat line. / 监听网络处理器为玩家聊天消息记下的内容。 */
    private static final String CHAT_LINE = "<player chat>";

    /**
     * Sends nothing; keeps the translation key of every game or action-bar line, and {@link #CHAT_LINE} for every player
     * chat line. / 不发送；记下每条游戏或动作栏文本的翻译键，每条玩家聊天消息记为 {@link #CHAT_LINE}。
     */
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
            if (heard != null && (packet instanceof ChatMessageS2CPacket
                    || packet instanceof ProfilelessChatMessageS2CPacket)) {
                heard.add(CHAT_LINE);
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
