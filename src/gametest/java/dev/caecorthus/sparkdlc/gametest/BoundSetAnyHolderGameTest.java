package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindComponent;
import dev.caecorthus.sparkdlc.role.civilian.blind.kit.BlindCaneService;
import dev.caecorthus.sparkdlc.role.civilian.blind.kit.BlindLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetNecrologyItem;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetNecrologyLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRuntime;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerLoadoutService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenLedgerItem;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenLoadoutService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenPerceptionPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenPerceptionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenMaskItem;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStampInventory;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerItemDrops;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerLoadoutService;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerRules;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerStampService;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerTargeting;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.CrimsonSkullFireService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherSkullEntity;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.WitherGoheiLoadoutService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.net.FireCrimsonSkullC2SPayload;
import dev.caecorthus.sparkdlc.util.StaggeredSweep;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * The owner's rule of 2026-12-01, "凡是单独作为物品永远不绑定角色", for the former bound sets: the Toll Bell, the Time
 * Stealer Clock, Gift Watch and stamps, the Black Raven ledger and mask, the Wither Gohei, the Prophet Necrology, the
 * White Cane and the ComTac. In each test the holder is a living participant whose role is NOT the item's role. It
 * uses the item through the real server path where a headless server can reach it, keeps the item across the role
 * change handler and the sweep that used to take it, loses it only once it is recorded dead, and is still refused by
 * one gate that was meant to stay.
 *
 * <p>The harness is that of {@code BladeWeaponsGameTest}: real server players that never join, a faked running round,
 * one server task per test and a {@code finally} that puts every global back. A game test has no Wathe match record
 * and its players answer no custom payload, so what needs either is checked through the public gate it goes through
 * instead: a Clock theft ({@code TimeStealerTargeting.canUse}), and the opening of the ledger, the mask and the
 * Necrology ({@code mayOpen}).</p>
 *
 * 所有者 2026-12-01 的规则“凡是单独作为物品永远不绑定角色”在原绑定物品组上的验证：钟、窃时者的时钟、赠时怀表与邮票、黑羽鸦的
 * 感知册与假面、凋灵御币、先知的亡者名录、盲杖与 ComTac。每个测试中的持有者都是存活参与者，且职业不是该物品所属的职业。
 * 凡是无头服务端能走到的地方，都经由真实的服务端路径使用物品；物品在曾经会收走它的换职业处理与清扫之后仍然保留，只有在被记为
 * 死亡后才失去；并且仍被一条本应保留的门槛拒绝。
 *
 * <p>测试支架沿用 {@code BladeWeaponsGameTest}：从未加入的真实服务端玩家、伪造的进行中对局、每个测试一个服务器任务，并在
 * {@code finally} 中恢复所有全局状态。游戏测试中没有 Wathe 对局记录，其玩家也不应答任何自定义数据包，因此依赖二者的部分改为
 * 检验其经过的公开门槛：时钟窃取（{@code TimeStealerTargeting.canUse}），以及感知册、假面与亡者名录的打开（{@code mayOpen}）。</p>
 */
public final class BoundSetAnyHolderGameTest implements FabricGameTest {
    private static final int SWEEP_INTERVAL_TICKS = 20;

