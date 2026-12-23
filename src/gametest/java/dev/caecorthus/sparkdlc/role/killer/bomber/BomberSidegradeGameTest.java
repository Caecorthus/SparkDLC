package dev.caecorthus.sparkdlc.role.killer.bomber;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyWorldComponent;
import dev.caecorthus.sparkdlc.entity.DroneEntity;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKind;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKinds;
import dev.caecorthus.sparkdlc.item.m67.M67RoundService;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetRules;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardProtectionRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneCombatService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneRules;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.caecorthus.sparkdlc.role.killer.hunter.DoubleBarrelShotgunItem;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceTrait;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeKillScope;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Bomber sidegrade (owner 2026-12-14, 炸弹客平调), in a faked classic round: the timed bomb's 20 s plant deadline
 * after each use (whoever made it), the 75 coins for an attachment, the 100 in all for a timed-bomb kill, and the
 * drone's own death reason with its 25-coin bonus.
 * 炸弹客平调（所有者 2026-12-14），在伪造的原模式对局中：定时炸弹每次使用后的 20 秒放置截止时间（不问使用者）、安装炸弹的
 * 75 金币、定时炸弹击杀一共 100 金币，以及无人机自有的死因与 25 金币奖励。
 */
public final class BomberSidegradeGameTest implements FabricGameTest {
    private static final int COOLDOWN = BomberRules.TIMED_BOMB_USE_COOLDOWN_TICKS;
    /** NoellesRoles' bounty when a carrier of your bomb dies otherwise. / 带着你炸弹的人死于其他原因时 NoellesRoles 的赏金。 */
    private static final int CARRIER_BOUNTY = 100;
    /** Wathe's share to each living killer teammate of the killer. / Wathe 付给凶手每名在世杀手队友的分成。 */
    private static final int TEAMMATE_KILL_SHARE = 15;

