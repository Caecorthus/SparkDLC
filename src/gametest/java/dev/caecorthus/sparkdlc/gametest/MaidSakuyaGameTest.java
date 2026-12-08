package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.judge.PoliceSlotAssignmentService;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaComponent;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaRules;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaRules.TimeStopVerdict;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaTimeStopService;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceRoleCategory;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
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
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What belongs to the Maid Sakuya role (owner 2026-12-08): her registration (a civilian police variant on the shared
 * Vigilante slots, REAL mood, 20 s sprint, sees the time, inside the gun police traits, an identity colour at least
 * ΔE00 10 from every other role), the starter revolver (once at round start and on a mid-round assignment, never a
 * second), the coins (start 100, +50 per task, visible while alive), the shop rows (Throwing Knife 150, 十四夜 250, real
 * items; no other role sees them), the time-stop request's gates and cooldown bookkeeping, the forced-cooldown store, the
 * mover rule and the kill-penalty decision as pure rules.
 *
 * <p>The last two tests run the real time stop core: the press starts it and spends the cooldown only then, every Maid
 * Sakuya moves while a Civilian is frozen, and a kill during the stop freezes the Maid Sakuya who made it. Every other
 * test asks no time stop of the core.</p>
 *
 * <p>The harness is that of {@code ApprenticeWandGameTest}: real server players that never join, put into the world and
 * listed as online for the test's span, one server task per test and a {@code finally} that puts every global back.</p>
 *
 * 属于女仆长咲夜职业的部分（所有者 2026-12-08）：注册（共享义警警位上的平民警察变体、真实情绪、20 秒体力、能看到时间、在枪械警类
 * 词条之内、身份色与其他所有职业的色差至少为 ΔE00 10）、开局左轮（开局与局中分配各一把，绝不第二把）、金币（开局 100、每个任务
 * +50、存活时可见）、商店条目（飞刀 150、十四夜 250，真实物品；其他职业看不到）、时停请求的门槛与冷却记账、强制冷却存储，以及作为
 * 纯规则的可行动规则与击杀惩罚判定。
 *
 * <p>最后两个测试运行真实的时停核心：按键开始时停并只在开始时花费冷却，每名女仆长咲夜都能行动而平民被冻结，时停中杀人的
 * 女仆长咲夜被冻结。其他测试不向核心请求任何时停。</p>
 *
 * <p>测试支架沿用 {@code ApprenticeWandGameTest}：从未加入的真实服务端玩家，被放入世界并在测试期间列为在线；每个测试一个服务器
 * 任务，并在 {@code finally} 中恢复所有全局状态。</p>
 */
public final class MaidSakuyaGameTest implements FabricGameTest {
    private static final String COOLDOWN_KEY = "message.sparkdlc.maid_sakuya.time_stop.cooldown";

    // ---- Registration / 注册 ----

