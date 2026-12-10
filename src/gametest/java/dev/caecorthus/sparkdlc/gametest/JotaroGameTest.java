package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroComponent;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroEconomyService;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroPassiveService;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroRules;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroTimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceRoleCategory;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.List;

import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.check;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.cooldownTicks;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.count;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.invokeStatic;

/**
 * Jotaro (承太郎, owner 2026-12-09) on a real server with real players in a faked running round: the start kit (one Ora
 * Fist, 100 coins, no gun) and the police traits he stays outside, the time stop on the shared key (5 s, 240 s, refused
 * for free while another one runs, the kill penalty), the doubled gun cooldown, the revolver left on death and the
 * Ripple row of his shop. The two items have their own tests ({@code OraFistGameTest}, {@code RippleGameTest}), used
 * there by other roles.
 * 承太郎（所有者 2026-12-09）在真实服务器上、以真实玩家在伪造的进行中对局里的行为：开局物品（一个欧拉一拳、100 金币、没有枪）
 * 与他被排除在外的警察词条、共享技能键上的时停（5 秒、240 秒、已有时停时免费拒绝、击杀惩罚）、翻倍的枪械冷却、死亡留下的左轮，
 * 以及商店里的波纹之力条目。两件物品有各自的测试（{@code OraFistGameTest}、{@code RippleGameTest}），在那里由其他职业使用。
 */