    /**
     * A plant cools the bomb down 20 s and pays the Bomber 75 for a victim of another faction, once: a second plant
     * during the cooldown does nothing, a teammate pays nothing, a player who already carries a bomb takes none (and
     * the refused use sets no cooldown), and a trap that attaches a bomb pays like a plant.
     * 一次放置让炸弹冷却 20 秒，并为其他阵营的受害者付给炸弹客 75，只付一次：冷却中的第二次放置无效，队友不付钱，已带着炸弹的人
     * 装不上（被拒绝的使用也不设冷却），陷阱把炸弹装到人身上与放置一样付钱。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlantCoolsTheBombAndPaysOnceForAnEnemy(TestContext test) throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity bomber = stage.add(Noellesroles.BOMBER);
            ServerPlayerEntity ally = stage.add(WatheRoles.KILLER);
            ServerPlayerEntity first = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity second = stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(bomber);
            shop.setBalance(0);
            ItemStack bombs = stage.arm(bomber, 4);

            check(bombs.useOnEntity(bomber, first, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(first).hasBomb(), "the Bomber plants a bomb");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN
                            && TimedBombService.plantTicksLeft(bomber) == COOLDOWN,
                    "the plant cools the bomb down 20 s: " + ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB));
            check(shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "an enemy carrying the bomb pays 75: "
                    + shop.getBalance());
            check(bombs.getCount() == 3, "the plant spends one bomb");

            ActionResult cooling = bombs.useOnEntity(bomber, second, Hand.MAIN_HAND);
            check(!cooling.isAccepted() && !BomberPlayerComponent.KEY.get(second).hasBomb() && bombs.getCount() == 3
                    && shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "nothing is planted while cooling");

            stage.adminClear(bomber);
            check(bombs.useOnEntity(bomber, ally, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(ally).hasBomb(), "the Bomber plants on a teammate");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN,
                    "a plant on a teammate is a use too");
            check(shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "a teammate carrying the bomb pays nothing: "
                    + shop.getBalance());

            stage.adminClear(bomber);
            check(!bombs.useOnEntity(bomber, first, Hand.MAIN_HAND).isAccepted() && bombs.getCount() == 2
                    && !bomber.getItemCooldownManager().isCoolingDown(ModItems.TIMED_BOMB)
                    && !TimedBombService.plantCoolingDown(bomber)
                    && shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD,
                    "a carrier takes no second bomb, and the refused use costs nothing");

            check(BomberTrapService.tryAttachTimedBomb(second, bomber.getUuid())
                    && shop.getBalance() == 2 * BomberRules.BOMB_ATTACHED_REWARD, "a trap attaching the bomb pays 75");
            check(!BomberTrapService.tryAttachTimedBomb(second, bomber.getUuid())
                    && shop.getBalance() == 2 * BomberRules.BOMB_ATTACHED_REWARD, "a carrier triggers no second trap");
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * The 20 s survives NoellesRoles' 3 s pass cooldown (Astra's review, 2026-12-14): the Bomber plants, the victim
     * passes the beeping bomb back, the Bomber's item shows the 3 s pass cooldown, and once that is over and the bomb
     * passed on, the Bomber still cannot plant a spare bomb (nor hide one in a tray or bed), earns nothing more, and
     * sees the rest of the 20 s again. A real Bomber's pass with no plant behind it sets no cooldown.
     * 20 秒挺过 NoellesRoles 的 3 秒传递冷却（Astra 审查，2026-12-14）：炸弹客放置，受害者把滴滴响的炸弹传回，炸弹客的物品显示
     * 3 秒传递冷却；那 3 秒过去、炸弹再传出去之后，炸弹客仍放不了备用炸弹（也藏不进托盘或床），不再得钱，并重新看到剩余的
     * 20 秒。身后没有放置的真正炸弹客传出炸弹不设冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBombPassedBackDoesNotShortenThePlantCooldown(TestContext test) throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity bomber = stage.add(Noellesroles.BOMBER);
            ServerPlayerEntity victim = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity next = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity spareTarget = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity last = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity other = stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(bomber);
            shop.setBalance(0);
            ItemStack bombs = stage.arm(bomber, 1);

            check(bombs.useOnEntity(bomber, victim, Hand.MAIN_HAND).isAccepted(), "the Bomber plants a bomb");
            stage.beep(victim);
            victim.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(new ItemStack(ModItems.TIMED_BOMB).useOnEntity(victim, bomber, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(bomber).isBeeping(), "the victim passes the bomb back");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB)
                            == BomberPlayerComponent.TRANSFER_COOLDOWN_TICKS && TimedBombService.plantTicksLeft(bomber) == COOLDOWN,
                    "receiving shows the 3 s pass cooldown and keeps the 20 s: "
                            + ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) + " / "
                            + TimedBombService.plantTicksLeft(bomber));

            // The 3 s run out (what they covered, counted in server ticks, does not move inside this tick).
            // 3 秒走完（被它覆盖的部分以服务器刻计，在本刻之内不会变化）。
            bomber.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(new ItemStack(ModItems.TIMED_BOMB).useOnEntity(bomber, next, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(next).hasBomb()
                    && !BomberPlayerComponent.KEY.get(bomber).hasBomb(), "the Bomber passes it on");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN,
                    "after passing on, the rest of the 20 s shows again: "
                            + ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB));

            ItemStack spare = new ItemStack(ModItems.TIMED_BOMB, 2);
            bomber.setStackInHand(Hand.MAIN_HAND, spare);
            ActionResult spareUse = spare.useOnEntity(bomber, spareTarget, Hand.MAIN_HAND);
            check(!spareUse.isAccepted() && !BomberPlayerComponent.KEY.get(spareTarget).hasBomb()
                            && spare.getCount() == 2,
                    "a spare bomb is not planted while the 20 s run: " + spareUse + ", "
                            + TimedBombService.plantTicksLeft(bomber));
            check(!BomberTrapService.canPlantTimedBomb(bomber), "nor hidden in a tray or bed");
            check(shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "only the first attachment paid: "
                    + shop.getBalance());

            // A real shortening is the authority: Last Escape halves the carried bomb's cooldown, and planting
            // follows it. / 真正的缩短照常生效：最后的逃脱把携带炸弹的冷却减半，放置随之改变。
            LastEscapeKillScope.halveCooldowns(bomber);
            int halved = ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB);
            check(halved > 0 && halved < COOLDOWN && TimedBombService.plantTicksLeft(bomber) == halved,
                    "Last Escape shortens the plant cooldown too: " + halved + " / "
                            + TimedBombService.plantTicksLeft(bomber));
            bomber.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(spare.useOnEntity(bomber, spareTarget, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(spareTarget).hasBomb(), "once it is over, the spare is planted");

            // A bomb of the Bomber's own starting to beep writes NoellesRoles' 3 s too; it does not shorten the 20 s
            // either. / 炸弹客自己身上的炸弹开始滴滴响时，NoellesRoles 同样写入 3 秒；它也不缩短这 20 秒。
            check(BomberTrapService.tryAttachTimedBomb(bomber, null), "a bomb is attached to the Bomber");
            stage.beep(bomber);
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB)
                            == BomberPlayerComponent.TRANSFER_COOLDOWN_TICKS && TimedBombService.plantTicksLeft(bomber) == COOLDOWN,
                    "beeping shows the 3 s and keeps the 20 s: "
                            + ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) + " / "
                            + TimedBombService.plantTicksLeft(bomber));
            bomber.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(new ItemStack(ModItems.TIMED_BOMB).useOnEntity(bomber, other, Hand.MAIN_HAND).isAccepted()
                    && ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN,
                    "passed on, the 20 s shows again");

            // A real Bomber with no plant behind them passes a bomb: no use, no cooldown of ours.
            // 身后没有放置的真正炸弹客传出炸弹：不算使用，没有我们的冷却。
            stage.adminClear(bomber);
            check(BomberTrapService.tryAttachTimedBomb(bomber, null), "a bomb is attached to the Bomber");
            stage.beep(bomber);
            bomber.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(new ItemStack(ModItems.TIMED_BOMB).useOnEntity(bomber, last, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(last).hasBomb(), "the Bomber passes the bomb");
            check(!bomber.getItemCooldownManager().isCoolingDown(ModItems.TIMED_BOMB)
                    && !TimedBombService.plantCoolingDown(bomber), "a pass gives the Bomber no cooldown");
            check(ExactItemCooldowns.remainingTicks(last, ModItems.TIMED_BOMB)
                    == BomberPlayerComponent.TRANSFER_COOLDOWN_TICKS, "the receiver keeps NoellesRoles' 3 s");
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * A Bomber with the Conscience trait whose own bomb comes back survives its non-lethal explosion, and the rest of
     * the 20 s the pass cooldown covered is shown again as soon as the bomb is gone.
     * 带善良天赋的炸弹客的炸弹被传回来，他在不致命的爆炸中活下来；炸弹一消失，被传递冷却覆盖的 20 秒剩余部分就重新显示出来。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConscienceBomberWhoSurvivesHisBombSeesTheCooldownAgain(TestContext test)
            throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity bomber = stage.add(Noellesroles.BOMBER);
            ServerPlayerEntity victim = stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            TraitPlayerComponent.KEY.get(bomber).setActiveTraits(List.of(ConscienceTrait.ID),
                    TraitAssignmentReason.COMMAND);
            ItemStack bombs = stage.arm(bomber, 1);

            check(bombs.useOnEntity(bomber, victim, Hand.MAIN_HAND).isAccepted(), "the Bomber plants a bomb");
            stage.beep(victim);
            victim.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(new ItemStack(ModItems.TIMED_BOMB).useOnEntity(victim, bomber, Hand.MAIN_HAND).isAccepted(),
                    "the victim passes the bomb back");
            BomberPlayerComponent carried = BomberPlayerComponent.KEY.get(bomber);
            for (int tick = 0; tick <= BomberPlayerComponent.BEEP_DURATION_TICKS && carried.hasBomb(); tick++) {
                carried.serverTick();
            }
            check(!carried.hasBomb() && GameFunctions.isPlayerPlayingAndAlive(bomber),
                    "the Conscience Bomber survives his own bomb");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN
                            && TimedBombService.plantTicksLeft(bomber) == COOLDOWN,
                    "the rest of the 20 s shows again: " + ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB));
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * The cooldown belongs to the item: a Coroner in the Bomber's disguise (a player of another role) who plants the
     * bomb gets the same 20 s, and no attachment coins (the bounty stays with the real Bomber). An ordinary Civilian
     * holding the bomb cannot plant it (NoellesRoles' own rule, which the mod does not widen) and so gets no cooldown
     * and no coins. Passing a beeping bomb on is no use: the passer gets no 20 s cooldown, the receiver NoellesRoles'
     * 3 s, and nobody is paid.
     * 冷却属于物品：扮成炸弹客的验尸官（其他职业的玩家）放置炸弹同样冷却 20 秒，且拿不到安装金币（赏金留给真正的炸弹客）。普通平民
     * 拿着炸弹放不了（NoellesRoles 自己的规则，本模组没有放宽），因此没有冷却也没有金币。传出滴滴响的炸弹不算使用：传出者没有
     * 20 秒冷却，接手者是 NoellesRoles 的 3 秒，谁也不付钱。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherRoleUsingTheBombGetsTheCooldown(TestContext test) throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity coroner = stage.add(Noellesroles.CORONER);
            ServerPlayerEntity carrier = stage.add(WatheRoles.KILLER);
            ServerPlayerEntity receiver = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity civilian = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity target = stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            CoronerPlayerComponent.KEY.get(coroner).setActiveDisguise(UUID.randomUUID(),
                    new CoronerPlayerComponent.BodySnapshot(Identifier.of("noellesroles", "bomber")));
            check(CoronerService.hasBomberDisguise(coroner), "the Coroner wears the Bomber's disguise");
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(coroner);
            shop.setBalance(0);
            ItemStack bombs = stage.arm(coroner, 2);

            check(bombs.useOnEntity(coroner, carrier, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(carrier).hasBomb(), "the disguised Coroner plants a bomb");
            check(ExactItemCooldowns.remainingTicks(coroner, ModItems.TIMED_BOMB) == COOLDOWN
                            && TimedBombService.plantTicksLeft(coroner) == COOLDOWN,
                    "a non-Bomber's plant cools the bomb down 20 s too: "
                            + ExactItemCooldowns.remainingTicks(coroner, ModItems.TIMED_BOMB));
            check(shop.getBalance() == 0, "the disguise earns no attachment coins: " + shop.getBalance());

            PlayerShopComponent civilianShop = PlayerShopComponent.KEY.get(civilian);
            civilianShop.setBalance(0);
            ItemStack civilianBombs = stage.arm(civilian, 1);
            check(!civilianBombs.useOnEntity(civilian, target, Hand.MAIN_HAND).isAccepted()
                            && !BomberPlayerComponent.KEY.get(target).hasBomb() && civilianBombs.getCount() == 1,
                    "an ordinary Civilian cannot plant the bomb");
            check(!civilian.getItemCooldownManager().isCoolingDown(ModItems.TIMED_BOMB)
                            && !TimedBombService.plantCoolingDown(civilian) && civilianShop.getBalance() == 0,
                    "and so gets no cooldown and no coins");

            // The bomb starts beeping and lands in the carrier's inventory with NoellesRoles' 3 s pass cooldown.
            // 炸弹开始滴滴响并以 NoellesRoles 的 3 秒传递冷却出现在携带者背包里。
            stage.beep(carrier);
            carrier.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            ItemStack beeping = new ItemStack(ModItems.TIMED_BOMB);
            check(beeping.useOnEntity(carrier, receiver, Hand.MAIN_HAND).isAccepted()
                            && BomberPlayerComponent.KEY.get(receiver).hasBomb()
                            && !BomberPlayerComponent.KEY.get(carrier).hasBomb(), "the carrier passes it");
            check(!carrier.getItemCooldownManager().isCoolingDown(ModItems.TIMED_BOMB),
                    "a pass gives the passer no cooldown");
            check(ExactItemCooldowns.remainingTicks(receiver, ModItems.TIMED_BOMB)
                    == BomberPlayerComponent.TRANSFER_COOLDOWN_TICKS, "the receiver keeps NoellesRoles' 3 s: "
                    + ExactItemCooldowns.remainingTicks(receiver, ModItems.TIMED_BOMB));
            check(shop.getBalance() == 0, "a pass pays nobody");
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * A timed-bomb kill pays the Bomber 100 in all (Wathe's kill money; NoellesRoles' +50 is gone), the same 100 a
     * bomb-reason kill pays without a bomb attached. A real bomb drone of the Bomber's going off kills with
     * {@code sparkdlc:drone_explosion} and pays 100 + 25, and no carrier bounty for a victim carrying the Bomber's own
     * bomb (as when the drone used the bomb reason); a drone kill by a Wathe killer pays the killer 100 and, for a
     * carrier, the bomb's owner NoellesRoles' carrier bounty, as before.
     * 定时炸弹击杀一共付给炸弹客 100（Wathe 的击杀奖金；NoellesRoles 的 +50 已去掉），与没有装炸弹的炸弹死因击杀一样是 100。
     * 炸弹客真正的炸弹无人机爆炸以 {@code sparkdlc:drone_explosion} 击杀并付 100 + 25；受害者身上带着炸弹客自己的炸弹时不付
     * 携弹者赏金（与无人机使用炸弹死因时相同）；Wathe 杀手的无人机击杀付给杀手 100，对携弹者则照旧付给炸弹主人 NoellesRoles 的
     * 携弹者赏金。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTimedBombKillPaysOneHundredAndADroneKillOneHundredTwentyFive(TestContext test)
            throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            // Everyone but the drone's victims stands more than the blast radius (4) away from (1.5, 1.5).
            // 除无人机的受害者外，所有人与 (1.5, 1.5) 的距离都超过爆炸半径（4）。
            ServerPlayerEntity bomber = stage.add(Noellesroles.BOMBER, 7, 7);
            ServerPlayerEntity killer = stage.add(WatheRoles.KILLER, 7, 5);
            ServerPlayerEntity bombed = stage.add(WatheRoles.CIVILIAN, 5, 7);
            ServerPlayerEntity byReason = stage.add(WatheRoles.CIVILIAN, 7, 3);
            ServerPlayerEntity byDrone = stage.add(WatheRoles.CIVILIAN, 1, 1);
            ServerPlayerEntity byOtherDrone = stage.add(WatheRoles.CIVILIAN, 1, 7);
            stage.add(WatheRoles.CIVILIAN, 3, 7);
            stage.add(WatheRoles.CIVILIAN, 4, 6);
            stage.add(WatheRoles.CIVILIAN, 7, 1);
            PlayerShopComponent bomberShop = PlayerShopComponent.KEY.get(bomber);
            PlayerShopComponent killerShop = PlayerShopComponent.KEY.get(killer);
            ItemStack bombs = stage.arm(bomber, 1);

            check(bombs.useOnEntity(bomber, bombed, Hand.MAIN_HAND).isAccepted(), "the Bomber plants a bomb");
            int before = bomberShop.getBalance();
            BomberPlayerComponent carried = BomberPlayerComponent.KEY.get(bombed);
            int fuse = BomberPlayerComponent.BOMB_DELAY_TICKS + BomberPlayerComponent.BEEP_DURATION_TICKS + 5;
            for (int tick = 0; tick < fuse && !stage.game.isPlayerDead(bombed.getUuid()); tick++) {
                carried.serverTick();
            }
            check(stage.game.isPlayerDead(bombed.getUuid()), "the timed bomb kills its carrier");
            check(bomberShop.getBalance() - before == GameConstants.MONEY_PER_KILL,
                    "a timed-bomb kill pays the Bomber 100 in all: " + (bomberShop.getBalance() - before));

            before = bomberShop.getBalance();
            GameFunctions.killPlayer(byReason, true, bomber, Noellesroles.DEATH_REASON_BOMB);
            check(stage.game.isPlayerDead(byReason.getUuid())
                            && bomberShop.getBalance() - before == GameConstants.MONEY_PER_KILL,
                    "a bomb-reason kill pays 100: " + (bomberShop.getBalance() - before));

            // Both drone victims carry the Bomber's bomb (a trap attachment pays its 75 first).
            // 两名无人机受害者都带着炸弹客的炸弹（陷阱安装先付它的 75）。
            before = bomberShop.getBalance();
            check(BomberTrapService.tryAttachTimedBomb(byDrone, bomber.getUuid())
                    && BomberTrapService.tryAttachTimedBomb(byOtherDrone, bomber.getUuid())
                    && bomberShop.getBalance() - before == 2 * BomberRules.BOMB_ATTACHED_REWARD,
                    "two attachments pay 150: " + (bomberShop.getBalance() - before));

            UUID round = stage.startDroneRound();
            before = bomberShop.getBalance();
            DroneEntity drone = stage.bombDrone(bomber, round, 1, 1);
            DroneCombatService.detonate(drone);
            check(drone.isRemoved(), "the bomb drone goes off");
            check(stage.game.isPlayerDead(byDrone.getUuid()), "the drone's blast kills the player under it");
            DeathCause cause = DeathCause.last(byDrone);
            check(cause != null && SparkDlcDeathReasons.DRONE_EXPLOSION.equals(cause.rawReason())
                            && cause.attacker() == bomber,
                    "the death is recorded as the Bomber's drone explosion: " + (cause == null ? null : cause.rawReason()));
            check(bomberShop.getBalance() - before == GameConstants.MONEY_PER_KILL + BomberRules.DRONE_KILL_BONUS,
                    "a drone kill pays the Bomber 125 and no carrier bounty: " + (bomberShop.getBalance() - before));
            check(!stage.game.isPlayerDead(byOtherDrone.getUuid()) && !stage.game.isPlayerDead(bomber.getUuid()),
                    "nobody outside the blast dies");

            before = bomberShop.getBalance();
            int killerBefore = killerShop.getBalance();
            byOtherDrone.refreshPositionAndAngles(stage.at(1, 1), 0.0F, 0.0F);
            DroneEntity killersDrone = stage.bombDrone(killer, round, 1, 1);
            DroneCombatService.detonate(killersDrone);
            check(stage.game.isPlayerDead(byOtherDrone.getUuid())
                            && SparkDlcDeathReasons.DRONE_EXPLOSION.equals(DeathCause.last(byOtherDrone).rawReason()),
                    "a killer's drone kills too");
            check(killerShop.getBalance() - killerBefore == GameConstants.MONEY_PER_KILL,
                    "a drone kill pays a killer who is no Bomber only the kill money: "
                            + (killerShop.getBalance() - killerBefore));
            check(bomberShop.getBalance() - before == CARRIER_BOUNTY + TEAMMATE_KILL_SHARE,
                    "the Bomber gets the carrier bounty for another killer's drone kill, as before: "
                            + (bomberShop.getBalance() - before));
        } finally {
            stage.close();
        }
        test.complete();
    }

    /** A drone ahead of a centre-ray victim absorbs the whole spread. / 中心射线上的玩家被前方无人机挡住时，整枪被吸收。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDroneOnTheCentreRayTakesTheWholeShot(TestContext test) throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity shooter = stage.add(WatheRoles.KILLER, 3, 1);
            ServerPlayerEntity target = stage.add(WatheRoles.CIVILIAN, 3, 5);
            ServerPlayerEntity owner = stage.add(Noellesroles.BOMBER, 6, 1);
            stage.add(WatheRoles.CIVILIAN, 6, 5);
            DroneEntity drone = SparkDlcEntities.grenadeDrone().create(stage.world);
            check(drone != null, "the grenade drone is made");
            drone.initPlaced(owner.getUuid(), stage.startDroneRound(), DroneRules.CHARGE_MAX, false);
            drone.setPosition(shooter.getEyePos().add(0.0, -drone.getHeight() / 2.0, 2.0));
            check(stage.world.spawnEntity(drone), "the drone is between shooter and target");

            ItemStack gun = new ItemStack(SparkDlcItems.doubleBarrelShotgun());
            shooter.setStackInHand(Hand.MAIN_HAND, gun);
            ItemStack shells = new ItemStack(SparkDlcItems.doubleBarrelShell(), 2);
            check(DoubleBarrelShotgunItem.tryReload(shooter, gun, shells), "the first shell loads");
            check(DoubleBarrelShotgunItem.tryReload(shooter, gun, shells), "the second shell loads");
            gun.getItem().use(stage.world, shooter, Hand.MAIN_HAND);
            check(drone.isRemoved(), "the first shot destroys the drone");
            check(!stage.game.isPlayerDead(target.getUuid()), "the other pellets do not hit through the drone");

            shooter.getItemCooldownManager().remove(gun.getItem());
            gun.getItem().use(stage.world, shooter, Hand.MAIN_HAND);
            check(stage.game.isPlayerDead(target.getUuid()), "the same spread without a drone kills the player");
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * The drone's own reason keeps every place the timed bomb's reason gave it before 2026-12-14.
     * 无人机的自有死因保留了 2026-12-14 之前定时炸弹死因给它的每一个位置。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDroneReasonKeepsTheBombReasonsPlaces(TestContext test) {
        Identifier drone = SparkDlcDeathReasons.DRONE_EXPLOSION;
        Identifier bomb = Noellesroles.DEATH_REASON_BOMB;
        check(ProphetDeathCauseGroup.classify(drone) == ProphetDeathCauseGroup.EXPLOSION
                && ProphetDeathCauseGroup.classify(bomb) == ProphetDeathCauseGroup.EXPLOSION, "Prophet: explosion");
        check(BodyWoundKinds.kindOf(drone) == BodyWoundKind.BLAST && BodyWoundKinds.kindOf(bomb) == BodyWoundKind.BLAST,
                "wound kind: blast");
        check(BodyguardProtectionRules.forReason(drone, true).equals(BodyguardProtectionRules.forReason(bomb, true))
                        && BodyguardProtectionRules.forReason(drone, true).shieldBlocks()
                        && !BodyguardProtectionRules.forReason(drone, false).shieldBlocks(),
                "the Bodyguard's shield faces the drone blast as before");
        check(BearRicochetRules.RANGED_REASONS.contains(drone) && BearRicochetRules.BLAST_REASONS.contains(drone),
                "Rys-T: ranged blast");
        check(DecreeMurderProtection.isDelayed(drone) && DecreeMurderProtection.isDelayed(bomb),
                "the Decree Mage's murder rule lets both pass as before");
        test.complete();
    }

    /**
     * A faked ACTIVE classic round of fake players inside the test structure; {@link #close} puts everything back.
     * 测试结构内由假玩家组成的伪造进行中原模式对局；{@link #close} 恢复一切。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        private final TestContext test;
        private final KillerTeamEconomyWorldComponent wallet;
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final NbtCompound savedGame = new NbtCompound();
        private final NbtCompound savedWallet = new NbtCompound();
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> players = new ArrayList<>();
        private boolean droneRound;

        Stage(TestContext test) throws ReflectiveOperationException {
            this.test = test;
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            wallet = KillerTeamEconomyWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            game.writeToNbt(savedGame, world.getRegistryManager());
            wallet.writeToNbt(savedWallet, world.getRegistryManager());
            online = playerMap(world);
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        /** The bottom centre of column ({@code x}, {@code z}) on the structure's floor. / 结构地面上该列的底面中心。 */
        Vec3d at(int x, int z) {
            return Vec3d.ofBottomCenter(test.getAbsolutePos(new BlockPos(x, 2, z)));
        }