    /**
     * The Toll Bell in the hands of a plain killer, with health mode off and on: the toll kills the passenger whose
     * sanity is below 0 and starts the bell's cooldown, and on that cooldown a second toll is refused (the gate that
     * stays). The bell survives the role-change handler and a due sweep while the holder lives, and the same sweep
     * takes it once he is recorded dead.
     * 普通杀手手中的钟，血量模式关闭与开启两种情况：敲钟杀死理智低于 0 的乘客并开始钟的冷却，冷却期间第二次敲钟被拒绝
     * （保留的门槛）。持有者存活时，钟在换职业处理与到期的清扫之后仍在；一旦被记为死亡，同一清扫就会收走它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTollBellTollsForAHolderOfAnotherRole(TestContext context) {
        for (boolean healthMode : new boolean[] {false, true}) {
            Round round = new Round(context, "bell_" + healthMode, true);
            try {
                round.begin(healthMode, WatheRoles.KILLER, WatheRoles.CIVILIAN);
                round.join();
                Item bell = SparkDlcItems.tollBell();
                round.hold(bell);
                PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(round.other);
                mood.setMood(-0.5F);
                check(mood.getMood() < 0.0F, "the passenger's sanity is below 0: " + mood.getMood());

                round.use();
                check(round.dead(round.other), "the toll of a holder who is no Bell Ringer kills (health mode "
                        + healthMode + ")");
                check(round.holder.getItemCooldownManager().isCoolingDown(bell), "the toll starts the bell's cooldown");

                BellRingerLoadoutService.assignForRole(round.holder, WatheRoles.KILLER);
                BellRingerLoadoutService.tick(round.holder);
                check(BellRingerLoadoutService.holdsBell(round.holder),
                        "a living holder of another role keeps the bell across the role change and a due sweep");

                round.die(round.holder);
                BellRingerLoadoutService.tick(round.holder);
                check(!BellRingerLoadoutService.holdsBell(round.holder), "the sweep takes the bell of a dead holder");
            } finally {
                round.restore();
            }
        }

        Round cooling = new Round(context, "bell_cooldown", false);
        try {
            cooling.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            cooling.join();
            Item bell = SparkDlcItems.tollBell();
            cooling.hold(bell);
            cooling.holder.getItemCooldownManager().set(bell, 200);
            PlayerMoodComponent.KEY.get(cooling.other).setMood(-0.5F);
            cooling.use();
            check(!cooling.dead(cooling.other), "a bell on cooldown tolls for nobody, whoever holds it");
        } finally {
            cooling.restore();
        }
        context.complete();
    }

    /**
     * Only the spectator joins the world. Fire Wathe's events directly so its inventory wipe cannot mask a missed pass.
     * 只有旁观者加入世界。直接触发 Wathe 事件，以免 Wathe 清空背包掩盖漏掉的清理。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bellCleanupResetsOneHolderAndFinalizesWorldSpectators(TestContext context) {
        Round round = new Round(context, "bell_reset", false);
        try {
            round.join();
            round.other.changeGameMode(GameMode.SPECTATOR);
            check(round.other.isSpectator(), "the other holder is a spectator");
            Item bell = SparkDlcItems.tollBell();
            round.hold(bell);
            round.other.getInventory().setStack(0, new ItemStack(bell));

            ResetPlayer.EVENT.invoker().onReset(round.holder);
            check(count(round.holder, bell) == 0 && count(round.other, bell) == 1,
                    "a lobby reset takes only the reset player's bell");

            round.hold(bell);
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(round.world, round.game);
            check(count(round.other, bell) == 0 && count(round.holder, bell) == 1,
                    "finalization takes the spectator's bell but skips the holder outside the world");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Time Stealer's Clock, Gift Watch and stamps in the hands of a plain killer: both use gates open for him and
     * close again on the cooldown of his own component (the gate that stays); the role-change handlers and a due sweep
     * take nothing while he lives; a refused drop of a stamp stack and of a Clock goes back into his inventory; a
     * Clock kill is attributed to a present caster without asking his role; and the same sweep takes all three once he
     * is recorded dead.
     * 普通杀手手中的窃时者时钟、赠时怀表与邮票：两个使用判定都对他放行，并在他自身组件的冷却期间再次关闭（保留的门槛）；
     * 持有者存活时，换职业处理与到期的清扫都不收走任何东西；被拒绝丢弃的邮票堆与时钟会回到他的背包；时钟击杀归属于在场的
     * 施放者而不询问其职业；一旦被记为死亡，同一清扫就会把三者全部收走。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTimeStealerItemsFollowTheirHolder(TestContext context) {
        Round round = new Round(context, "time", true);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ServerPlayerEntity holder = round.holder;
            ItemStack clock = new ItemStack(SparkDlcItems.timeStealerClock());
            ItemStack gift = new ItemStack(SparkDlcItems.timeStealerGiftWatch());
            holder.getInventory().selectedSlot = 0;
            holder.getInventory().setStack(0, clock);
            holder.getInventory().setStack(1, gift);
            holder.getInventory().setStack(2, new ItemStack(SparkDlcItems.timeStamp(), 2));
            check(TimeStealerTargeting.canUse(holder, clock), "a holder who is no Time Stealer may use the Clock");
            check(TimeStealerTargeting.canUseGift(holder, gift),
                    "a holder who is no Conscience Time Stealer may use the Gift Watch");

            TimeStealerPlayerComponent state = TimeStealerPlayerComponent.KEY.get(holder);
            state.setClockReadyAt(round.world.getTime() + 200L);
            check(!TimeStealerTargeting.canUse(holder, clock), "the Clock is refused on its holder's own cooldown");
            check(TimeStealerTargeting.canUseGift(holder, gift), "the Gift Watch has a cooldown of its own");
            state.setClockReadyAt(0L);

            TimeStealerLoadoutService.onRoleAssigned(holder, WatheRoles.KILLER);
            TimeStealerStampService.onRoleAssigned(holder, WatheRoles.KILLER);
            TimeStealerLoadoutService.tick(holder);
            check(count(holder, SparkDlcItems.timeStealerClock()) == 1
                            && count(holder, SparkDlcItems.timeStealerGiftWatch()) == 1
                            && TimeStampInventory.balance(holder) == 2,
                    "a living holder of another role keeps the Clock, the Gift Watch and the stamps");

            ItemStack droppedStamps = new ItemStack(SparkDlcItems.timeStamp(), 3);
            check(TimeStealerItemDrops.intercept(holder, droppedStamps) && droppedStamps.isEmpty()
                            && TimeStampInventory.balance(holder) == 5,
                    "refused stamps go back to a holder who is no Time Stealer: " + TimeStampInventory.balance(holder));
            ItemStack droppedClock = new ItemStack(SparkDlcItems.timeStealerClock());
            BoundItemRules.keepRefusedDrop(holder, droppedClock);
            check(droppedClock.isEmpty() && count(holder, SparkDlcItems.timeStealerClock()) == 2,
                    "a refused Clock goes back into the inventory of its living holder");

            check(TimeStealerRules.settleActor(true, true) == TimeStealerRules.SettleActor.ATTRIBUTED
                            && TimeStealerRules.settleActor(true, false) == TimeStealerRules.SettleActor.VETOED
                            && TimeStealerRules.settleActor(false, true) == TimeStealerRules.SettleActor.UNATTRIBUTED,
                    "a Clock kill is its present caster's whatever his role; an absent caster leaves it unattributed");

            round.die(holder);
            check(!TimeStealerTargeting.canUse(holder, clock), "a dead holder uses no Clock");
            TimeStealerLoadoutService.tick(holder);
            check(count(holder, SparkDlcItems.timeStealerClock()) == 0
                            && count(holder, SparkDlcItems.timeStealerGiftWatch()) == 0
                            && TimeStampInventory.balance(holder) == 0,
                    "the sweep takes the Clock, the Gift Watch and the stamps of a dead holder");
        } finally {
            TimeStealerPlayerComponent.KEY.get(round.holder).clear();
            round.restore();
        }
        context.complete();
    }

    /**
     * The Black Raven's ledger and mask in the hands of a plain killer: the server lets him open both, the Raven's
     * per-tick pass and the role-loss cleanup leave both with him (only the Feather Blade goes), and a reader binding
     * without a match record does nothing rather than fail. Dead, he opens neither (the gate that stays).
     * 普通杀手手中的黑羽鸦感知册与假面：服务端允许他打开两者；黑羽鸦的逐刻处理与失去职业时的清理都把两者留给他（只收走羽刃）；
     * 没有对局记录时的阅读者绑定不做任何事，而不是出错。死亡后两者都打不开（保留的门槛）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRavenLedgerAndMaskStayWithAHolderOfAnotherRole(TestContext context) {
        Round round = new Round(context, "raven", false);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ServerPlayerEntity holder = round.holder;
            holder.getInventory().setStack(0, new ItemStack(SparkDlcItems.blackRavenLedger()));
            holder.getInventory().setStack(1, new ItemStack(SparkDlcItems.blackRavenMask()));
            holder.getInventory().setStack(2, new ItemStack(SparkDlcItems.featherBlade()));
            check(BlackRavenLedgerItem.mayOpen(holder) && BlackRavenMaskItem.mayOpen(holder),
                    "a holder who is no Black Raven may open the ledger and the mask");

            BlackRavenDisguiseService.bindReader(holder);
            check(!BlackRavenDisguiseService.isBoundToCurrentMatch(holder),
                    "without a match record a reader is bound to nothing");
            BlackRavenPerceptionService.tick(holder, BlackRavenPerceptionPlayerComponent.KEY.get(holder));
            check(count(holder, SparkDlcItems.blackRavenLedger()) == 1
                            && count(holder, SparkDlcItems.blackRavenMask()) == 1
                            && count(holder, SparkDlcItems.featherBlade()) == 1,
                    "the ledger, the mask and the Feather Blade stay with a living holder of another role");

            round.die(holder);
            check(!BlackRavenLedgerItem.mayOpen(holder) && !BlackRavenMaskItem.mayOpen(holder),
                    "a dead holder opens neither the ledger nor the mask");
        } finally {
            BlackRavenLoadoutService.removeOwnedItems(round.holder);
            BlackRavenLoadoutService.removeFeatherBlades(round.holder);
            round.restore();
        }
        context.complete();
    }

    /**
     * The Wither Gohei in the hands of a plain killer who has no Mini Wither: with the 75 mana its shot costs every
     * holder, the click fires one crimson skull and starts the 15 s cooldown, on which a second click fires nothing.
     * Without a mana pool, or one mana short, it fires nothing (the cost that stays, owner 2026-12-01), and a holder
     * whose own Mini Wither is unlocked but not out is refused (the gate that stays). The sweep leaves the Gohei with a
     * living holder of another role and takes it once he is recorded dead.
     * 没有小凋灵的普通杀手手中的凋灵御币：付得起每个持有者都要付的 75 魔力时，点击射出一枚赤色凋灵之首并开始 15 秒冷却，
     * 冷却期间第二次点击什么也不射出。没有魔力池或差 1 点魔力时什么也不射出（保留的花费，所有者 2026-12-01）；已解锁自己的
     * 小凋灵但未召唤的持有者被拒绝（保留的门槛）。清扫把御币留给其他职业的存活持有者，一旦他被记为死亡就收走。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWitherGoheiFiresForAHolderWithoutAWither(TestContext context) {
        Round round = new Round(context, "gohei", false);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ServerPlayerEntity holder = round.holder;
            Item gohei = SparkDlcItems.witherGohei();
            round.hold(gohei);
            FireCrimsonSkullC2SPayload click = new FireCrimsonSkullC2SPayload(holder.getYaw(), holder.getPitch());

            MiniWitherPlayerComponent wither = MiniWitherPlayerComponent.KEY.get(holder);
            wither.recordCompletedTask();
            wither.recordCompletedTask();
            check(wither.isUnlocked() && !wither.isActive(), "the holder's own Mini Wither is unlocked and not out");
            CrimsonSkullFireService.fire(holder, click);
            check(round.skulls().isEmpty() && !holder.getItemCooldownManager().isCoolingDown(gohei),
                    "a holder whose own Mini Wither is not out fires nothing and pays nothing");
            wither.clear();

            // The 75 mana is the Gohei's cost for every holder (owner 2026-12-01): no mana pool, no shot.
            // 75 魔力是御币对每个持有者的花费（所有者 2026-12-01）：没有魔力池就不能射击。
            WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(holder);
            check(!mana.hasManaSystem(), "a plain killer has no mana pool");
            CrimsonSkullFireService.fire(holder, click);
            check(round.skulls().isEmpty() && !holder.getItemCooldownManager().isCoolingDown(gohei),
                    "a holder without a mana pool fires nothing and pays nothing");
            mana.setMana(MiniWitherRules.CRIMSON_MANA_COST - 1);
            CrimsonSkullFireService.fire(holder, click);
            check(round.skulls().isEmpty() && mana.getMana() == MiniWitherRules.CRIMSON_MANA_COST - 1,
                    "a holder one mana short fires nothing and pays nothing");

            mana.setMana(MiniWitherRules.CRIMSON_MANA_COST + 5);
            CrimsonSkullFireService.fire(holder, click);
            check(round.skulls().size() == 1, "a holder with no Mini Wither and enough mana fires one crimson skull: "
                    + round.skulls().size());
            check(mana.getMana() == 5, "the shot costs the Gohei's mana: " + mana.getMana());
            check(holder.getItemCooldownManager().isCoolingDown(gohei), "the shot starts the Gohei's cooldown");
            CrimsonSkullFireService.fire(holder, click);
            check(round.skulls().size() == 1, "a Gohei on cooldown fires nothing");

            WitherGoheiLoadoutService.sweep(holder);
            check(count(holder, gohei) == 1, "the sweep leaves the Gohei with a living holder of another role");
            round.die(holder);
            WitherGoheiLoadoutService.sweep(holder);
            check(count(holder, gohei) == 0, "the sweep takes the Gohei of a dead holder");
        } finally {
            MiniWitherPlayerComponent.KEY.get(round.holder).clear();
            WitchPlayerComponent.KEY.get(round.holder).clearMana();
            round.skulls().forEach(Entity::discard);
            round.restore();
        }
        context.complete();
    }

    /**
     * The Prophet's Necrology in the hands of a plain killer: the server lets him open it; the Prophet's role-change
     * handlers and per-tick pass leave the book with him; a Prophet assignment still ends with exactly one book (the
     * role's own reconcile). Dead, he does not open it (the gate that stays).
     * 普通杀手手中的先知亡者名录：服务端允许他打开；先知的换职业处理与逐刻处理都把书留给他；分配为先知时仍然恰好只有一本
     * （职业自身的校正）。死亡后打不开（保留的门槛）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNecrologyStaysWithAHolderOfAnotherRole(TestContext context) {
        Round round = new Round(context, "necrology", false);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ServerPlayerEntity holder = round.holder;
            Item book = SparkDlcItems.prophetNecrology();
            holder.getInventory().setStack(0, new ItemStack(book));
            check(ProphetNecrologyItem.mayOpen(holder), "a holder who is no Prophet may open the Necrology");

            ProphetNecrologyLoadoutService.assignForRole(holder, WatheRoles.KILLER);
            ProphetRuntime.assignForRole(holder, WatheRoles.KILLER);
            ProphetRuntime.tick(holder, ProphetPlayerComponent.KEY.get(holder));
            check(count(holder, book) == 1, "the Necrology stays with a living holder of another role");

            holder.getInventory().setStack(1, new ItemStack(book));
            ProphetNecrologyLoadoutService.assignForRole(holder, SparkDlcRoles.prophet());
            check(count(holder, book) == 1, "a Prophet assignment still ends with exactly one book: "
                    + count(holder, book));

            round.die(holder);
            check(!ProphetNecrologyItem.mayOpen(holder), "a dead holder does not open the Necrology");
        } finally {
            ProphetPlayerComponent.KEY.get(round.holder).clear();
            ProphetNecrologyLoadoutService.removeNecrology(round.holder);
            round.restore();
        }
        context.complete();
    }

    /**
     * The White Cane and the ComTac in the hands of a plain killer: the tap is accepted, opens the cane window of his
     * own component and starts the cane's cooldown, and a second tap inside that cooldown is refused (the gate that
     * stays). The role-change handler takes neither item and the sweep leaves a living holder alone; once he is
     * recorded dead the sweep strips the cane and the worn ComTac.
     * 普通杀手手中的盲杖与 ComTac：敲击被接受，开启他自身组件中的盲杖窗口并开始盲杖冷却，冷却期间第二次敲击被拒绝
     * （保留的门槛）。换职业处理不收走任何一件，清扫也不动存活的持有者；一旦他被记为死亡，清扫就会收走盲杖与佩戴中的 ComTac。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWhiteCaneTapsForAHolderOfAnotherRole(TestContext context) {
        Round round = new Round(context, "cane", false);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ServerPlayerEntity holder = round.holder;
            Item cane = SparkDlcItems.whiteCane();
            round.hold(cane);
            HeadsetSlots.set(holder, new ItemStack(SparkDlcItems.comTac()));
            check(HeadsetSlots.wears(holder, SparkDlcItems.comTac()), "the holder wears the ComTac");

            ItemStack held = holder.getMainHandStack();
            check(BlindCaneService.use(holder, held).getResult() == ActionResult.CONSUME,
                    "the tap of a holder who is no Blind is accepted");
            check(BlindComponent.KEY.get(holder).caneActiveUntilTick() > round.world.getTime()
                            && BlindCaneService.hasWindow(holder.getUuid())
                            && holder.getItemCooldownManager().isCoolingDown(cane),
                    "the tap opens the holder's own cane window and starts the cane's cooldown");
            check(BlindCaneService.use(holder, held).getResult() == ActionResult.FAIL,
                    "a second tap inside the cane's cooldown is refused");

            BlindLoadoutService.onRoleAssigned(holder, WatheRoles.KILLER);
            check(!BlindLoadoutService.stripsStray(holder) && count(holder, cane) == 1
                            && HeadsetSlots.wears(holder, SparkDlcItems.comTac()),
                    "a living holder of another role keeps the cane and the ComTac");

            round.die(holder);
            check(BlindLoadoutService.stripsStray(holder), "the sweep strips a participant who is not alive");
            BlindLoadoutService.strip(holder);
            check(count(holder, cane) == 0 && !HeadsetSlots.wears(holder, SparkDlcItems.comTac()),
                    "the strip takes the cane and the worn ComTac");
        } finally {
            BlindLoadoutService.strip(round.holder);
            round.restore();
        }
        context.complete();
    }

    private static int count(ServerPlayerEntity player, Item item) {
        return player.getInventory().count(item);
    }

    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final ServerPlayerEntity holder;
        final ServerPlayerEntity other;
        final Vec3d feet;
        private final HealthModeComponent mode;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private boolean joined;

        /**
         * @param dueHolder the holder's entity id makes the staggered 20-tick sweeps due at the world time of this
         *                  server task, so a sweep called in the test is a real one
         */
        Round(TestContext context, String name, boolean dueHolder) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            holder = dueHolder ? newDuePlayer(context, name + "_holder") : newPlayer(context, name + "_holder");
            other = newPlayer(context, name + "_other");
            feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(3, 2, 1)));
            other.setPosition(feet);
            holder.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1))));
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode, Role holderRole, Role otherRole) {
            mode.setEnabled(healthMode);
            game.addRole(holder, holderRole);
            game.addRole(other, otherRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(holder)
                    && GameFunctions.isPlayerPlayingAndAlive(other), "the faked round counts both players as alive");
        }

        /** Puts the other player into the world, where the server's own target scans find it. / 把另一名玩家放入世界。 */
        void join() {
            check(world.spawnEntity(other) && world.getEntityById(other.getId()) == other,
                    "the other player is in the world");
            joined = true;
        }

        void hold(Item item) {
            holder.getInventory().selectedSlot = 0;
            holder.getInventory().setStack(0, new ItemStack(item));
        }

        void use() {
            holder.interactionManager.interactItem(holder, world, holder.getMainHandStack(), Hand.MAIN_HAND);
        }

        /** Records the player dead, as Wathe does: a participant who is no longer playing and alive. / 把玩家记为死亡。 */
        void die(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(player.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(player), "the player is recorded dead");
        }

        boolean dead(ServerPlayerEntity player) {
            return game.isPlayerDead(player.getUuid());
        }

        List<MiniWitherSkullEntity> skulls() {
            return world.getEntitiesByClass(MiniWitherSkullEntity.class, new Box(feet, feet).expand(64.0),
                    skull -> true);
        }

        void restore() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(holder, other)) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                player.getInventory().clear();
            }
            if (joined) {
                other.remove(Entity.RemovalReason.DISCARDED);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /**
     * A player whose entity id makes {@link StaggeredSweep} due at this world time for the 20-tick sweeps. Entity ids
     * are handed out in sequence, so a few throwaway entities and players are enough to land on one.
     * 一名实体 id 使 {@link StaggeredSweep} 在当前世界时间对 20 刻清扫到期的玩家。实体 id 按顺序发放，因此创建少量一次性的
     * 实体与玩家即可落在这样的 id 上。
     */
    private static ServerPlayerEntity newDuePlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        for (int attempt = 0; attempt < 4 * SWEEP_INTERVAL_TICKS; attempt++) {
            ServerPlayerEntity player = newPlayer(context, name + "_" + attempt);
            if (StaggeredSweep.isDue(world.getTime(), player.getId(), SWEEP_INTERVAL_TICKS)) {
                return player;
            }
            for (int filler = 0; filler < attempt % 3; filler++) {
                new ArmorStandEntity(EntityType.ARMOR_STAND, world);
            }
        }
        throw new GameTestException("no test player landed on a due sweep id");
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-bound-set-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        player.changeGameMode(GameMode.SURVIVAL);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