public final class JotaroGameTest implements FabricGameTest {
    /** Fist, 100 coins, no gun; a second grant adds nothing; a Civilian gets nothing. / 开局物品。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStartKitIsOneFistAndAHundredCoinsWithoutAGun(TestContext context) {
        Role role = SparkDlcRoles.jotaro();
        check(PoliceRoleCategory.isPolice(role), "a police role");
        check(!PoliceRoleCategory.canReceiveGunPoliceTraits(role), "outside the gun police traits");
        try (JotaroTestStage stage = new JotaroTestStage(context, "jk", false)) {
            ServerPlayerEntity jotaro = stage.join("jotaro", role, 2.5, 4.5, 0.0F, null);
            ServerPlayerEntity civilian = stage.join("civilian", WatheRoles.CIVILIAN, 5.5, 4.5, 0.0F, null);
            PlayerShopComponent.KEY.get(jotaro).setBalance(7);
            PlayerShopComponent.KEY.get(civilian).setBalance(7);
            Class<?>[] round = {ServerWorld.class, GameWorldComponent.class};
            invokeStatic(JotaroLoadoutService.class, "grantRoundStartFists", round, stage.world, stage.game);
            invokeStatic(JotaroLoadoutService.class, "grantRoundStartFists", round, stage.world, stage.game);
            invokeStatic(JotaroEconomyService.class, "initializeBalances", round, stage.world, stage.game);
            check(count(jotaro, SparkDlcItems.oraFist()) == 1, "one Ora Fist, never a second");
            check(count(jotaro, WatheItems.REVOLVER) == 0, "no gun");
            check(PlayerShopComponent.KEY.get(jotaro).getBalance() == 100, "100 coins");
            check(count(civilian, SparkDlcItems.oraFist()) == 0
                    && PlayerShopComponent.KEY.get(civilian).getBalance() == 7, "a Civilian gets nothing");
            invokeStatic(JotaroEconomyService.class, "onTaskComplete", new Class<?>[]{ServerPlayerEntity.class},
                    jotaro);
            check(PlayerShopComponent.KEY.get(jotaro).getBalance() == 150, "a task pays 50");
        }
        context.complete();
    }

    /**
     * The press starts a 5 s time stop and spends 240 s; a second Jotaro's press while it runs is refused, told so and
     * spends nothing; a Jotaro who kills in it freezes, the other keeps moving; the forced-cooldown store finds it.
     * 按键开始 5 秒时停并花费 240 秒；时停期间第二名承太郎的按键被拒绝、得到提示且不花费；在其中杀人的承太郎被冻结，另一名继续
     * 行动；强制冷却存储能找到它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTimeStopLastsFiveSecondsAndCostsOnlyWhenItStarts(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "jt", false)) {
            Role role = SparkDlcRoles.jotaro();
            ServerPlayerEntity first = stage.join("first", role, 2.5, 4.5, 0.0F, null);
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity second = stage.join("second", role, 5.5, 4.5, 0.0F, heard);
            ServerPlayerEntity victim = stage.join("victim", WatheRoles.KILLER, 4.5, 2.5, 0.0F, null);
            long now = stage.world.getTime();
            JotaroTimeStopService.tryUse(first);
            check(TimeStops.isActive(first) && TimeStops.remainingTicks(first) <= JotaroRules.TIME_STOP_TICKS
                            && TimeStops.remainingTicks(first) >= JotaroRules.TIME_STOP_TICKS - 1,
                    "the press started a 5 s time stop: " + TimeStops.remainingTicks(first));
            check(JotaroComponent.KEY.get(first).timeStopReadyTick() == now + 240 * 20, "and spent 240 s");
            check(ForcedCooldowns.slots(first, CooldownKind.ROLE_SKILL).stream()
                            .anyMatch(slot -> slot.id().equals(JotaroRules.TIME_STOP_SKILL_ID)),
                    "the forced-cooldown store lists the skill");
            JotaroTimeStopService.tryUse(second);
            check(JotaroComponent.KEY.get(second).timeStopReadyTick() == 0L
                            && heard.contains("message.sparkdlc.jotaro.time_stop.busy"),
                    "a second press while it runs is refused for free: " + heard);
            check(!TimeStops.isFrozen(first) && !TimeStops.isFrozen(second) && TimeStops.isFrozen(victim),
                    "every Jotaro moves, the others are frozen");
            GameFunctions.killPlayer(victim, true, second, GameConstants.DeathReasons.GUN);
            check(TimeStops.isFrozen(second), "the Jotaro who killed freezes");
            check(!TimeStops.isFrozen(first), "the other one keeps moving");
        }
        context.complete();
    }

    /** A gun's cooldown is doubled for Jotaro in an ACTIVE round, and for nobody and nothing else. / 枪械冷却翻倍。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void gunCooldownsAreDoubledForJotaroOnly(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "jg", false)) {
            ServerPlayerEntity jotaro = stage.join("jotaro", SparkDlcRoles.jotaro(), 2.5, 4.5, 0.0F, null);
            ServerPlayerEntity civilian = stage.join("civilian", WatheRoles.CIVILIAN, 5.5, 4.5, 0.0F, null);
            jotaro.getItemCooldownManager().set(WatheItems.REVOLVER, 300);
            civilian.getItemCooldownManager().set(WatheItems.REVOLVER, 300);
            jotaro.getItemCooldownManager().set(Items.STICK, 300);
            check(cooldownTicks(jotaro, WatheItems.REVOLVER) == 600, "Jotaro's revolver cools down twice as long: "
                    + cooldownTicks(jotaro, WatheItems.REVOLVER));
            check(cooldownTicks(civilian, WatheItems.REVOLVER) == 300, "a Civilian's is unchanged");
            check(cooldownTicks(jotaro, Items.STICK) == 300, "what is no gun is unchanged");
            check(JotaroPassiveService.gunCooldown(jotaro, SparkDlcItems.banditRevolver(), 100) == 200,
                    "the mod's handguns count as guns");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            check(JotaroPassiveService.gunCooldown(jotaro, WatheItems.REVOLVER, 1200) == 1200,
                    "the round-start gun lock, written while STARTING, keeps its length");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }
        context.complete();
    }

    /** A dead Jotaro leaves one revolver; a dead Civilian leaves none. / 死亡的承太郎留下一把左轮；死亡的平民不留。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDeadJotaroLeavesARevolver(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "jd", false)) {
            ServerPlayerEntity civilian = stage.join("civilian", WatheRoles.CIVILIAN, 5.5, 4.5, 0.0F, null);
            GameFunctions.killPlayer(civilian, true, null, GameConstants.DeathReasons.GUN);
            check(revolvers(stage) == 0, "a dead Civilian leaves no revolver");
            ServerPlayerEntity jotaro = stage.join("jotaro", SparkDlcRoles.jotaro(), 2.5, 4.5, 0.0F, null);
            GameFunctions.killPlayer(jotaro, true, null, GameConstants.DeathReasons.GUN);
            check(stage.game.isPlayerDead(jotaro.getUuid()), "Jotaro died");
            check(revolvers(stage) == 1, "and left one revolver: " + revolvers(stage));
        }
        context.complete();
    }

    private static int revolvers(JotaroTestStage stage) {
        return stage.world.getEntitiesByClass(ItemEntity.class, new Box(stage.at(4.0, 4.0), stage.at(4.0, 4.0))
                .expand(12.0), item -> item.getStack().isOf(WatheItems.REVOLVER)).size();
    }

    /**
     * The shop has the Ripple for 50; a purchase hands out the item and puts it on a 90 s cooldown; a second one is
     * refused while one is carried and while the item cools down, and charges nothing.
     * 商店有 50 金币的波纹之力；购买发放物品并使其进入 90 秒冷却；身上已有或物品冷却中时第二次购买被拒绝，且不扣费。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShopSellsOneRippleAtATime(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "js", false)) {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity buyer = stage.join("buyer", SparkDlcRoles.jotaro(), 2.5, 4.5, 0.0F, heard);
            ServerPlayerEntity civilian = stage.join("civilian", WatheRoles.CIVILIAN, 5.5, 4.5, 0.0F, null);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(buyer);
            List<String> ids = entries.stream().map(ShopEntry::id).toList();
            int ripple = ids.indexOf(JotaroRules.RIPPLE_ENTRY_ID);
            check(ripple >= 0 && entries.get(ripple).price() == 50
                    && entries.get(ripple).stack().isOf(SparkDlcItems.ripple()), "the Ripple for 50: " + ids);
            check(!ShopUtils.getShopEntriesForPlayer(civilian).stream().map(ShopEntry::id).toList()
                    .contains(JotaroRules.RIPPLE_ENTRY_ID), "a Civilian's shop has no such row");

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
            shop.initializeShop(entries);
            shop.setBalance(200);
            shop.tryBuy(ripple);
            check(shop.getBalance() == 150 && count(buyer, SparkDlcItems.ripple()) == 1, "a Ripple for 50: "
                    + shop.getBalance());
            check(cooldownTicks(buyer, SparkDlcItems.ripple()) == 90 * 20, "the purchase starts 90 s on the item: "
                    + cooldownTicks(buyer, SparkDlcItems.ripple()));
            shop.tryBuy(ripple);
            check(shop.getBalance() == 150 && count(buyer, SparkDlcItems.ripple()) == 1
                            && heard.contains(JotaroRules.RIPPLE_ALREADY_OWNED_KEY),
                    "refused while one is carried: " + heard);
            buyer.getInventory().clear();
            shop.tryBuy(ripple);
            check(shop.getBalance() == 150 && count(buyer, SparkDlcItems.ripple()) == 0
                            && heard.contains(JotaroRules.RIPPLE_COOLING_KEY),
                    "refused while the item cools down: " + heard);
            buyer.getItemCooldownManager().remove(SparkDlcItems.ripple());
            shop.tryBuy(ripple);
            check(shop.getBalance() == 100 && count(buyer, SparkDlcItems.ripple()) == 1, "and sold again afterwards");
        }
        context.complete();
    }
}