        ServerPlayerEntity add(Role role) {
            int index = players.size();
            return add(role, 1 + index % 3, 1 + index / 3);
        }

        ServerPlayerEntity add(Role role, int x, int z) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "bomber-test-" + players.size()));
            Vec3d pos = at(x, z);
            player.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0.0F, 0.0F);
            players.add(player);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        /** {@code count} timed bombs in the main hand, ready to use. / 主手 {@code count} 颗可立即使用的定时炸弹。 */
        ItemStack arm(ServerPlayerEntity player, int count) {
            ItemStack bombs = new ItemStack(ModItems.TIMED_BOMB, count);
            player.setStackInHand(Hand.MAIN_HAND, bombs);
            adminClear(player);
            return bombs;
        }

        /** What {@code /sparkdlc clearCooldown} does to the timed bomb. / {@code /sparkdlc clearCooldown} 对定时炸弹的处理。 */
        void adminClear(ServerPlayerEntity player) {
            AdminCooldownClear.beforeRemove(player, ModItems.TIMED_BOMB);
            player.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
        }

        /** Runs {@code carrier}'s bomb until it beeps. / 让 {@code carrier} 的炸弹走到开始滴滴响。 */
        void beep(ServerPlayerEntity carrier) {
            BomberPlayerComponent carried = BomberPlayerComponent.KEY.get(carrier);
            for (int tick = 0; tick <= BomberPlayerComponent.BOMB_DELAY_TICKS && !carried.isBeeping(); tick++) {
                carried.serverTick();
            }
            check(carried.isBeeping(), "the bomb beeps");
        }

        /**
         * Gives the faked round the identity Wathe's round start gives a real one (drones of any other round are
         * stale and never go off). / 给伪造的对局一个 Wathe 开局时给真实对局的标识（其他回合的无人机已失效，不会爆炸）。
         */
        UUID startDroneRound() throws ReflectiveOperationException {
            Method start = M67RoundService.class.getDeclaredMethod("startRound", ServerWorld.class);
            start.setAccessible(true);
            start.invoke(null, world);
            droneRound = true;
            UUID round = DroneService.currentRoundId(world);
            check(round != null, "the faked round has a drone round");
            return round;
        }

        /** A placed bomb drone of {@code owner}'s, at head height above column ({@code x}, {@code z}). / 主人的已放置炸弹无人机。 */
        DroneEntity bombDrone(ServerPlayerEntity owner, UUID round, int x, int z) {
            DroneEntity drone = SparkDlcEntities.bombDrone().create(world);
            check(drone != null, "a bomb drone is made");
            drone.initPlaced(owner.getUuid(), round, DroneRules.CHARGE_MAX, false);
            Vec3d pos = at(x, z).add(0.0, 1.0, 0.0);
            drone.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0.0F, 0.0F);
            check(world.spawnEntity(drone), "the bomb drone is placed");
            return drone;
        }

        void close() throws ReflectiveOperationException {
            for (var player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            if (droneRound) {
                Method end = M67RoundService.class.getDeclaredMethod("endRound", ServerWorld.class);
                end.setAccessible(true);
                end.invoke(null, world);
            }
            mode.setEnabled(modeBefore);
            wallet.readFromNbt(savedWallet, world.getRegistryManager());
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> playerMap(ServerWorld world) throws ReflectiveOperationException {
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