    /**
     * A civilian police variant drawn only through the shared Vigilante slots, StarRailExpress's numbers, inside all
     * four gun police traits (she carries a revolver, unlike the Magic Apprentice).
     * 只经共享义警警位抽取的平民警察变体，沿用 StarRailExpress 的数值，在全部四个枪械警类词条之内（她带左轮，与魔法学徒不同）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMaidSakuyaIsAPoliceVariantWithStarRailNumbers(TestContext context) {
        Role sakuya = SparkDlcRoles.maidSakuya();
        check(MaidSakuyaRules.ROLE_ID.equals(sakuya.identifier()) && SparkDlcRoles.MAID_SAKUYA_ID.equals(sakuya.identifier()),
                "the role id is sparkdlc:maid_sakuya: " + sakuya.identifier());
        check(WatheRoles.ROLES.contains(sakuya) && !WatheRoles.SPECIAL_ROLES.contains(sakuya), "an ordinary Wathe role");
        check(FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(sakuya)) && sakuya.isInnocent()
                && !sakuya.canUseKiller(), "an innocent civilian");
        check(sakuya.getMoodType() == Role.MoodType.REAL, "REAL mood: " + sakuya.getMoodType());
        check(sakuya.getMaxSprintTime() == 2 * WatheRoles.CIVILIAN.getMaxSprintTime(),
                "twice the civilian sprint: " + sakuya.getMaxSprintTime());
        check(sakuya.canSeeTime(), "sees the time");
        check(sakuya.color() == MaidSakuyaRules.ROLE_COLOR, "the role colour");
        check(PoliceSlotAssignmentService.isVariant(sakuya), "a Vigilante-slot variant");
        check(PoliceRoles.contains(sakuya.identifier()) && PoliceRoleCategory.isPolice(sakuya), "a police role");
        check(PoliceRoleCategory.canReceiveGunPoliceTraits(sakuya) && PoliceRoleCategory.canReceiveNikoTrait(sakuya),
                "inside the gun police traits, Niko included");
        check(!PoliceRoleCategory.canReceiveGunPoliceTraits(SparkDlcRoles.magicApprentice()),
                "the Magic Apprentice stays outside them");
        context.complete();
    }

    /**
     * The 2026-12-07 identity-colour rule: CIEDE2000 ΔE at least 10 from every other registered role's colour.
     * 2026-12-07 身份色规则：与其他每个已注册职业颜色的 CIEDE2000 色差至少为 10。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoleColourIsFarFromEveryOtherRole(TestContext context) {
        Role sakuya = SparkDlcRoles.maidSakuya();
        for (Role role : WatheRoles.ROLES) {
            if (role == sakuya) {
                continue;
            }
            double distance = deltaE00(sakuya.color(), role.color());
            check(distance >= 10.0, String.format("ΔE00 %.2f from %s (#%06X)", distance, role.identifier(),
                    role.color() & 0xFFFFFF));
        }
        context.complete();
    }

    // ---- Pure rules / 纯规则 ----

    /**
     * The time-stop gate, the cooldown bookkeeping, the mover rule and the kill penalty, each with unrelated roles
     * outside. / 时停门槛、冷却记账、可行动规则与击杀惩罚，并证明无关职业都在其外。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePureRulesKeepOtherRolesOut(TestContext context) {
        check(MaidSakuyaRules.timeStopVerdict(true, true, true, false, false, false, true, false)
                == TimeStopVerdict.TRY_START, "a ready, free Maid Sakuya asks the core");
        check(MaidSakuyaRules.timeStopVerdict(false, true, true, false, false, false, true, false)
                == TimeStopVerdict.REFUSE, "another role is refused");
        boolean[][] locks = {
                {true, false, true, false, false, false}, {true, true, false, false, false, false},
                {true, true, true, true, false, false}, {true, true, true, false, true, false},
                {true, true, true, false, false, true}};
        for (boolean[] lock : locks) {
            check(MaidSakuyaRules.timeStopVerdict(lock[0], lock[1], lock[2], lock[3], lock[4], lock[5], true, false)
                    == TimeStopVerdict.REFUSE, "a locked or inactive Maid Sakuya is refused silently");
        }
        check(MaidSakuyaRules.timeStopVerdict(true, true, true, false, false, false, false, true)
                == TimeStopVerdict.COOLING_DOWN, "the cooldown comes before Fear");
        check(MaidSakuyaRules.timeStopVerdict(true, true, true, false, false, false, true, true)
                == TimeStopVerdict.FEARED, "Fear last");

        check(MaidSakuyaRules.readyTickAfterStart(true, 1000L, 0L) == 1000L + 240 * 20, "240 s after a start");
        check(MaidSakuyaRules.readyTickAfterStart(false, 1000L, 0L) == 0L, "a refused start costs nothing");
        check(MaidSakuyaRules.readyTickAfterStart(true, 1000L, 99_999L) == 99_999L, "never earlier than a forced tick");
        check(MaidSakuyaRules.TIME_STOP_TICKS == 100, "a 5 s time stop");

        Role sakuya = SparkDlcRoles.maidSakuya();
        check(MaidSakuyaRules.movesDuringTimeStop(sakuya), "a Maid Sakuya moves in any time stop");
        check(MaidSakuyaRules.killCanCostMovement(false, sakuya), "her kill of someone else can cost her movement");
        check(!MaidSakuyaRules.killCanCostMovement(true, sakuya), "her own death costs nothing");
        for (Role other : WatheRoles.ROLES) {
            if (other == sakuya) {
                continue;
            }
            check(!MaidSakuyaRules.movesDuringTimeStop(other), other.identifier() + " is no mover by this rule");
            check(!MaidSakuyaRules.killCanCostMovement(false, other), other.identifier() + "'s kill never asks the core");
        }
        check(!MaidSakuyaRules.movesDuringTimeStop(null) && !MaidSakuyaRules.killCanCostMovement(false, null),
                "no role, no rule");
        context.complete();
    }

    // ---- Starter revolver / 开局左轮 ----

    /**
     * One revolver to a living Maid Sakuya at round start, never a second; a Civilian and a dead Maid Sakuya get none;
     * a mid-round assignment gives one once; a holder who already carries a revolver gets none.
     * 开局给存活的女仆长咲夜一把左轮，绝不第二把；平民与已死亡的女仆长咲夜没有；局中分配发一把且只发一次；身上已有左轮的不再发。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStarterRevolverComesOnce(TestContext context) {
        Stage stage = new Stage(context);
        try {
            Role sakuya = SparkDlcRoles.maidSakuya();
            ServerPlayerEntity first = stage.join("ms_first", sakuya, -2.0, 0.0, null);
            ServerPlayerEntity dead = stage.join("ms_dead", sakuya, 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("ms_civilian", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            stage.game.markPlayerDead(dead.getUuid());

            invokeStatic(MaidSakuyaLoadoutService.class, "grantRoundStartRevolvers",
                    new Class<?>[]{ServerWorld.class, GameWorldComponent.class}, stage.world, stage.game);
            check(count(first, WatheItems.REVOLVER) == 1, "a living Maid Sakuya starts with one revolver");
            check(count(dead, WatheItems.REVOLVER) == 0 && count(civilian, WatheItems.REVOLVER) == 0,
                    "a dead Maid Sakuya and a Civilian get none");
            invokeStatic(MaidSakuyaLoadoutService.class, "grantRoundStartRevolvers",
                    new Class<?>[]{ServerWorld.class, GameWorldComponent.class}, stage.world, stage.game);
            check(count(first, WatheItems.REVOLVER) == 1, "never a second one");

            ServerPlayerEntity late = stage.join("ms_late", WatheRoles.CIVILIAN, 0.0, -2.0, null);
            stage.game.addRole(late, sakuya);
            RoleAssigned.EVENT.invoker().assignRole(late, sakuya);
            RoleAssigned.EVENT.invoker().assignRole(late, sakuya);
            check(count(late, WatheItems.REVOLVER) == 1, "a mid-round Maid Sakuya gets one revolver once");
            stage.game.addRole(late, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(late, WatheRoles.CIVILIAN);
            check(count(late, WatheItems.REVOLVER) == 1, "a living holder whose role changes keeps it");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Coins / 金币 ----

    /**
     * Start 100 (overwritten), +50 per task, coins shown while alive and hidden once dead; a Civilian is untouched.
     * 开局 100（覆盖写入），每个任务 +50，存活时显示金币、死亡后隐藏；平民不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCoinsFollowTheStarRailStart(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity sakuya = stage.join("mc_sakuya", SparkDlcRoles.maidSakuya(), -2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("mc_civilian", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            PlayerShopComponent.KEY.get(sakuya).setBalance(7);
            PlayerShopComponent.KEY.get(civilian).setBalance(7);
            invokeStatic(MaidSakuyaEconomyService.class, "initializeBalances",
                    new Class<?>[]{ServerWorld.class, GameWorldComponent.class}, stage.world, stage.game);
            check(PlayerShopComponent.KEY.get(sakuya).getBalance() == 100, "the round starts at 100 coins: "
                    + PlayerShopComponent.KEY.get(sakuya).getBalance());
            check(PlayerShopComponent.KEY.get(civilian).getBalance() == 7, "a Civilian's balance is untouched");

            invokeStatic(MaidSakuyaEconomyService.class, "onTaskComplete", new Class<?>[]{ServerPlayerEntity.class},
                    sakuya);
            invokeStatic(MaidSakuyaEconomyService.class, "onTaskComplete", new Class<?>[]{ServerPlayerEntity.class},
                    civilian);
            check(PlayerShopComponent.KEY.get(sakuya).getBalance() == 150, "a task pays 50");
            check(PlayerShopComponent.KEY.get(civilian).getBalance() == 7, "not to a Civilian");

            check(CanSeeMoney.EVENT.invoker().canSee(sakuya) == CanSeeMoney.Result.ALLOW, "coins shown while alive");
            stage.game.markPlayerDead(sakuya.getUuid());
            check(CanSeeMoney.EVENT.invoker().canSee(sakuya) == CanSeeMoney.Result.DENY, "hidden once dead");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Shop / 商店 ----

    /**
     * The shop lists the Throwing Knife (150) then 十四夜 (250); buying hands out the real item and charges the price; a
     * Civilian's shop has neither row.
     * 商店依次列出飞刀（150）与十四夜（250）；购买发放真实物品并扣除价格；平民的商店里没有这两行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShopSellsTheKnifeAndShisiyeAtTheOwnersPrices(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity buyer = stage.join("mh_buyer", SparkDlcRoles.maidSakuya(), -2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("mh_civilian", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(buyer);
            List<String> ids = entries.stream().map(ShopEntry::id).toList();
            int knife = ids.indexOf(MaidSakuyaRules.THROWING_KNIFE_ENTRY_ID);
            int drink = ids.indexOf(MaidSakuyaRules.SHISIYE_ENTRY_ID);
            check(knife >= 0 && drink == knife + 1, "the knife row, then the 十四夜 row: " + ids);
            check(entries.get(knife).price() == 150 && entries.get(drink).price() == 250,
                    "the owner's prices: " + entries.get(knife).price() + " " + entries.get(drink).price());
            check(entries.get(knife).stack().isOf(SparkDlcItems.throwingKnife())
                    && entries.get(drink).stack().isOf(SparkDlcItems.shisiye()), "the real items");

            List<String> civilianIds = ShopUtils.getShopEntriesForPlayer(civilian).stream().map(ShopEntry::id).toList();
            check(!civilianIds.contains(MaidSakuyaRules.THROWING_KNIFE_ENTRY_ID)
                    && !civilianIds.contains(MaidSakuyaRules.SHISIYE_ENTRY_ID), "a Civilian's shop has neither row");

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
            shop.initializeShop(entries);
            shop.setBalance(1000);
            shop.tryBuy(knife);
            check(shop.getBalance() == 850 && count(buyer, SparkDlcItems.throwingKnife()) == 1,
                    "a knife for 150: " + shop.getBalance());
            shop.tryBuy(drink);
            check(shop.getBalance() == 600 && count(buyer, SparkDlcItems.shisiye()) == 1,
                    "十四夜 for 250: " + shop.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Time stop request / 时停请求 ----

    /**
     * Requests that never reach the core (which throws on this branch): another role's press, a dead Maid Sakuya's, one
     * outside an ACTIVE round, and a cooling-down one, which is told the seconds left and keeps its ready tick. Role
     * assignment and a fresh round clear the cooldown; there is no opening cooldown.
     * 不会触及核心（本分支上会抛异常）的请求：其他职业的按键、已死亡的女仆长咲夜的按键、ACTIVE 回合之外的按键，以及冷却中的按键
     * （提示剩余秒数且就绪刻不变）。身份分配与新的一局清空冷却；没有开局冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusedRequestsNeverReachTheCore(TestContext context) {
        Stage stage = new Stage(context);
        try {
            Role sakuya = SparkDlcRoles.maidSakuya();
            for (Role other : List.of(WatheRoles.CIVILIAN, WatheRoles.VIGILANTE, WatheRoles.KILLER,
                    SparkDlcRoles.magicApprentice())) {
                ServerPlayerEntity player = stage.join("mt_" + other.identifier().getPath(), other, 0.0, 2.0, null);
                MaidSakuyaTimeStopService.tryUse(player);
                check(MaidSakuyaComponent.KEY.get(player).timeStopReadyTick() == 0L,
                        other.identifier() + "'s press does nothing");
            }

            List<String> heard = new ArrayList<>();
            ServerPlayerEntity cooling = stage.join("mt_cooling", sakuya, -2.0, 0.0, heard);
            long now = stage.world.getTime();
            MaidSakuyaComponent state = MaidSakuyaComponent.KEY.get(cooling);
            check(state.timeStopReadyTick() == 0L, "no opening cooldown");
            state.setTimeStopReadyTick(now + 200L);
            MaidSakuyaTimeStopService.tryUse(cooling);
            check(heard.contains(COOLDOWN_KEY) && state.timeStopReadyTick() == now + 200L,
                    "a cooling-down request is told so and changes nothing: " + heard);
            RoleAssigned.EVENT.invoker().assignRole(cooling, sakuya);
            check(state.timeStopReadyTick() == 0L, "a role assignment clears the cooldown");

            ServerPlayerEntity dead = stage.join("mt_dead", sakuya, 2.0, 0.0, null);
            stage.game.markPlayerDead(dead.getUuid());
            MaidSakuyaTimeStopService.tryUse(dead);

            ServerPlayerEntity idle = stage.join("mt_idle", sakuya, 0.0, -2.0, null);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            MaidSakuyaTimeStopService.tryUse(idle);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(MaidSakuyaComponent.KEY.get(dead).timeStopReadyTick() == 0L
                    && MaidSakuyaComponent.KEY.get(idle).timeStopReadyTick() == 0L,
                    "a dead Maid Sakuya and one outside an ACTIVE round are refused silently");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The forced-cooldown store {@code sparkdlc:maid_sakuya_time_stop} is a Maid Sakuya's slot only, with the 240 s
     * nominal, and a forced cooldown raises her ready tick.
     * 强制冷却存储 {@code sparkdlc:maid_sakuya_time_stop} 只是女仆长咲夜的槽位，标准冷却 240 秒，强制冷却会推后她的就绪刻。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedCooldownStoreIsHersAlone(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity sakuya = stage.join("mf_sakuya", SparkDlcRoles.maidSakuya(), -2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("mf_civilian", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            CooldownSlot slot = ForcedCooldowns.slots(sakuya, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> MaidSakuyaRules.TIME_STOP_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("the Maid Sakuya has the time-stop slot"));
            check(slot.nominalTicks().orElse(-1) == MaidSakuyaRules.TIME_STOP_COOLDOWN_TICKS, "a 240 s nominal");
            check(ForcedCooldowns.slots(civilian, CooldownKind.ROLE_SKILL).stream()
                    .noneMatch(candidate -> MaidSakuyaRules.TIME_STOP_SKILL_ID.equals(candidate.id())),
                    "a Civilian has no such slot");
            check(ForcedCooldowns.raise(sakuya, slot, 600), "a forced cooldown writes");
            check(MaidSakuyaComponent.KEY.get(sakuya).timeStopCooldownRemaining(stage.world.getTime()) == 600,
                    "and raises the ready tick");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Kill penalty wiring / 击杀惩罚接线 ----

    /**
     * Kills by other roles, of anyone (a Maid Sakuya included), never ask the core: on this branch the core throws, so
     * a kill that reached it would fail here.
     * 其他职业的击杀，不论死者是谁（包括女仆长咲夜），都不会向核心询问：本分支上核心会抛异常，因此触及核心的击杀会在这里失败。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void otherRolesKillsNeverAskTheCore(TestContext context) {
        Stage stage = new Stage(context);
        try {
            int n = 0;
            for (Role killerRole : List.of(WatheRoles.CIVILIAN, WatheRoles.VIGILANTE, WatheRoles.KILLER,
                    SparkDlcRoles.magicApprentice())) {
                ServerPlayerEntity killer = stage.join("mk_k" + n, killerRole, -2.0, n, null);
                ServerPlayerEntity victim = stage.join("mk_v" + n, n % 2 == 0 ? WatheRoles.CIVILIAN
                        : SparkDlcRoles.maidSakuya(), 2.0, n, null);
                GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.KNIFE);
                check(!GameFunctions.isPlayerPlayingAndAlive(victim), killerRole.identifier() + "'s kill landed");
                n++;
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- With the time stop core / 与时停核心联动 ----

    /**
     * A ready Maid
     * Sakuya's press starts a time stop and spends 240 s; a second Maid Sakuya's press while it runs is refused, told
     * so, and spends nothing; every Maid Sakuya moves, a Civilian is frozen.
     * 就绪的女仆长咲夜按键开始时停并花费 240 秒；
     * 时停期间第二名女仆长咲夜的按键被拒绝、得到提示且不花费任何东西；每名女仆长咲夜都能行动，平民被冻结。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTimeStopSpendsTheCooldownOnlyWhenItStarts(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity first = stage.join("pc_first", SparkDlcRoles.maidSakuya(), -2.0, 0.0, null);
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity second = stage.join("pc_second", SparkDlcRoles.maidSakuya(), 2.0, 0.0, heard);
            ServerPlayerEntity civilian = stage.join("pc_civilian", WatheRoles.CIVILIAN, 0.0, 2.0, null);
            long now = stage.world.getTime();
            MaidSakuyaTimeStopService.tryUse(first);
            check(TimeStops.isActive(first), "the press started a time stop");
            check(MaidSakuyaComponent.KEY.get(first).timeStopReadyTick() == now + MaidSakuyaRules.TIME_STOP_COOLDOWN_TICKS,
                    "and spent 240 s");
            MaidSakuyaTimeStopService.tryUse(second);
            check(MaidSakuyaComponent.KEY.get(second).timeStopReadyTick() == 0L
                            && heard.contains("message.sparkdlc.maid_sakuya.time_stop.busy"),
                    "a second press while it runs is refused for free: " + heard);
            check(!TimeStops.isFrozen(first) && !TimeStops.isFrozen(second), "every Maid Sakuya moves");
            check(TimeStops.isFrozen(civilian), "a Civilian is frozen");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A Maid Sakuya who kills during a time stop freezes; another Maid Sakuya who did not kill keeps moving.
     * 时停中杀了人的女仆长咲夜被冻结；没有杀人的
     * 另一名女仆长咲夜继续行动。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillDuringATimeStopFreezesTheKillingSakuya(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity killer = stage.join("pk_killer", SparkDlcRoles.maidSakuya(), -2.0, 0.0, null);
            ServerPlayerEntity other = stage.join("pk_other", SparkDlcRoles.maidSakuya(), 0.0, 2.0, null);
            ServerPlayerEntity victim = stage.join("pk_victim", WatheRoles.KILLER, 2.0, 0.0, null);
            MaidSakuyaTimeStopService.tryUse(other);
            check(TimeStops.isActive(killer) && !TimeStops.isFrozen(killer), "a time stop runs and she moves");
            GameFunctions.killPlayer(victim, true, killer, GameConstants.DeathReasons.GUN);
            check(TimeStops.isFrozen(killer), "the killing Maid Sakuya freezes");
            check(!TimeStops.isFrozen(other), "the other one keeps moving");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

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

    /**
     * A package-private listener body of a role service; reflection, since production keeps it package-private and the
     * rules forbid a test-only accessor. Firing the whole Wathe event would run every other listener on this faked
     * round.
     * 职业服务包私有的监听器主体；生产代码保持其包私有，规则又禁止只为测试添加访问器，因此通过反射调用。触发整个 Wathe 事件会让
     * 其他所有监听器在这场伪造对局上运行。
     */
    private static void invokeStatic(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name + " is gone; update this test", e);
        }
    }

    /**
     * CIEDE2000 colour difference of two sRGB colours (D65), the metric of the 2026-12-07 identity-colour rule.
     * 两个 sRGB 颜色（D65）的 CIEDE2000 色差，即 2026-12-07 身份色规则所用的度量。
     */
    static double deltaE00(int first, int second) {
        double[] a = lab(first);
        double[] b = lab(second);
        double c1 = Math.hypot(a[1], a[2]);
        double c2 = Math.hypot(b[1], b[2]);
        double cBar = (c1 + c2) / 2.0;
        double g = 0.5 * (1.0 - Math.sqrt(Math.pow(cBar, 7) / (Math.pow(cBar, 7) + Math.pow(25.0, 7))));
        double a1 = (1.0 + g) * a[1];
        double a2 = (1.0 + g) * b[1];
        double c1p = Math.hypot(a1, a[2]);
        double c2p = Math.hypot(a2, b[2]);
        double h1p = hue(a[2], a1);
        double h2p = hue(b[2], a2);
        double dL = b[0] - a[0];
        double dC = c2p - c1p;
        double dh = 0.0;
        if (c1p * c2p != 0.0) {
            dh = h2p - h1p;
            if (dh > 180.0) {
                dh -= 360.0;
            } else if (dh < -180.0) {
                dh += 360.0;
            }
        }
        double dH = 2.0 * Math.sqrt(c1p * c2p) * Math.sin(Math.toRadians(dh / 2.0));
        double lBar = (a[0] + b[0]) / 2.0;
        double cBarP = (c1p + c2p) / 2.0;
        double hBar;
        if (c1p * c2p == 0.0) {
            hBar = h1p + h2p;
        } else if (Math.abs(h1p - h2p) <= 180.0) {
            hBar = (h1p + h2p) / 2.0;
        } else {
            hBar = h1p + h2p < 360.0 ? (h1p + h2p + 360.0) / 2.0 : (h1p + h2p - 360.0) / 2.0;
        }
        double t = 1.0 - 0.17 * Math.cos(Math.toRadians(hBar - 30.0)) + 0.24 * Math.cos(Math.toRadians(2.0 * hBar))
                + 0.32 * Math.cos(Math.toRadians(3.0 * hBar + 6.0)) - 0.20 * Math.cos(Math.toRadians(4.0 * hBar - 63.0));
        double dTheta = 30.0 * Math.exp(-Math.pow((hBar - 275.0) / 25.0, 2));
        double rc = 2.0 * Math.sqrt(Math.pow(cBarP, 7) / (Math.pow(cBarP, 7) + Math.pow(25.0, 7)));
        double sl = 1.0 + 0.015 * Math.pow(lBar - 50.0, 2) / Math.sqrt(20.0 + Math.pow(lBar - 50.0, 2));
        double sc = 1.0 + 0.045 * cBarP;
        double sh = 1.0 + 0.015 * cBarP * t;
        double rt = -Math.sin(Math.toRadians(2.0 * dTheta)) * rc;
        return Math.sqrt(Math.pow(dL / sl, 2) + Math.pow(dC / sc, 2) + Math.pow(dH / sh, 2)
                + rt * (dC / sc) * (dH / sh));
    }

    private static double hue(double b, double a) {
        double degrees = Math.toDegrees(Math.atan2(b, a));
        return degrees < 0.0 ? degrees + 360.0 : degrees;
    }

    private static double[] lab(int rgb) {
        double r = linear(((rgb >> 16) & 0xFF) / 255.0);
        double g = linear(((rgb >> 8) & 0xFF) / 255.0);
        double b = linear((rgb & 0xFF) / 255.0);
        double x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) / 0.95047;
        double y = r * 0.2126729 + g * 0.7151522 + b * 0.0721750;
        double z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) / 1.08883;
        double fx = pivot(x);
        double fy = pivot(y);
        double fz = pivot(z);
        return new double[]{116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz)};
    }

    private static double linear(double channel) {
        return channel > 0.04045 ? Math.pow((channel + 0.055) / 1.055, 2.4) : channel / 12.92;
    }

    private static double pivot(double value) {
        return value > 216.0 / 24389.0 ? Math.cbrt(value) : (24389.0 / 27.0 * value + 16.0) / 116.0;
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
        private final boolean tickFrozenBefore;
        private final int clockBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            tickFrozenBefore = world.getServer().getTickManager().isFrozen();
            clockBefore = GameTimeComponent.KEY.get(world).time;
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
            // The time stop walks this list to find its movers and the frozen. / 时停遍历此列表找出可行动者与被冻结者。
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            // A test that started a time stop must not leave the server's tick manager frozen for the next one.
            // 开始过时停的测试不得让服务器的 tick 管理器在下一个测试时仍处于冻结。
            TimeStopService.endOn(world.getServer());
            world.getServer().getTickManager().setFrozen(tickFrozenBefore);
            GameTimeComponent.KEY.get(world).time = clockBefore;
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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-maid-sakuya-" + name).getBytes(StandardCharsets.UTF_8));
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
