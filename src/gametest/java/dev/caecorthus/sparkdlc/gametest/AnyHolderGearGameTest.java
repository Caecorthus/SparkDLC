package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.BanditRevolverItem;
import dev.caecorthus.sparkdlc.item.SerialPistolItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoles;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverService;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverTomahawkService;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditAmmo;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverRules;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverService;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverShotService;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverState;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolGuardService;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolHotbar;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolShotService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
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
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Items are never bound to a role (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"), checked for the gear that used
 * to be taken away from other roles: the Tactical Tomahawk, the CQCM mask, the two serial pistols and the Bandit's
 * revolver. A living participant of a role that never owned them holds them, uses them and keeps them, with health mode
 * on (a body hit on the part the look strikes) and off (the outright kill). The roles the gear came from are holders
 * like any other (owner 2026-12-02): an Undercover swings the tomahawk in stage 1, and a Serial Killer keeps and fires a
 * pistol outside psycho mode. What stays a role's own lifecycle is checked next to it: stage 2 is entered only with the
 * mask, its gun ban deletes nothing, and the end of a psycho takes back the pair that psycho handed out, nothing else.
 *
 * <p>Every swing goes through the whole {@code AttackEntityCallback} event and every shot through the payload's
 * server entry, so each gate on the way is part of the test. The harness is {@code GunBodyDamageGameTest}'s: real
 * server players that never join but are in the world, a faked running round, one server task per test, everything
 * global put back in the {@code finally}.</p>
 *
 * 物品永不绑定角色（所有者 2026-12-01：「凡是单独作为物品永远不绑定角色」），针对过去会从其他身份身上收走的装备检验：战术斧、
 * CQCM 面具、两把连环手枪与强盗改装左轮。从未拥有它们的身份的存活参与者可以持有、使用并保留它们，血量模式开启时（落在视线所击部位的部位受击）
 * 与关闭时（直接击杀）皆然。这些装备原本所属的职业也只是普通的持有者（所有者 2026-12-02）：卧底在第一阶段就能挥动战术斧，
 * 连环杀手不在疯魔中也能保留手枪并开火。仍属于职业自身生命周期的部分在旁边一并检验：只有戴上面具才进入第二阶段，第二阶段的禁枪
 * 不删除任何物品，疯魔结束时只收回这次疯魔发放的那一对手枪。
 *
 * <p>每一次挥砍都经过完整的 {@code AttackEntityCallback} 事件，每一枪都经过数据包的服务端入口，因此途中的每道门槛都在测试之内。
 * 测试支架沿用 {@code GunBodyDamageGameTest}：从未加入但位于世界中的真实服务端玩家、伪造的进行中对局、每个测试一个服务器任务，
 * 并在 {@code finally} 中把所有全局状态恢复原状。</p>
 */
public final class AnyHolderGearGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** Heights above the victim's soles at which a look passes a leg, the chest and the head. / 视线穿过腿部、胸部与头部时距受害者脚底的高度。 */
    private static final double LEG_UP = 6 * PX;
    private static final double CHEST_UP = 20 * PX;
    private static final double HEAD_UP = 28 * PX;
    /** The victim faces south (+Z), towards its attacker. / 受害者面朝南（+Z），朝向攻击者。 */
    private static final float SOUTH = 0.0F;
    /** An attacker south of the victim looks north (-Z). / 位于受害者南侧的攻击者朝北（-Z）看。 */
    private static final float NORTH = 180.0F;
    /** Inside the tomahawk's 3 blocks. / 在战术斧的 3 格之内。 */
    private static final double SWING_DISTANCE = 2.0;
    private static final double SHOT_DISTANCE = 3.0;
    private static final BlockPos VICTIM_BLOCK = new BlockPos(1, 2, 1);
    /** Where a holder waits until it is aimed: far above the test. / 持有者在被摆好瞄准之前等待的位置：远在测试上方。 */
    private static final BlockPos ALOFT = new BlockPos(1, 40, 1);
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};
    /** A whole pool after one serial pistol shot at the chest. / 完好血量池胸部中一枪连环手枪之后。 */
    private static final int[] CHEST_SHOT = {35, 25, 70, 60, 60, 65, 65, 20, 20};

    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    /** One committed death, as Wathe reported it. / Wathe 报告的一次已落定的死亡。 */
    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- The Tactical Tomahawk / 战术斧 ----

    /**
     * A civilian who is no Undercover swings the tomahawk at a killer: a wound on the pool, a kill at the head, a kill
     * outright with health mode off.
     * 不是卧底的平民向杀手挥动战术斧：血量池上造成伤势，命中头部则击杀；血量模式关闭时直接击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianLandsTheTomahawk(TestContext context) {
        tomahawkWorksFor(context, "tomahawk_civilian", WatheRoles.CIVILIAN, WatheRoles.KILLER);
        context.complete();
    }

    /** The same for a killer holding it. / 持有它的杀手同样如此。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillerLandsTheTomahawk(TestContext context) {
        tomahawkWorksFor(context, "tomahawk_killer", WatheRoles.KILLER, WatheRoles.CIVILIAN);
        context.complete();
    }

    private static void tomahawkWorksFor(TestContext context, String name, Role holderRole, Role victimRole) {
        Round round = new Round(context, name);
        try {
            ServerPlayerEntity holder = round.enlist("holder", holderRole, ALOFT);
            ServerPlayerEntity victim = round.victim("victim", victimRole);
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            Item tomahawk = SparkDlcItems.tacticalTomahawk();
            hold(holder, new ItemStack(tomahawk));
            check(!UndercoverPlayerComponent.KEY.get(holder).isStage2(), "the holder is in no stage 2");

            // Health mode on: a wound where the look strikes, and no kill cooldown for it.
            // 血量模式开启：伤势落在视线所击之处，且不进击杀冷却。
            aim(holder, round.feet, SWING_DISTANCE, LEG_UP);
            check(swing(round, holder, victim) == ActionResult.SUCCESS, "the swing of a " + name + " is accepted");
            checkLegHit(round, body, victim, UndercoverRules.TOMAHAWK_HIT_DAMAGE, "a tomahawk swing at a leg");
            check(!holder.getItemCooldownManager().isCoolingDown(tomahawk), "a wound costs no kill cooldown");

            // A lethal hit kills through the tomahawk's own kill and cools it down.
            // 致死一击经由战术斧自身的击杀致死，并让它进入冷却。
            body.restoreAll();
            aim(holder, round.feet, SWING_DISTANCE, HEAD_UP);
            check(swing(round, holder, victim) == ActionResult.SUCCESS, "the swing at the head is accepted");
            round.checkFirstKill(victim, holder, UndercoverTomahawkService.DEATH_REASON, "a tomahawk swing at the head");
            check(holder.getItemCooldownManager().isCoolingDown(tomahawk), "a kill cools the tomahawk down");

            // Health mode off: one swing kills, wherever it lands. / 血量模式关闭：一挥即杀，无论落在何处。
            round.reviveAll();
            hold(holder, new ItemStack(tomahawk));
            holder.getItemCooldownManager().remove(tomahawk);
            round.mode.setEnabled(false);
            aim(holder, round.feet, SWING_DISTANCE, LEG_UP);
            check(swing(round, holder, victim) == ActionResult.SUCCESS, "with health mode off the swing is accepted");
            round.checkFirstKill(victim, holder, UndercoverTomahawkService.DEATH_REASON,
                    "with health mode off a tomahawk swing");
            check(holder.getItemCooldownManager().isCoolingDown(tomahawk), "and cools the tomahawk down");
        } finally {
            round.restore();
        }
    }

    /**
     * An Undercover is a holder like any other (owner 2026-12-02): in stage 1 its swing lands, with health mode on and
     * off, and neither the swing nor the Undercover's tick starts stage 2, which only the mask does.
     * 卧底也只是普通的持有者（所有者 2026-12-02）：第一阶段的挥砍无论血量模式开关都会命中；挥砍与卧底的每 tick 流程都不会让它
     * 进入第二阶段，只有面具可以。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStage1UndercoverLandsTheTomahawk(TestContext context) {
        Round round = new Round(context, "tomahawk_undercover");
        try {
            ServerPlayerEntity holder = round.enlist("holder", undercover(), ALOFT);
            ServerPlayerEntity victim = round.victim("victim", WatheRoles.KILLER);
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            UndercoverPlayerComponent stage = UndercoverPlayerComponent.KEY.get(holder);
            Item tomahawk = SparkDlcItems.tacticalTomahawk();
            hold(holder, new ItemStack(tomahawk));
            aim(holder, round.feet, SWING_DISTANCE, LEG_UP);
            check(UndercoverRoles.isUndercover(holder) && !stage.isStage2(), "the holder is a stage-1 Undercover");

            check(swing(round, holder, victim) == ActionResult.SUCCESS, "a stage-1 Undercover's swing is accepted");
            checkLegHit(round, body, victim, UndercoverRules.TOMAHAWK_HIT_DAMAGE, "a stage-1 swing at a leg");

            UndercoverService.tick(round.world);
            check(!stage.isStage2() && holder.getMainHandStack().isOf(tomahawk),
                    "holding and swinging the tomahawk starts no stage 2, and the tick leaves it alone");

            body.restoreAll();
            round.mode.setEnabled(false);
            check(swing(round, holder, victim) == ActionResult.SUCCESS,
                    "with health mode off a stage-1 Undercover's swing is accepted too");
            round.checkFirstKill(victim, holder, UndercoverTomahawkService.DEATH_REASON,
                    "with health mode off a stage-1 swing");
            check(holder.getItemCooldownManager().isCoolingDown(tomahawk), "and cools the tomahawk down");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Stage 2 never holds a gun, but its ban deletes nothing: a gun that can become an item entity falls at the
     * Undercover's feet, and a serial pistol, which never can, stays with its holder.
     * 第二阶段不持枪，但禁枪不删除任何物品：能变成掉落物的枪掉在卧底脚下，而永远不能变成掉落物的连环手枪留在持有者身上。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStage2GunBanDeletesNothing(TestContext context) {
        Round round = new Round(context, "gun_ban");
        try {
            ServerPlayerEntity holder = round.victim("holder", undercover());
            round.begin(true);
            UndercoverPlayerComponent.KEY.get(holder).enterStage2();
            ItemStack pistol = new ItemStack(SparkDlcItems.serialPistol());
            ItemStack revolver = new ItemStack(WatheItems.REVOLVER);
            check(pistol.isIn(WatheItemTags.GUNS) && revolver.isIn(WatheItemTags.GUNS), "both are guns of the ban");
            holder.getInventory().setStack(1, pistol);
            holder.getInventory().setStack(2, revolver);

            UndercoverService.tick(round.world);
            check(holder.getInventory().getStack(1) == pistol, "the ban leaves a serial pistol with its holder");
            check(holder.getInventory().getStack(2).isEmpty(), "the ban takes a revolver out of the inventory");
            List<ItemEntity> dropped = round.world.getEntitiesByClass(ItemEntity.class,
                    holder.getBoundingBox().expand(4.0), item -> item.getStack().isOf(WatheItems.REVOLVER));
            check(dropped.size() == 1, "and drops it at the Undercover's feet: " + dropped);
            dropped.forEach(Entity::discard);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The CQCM mask / CQCM 面具 ----

    /**
     * A civilian puts the mask on with its own use and the Undercover's tick leaves it, and a tomahawk in the
     * inventory, alone; wearing it starts no stage 2 for another role.
     * 平民通过面具自身的使用戴上它；卧底的每 tick 流程不会动它，也不会动背包里的战术斧；其他身份戴上它不会进入第二阶段。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anyoneWearsTheMaskAndKeepsTheGear(TestContext context) {
        Round round = new Round(context, "mask");
        try {
            ServerPlayerEntity wearer = round.victim("wearer", WatheRoles.CIVILIAN);
            round.begin(true);
            Item mask = SparkDlcItems.cqcmMask();
            Item tomahawk = SparkDlcItems.tacticalTomahawk();
            hold(wearer, new ItemStack(mask));
            wearer.getInventory().setStack(1, new ItemStack(tomahawk));

            check(wearer.getMainHandStack().use(round.world, wearer, Hand.MAIN_HAND).getResult().isAccepted(),
                    "the mask's use is accepted for a civilian");
            check(wearer.getEquippedStack(EquipmentSlot.HEAD).isOf(mask), "the mask is on the head");

            UndercoverService.tick(round.world);
            check(wearer.getEquippedStack(EquipmentSlot.HEAD).isOf(mask), "the tick leaves the worn mask alone");
            check(wearer.getInventory().getStack(1).isOf(tomahawk), "the tick leaves the tomahawk alone");
            check(!UndercoverPlayerComponent.KEY.get(wearer).isStage2(), "stage 2 stays the Undercover's");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The serial pistols / 连环手枪 ----

    /**
     * A civilian who is no Serial Killer and in no psycho mode fires both pistols and keeps them across the per-tick
     * sweep; a death takes them.
     * 不是连环杀手、也不在疯魔中的平民可以用两把手枪开火，并在每 tick 清扫后保留它们；死亡时收走。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianFiresAndKeepsTheSerialPistols(TestContext context) {
        serialPistolsWorkFor(context, "pistols_civilian", WatheRoles.CIVILIAN, WatheRoles.KILLER);
        context.complete();
    }

    /** The same for a killer of another role. / 其他身份的杀手同样如此。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillerFiresAndKeepsTheSerialPistols(TestContext context) {
        serialPistolsWorkFor(context, "pistols_killer", WatheRoles.KILLER, WatheRoles.CIVILIAN);
        context.complete();
    }

    private static void serialPistolsWorkFor(TestContext context, String name, Role holderRole, Role victimRole) {
        Round round = new Round(context, name);
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", holderRole, ALOFT);
            ServerPlayerEntity victim = round.victim("victim", victimRole);
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            Item main = SparkDlcItems.serialPistol();
            Item left = SparkDlcItems.serialLeftPistol();
            check(PlayerPsychoComponent.KEY.get(shooter).getPsychoTicks() == 0, "the holder is in no psycho mode");
            holdPistols(shooter, main, left);

            sweep(shooter);
            checkPistols(shooter, 2, "the sweep leaves a living holder alone");

            // Health mode on: the main pistol wounds where the look strikes.
            // 血量模式开启：主手枪在视线所击之处造成伤势。
            aim(shooter, round.feet, SHOT_DISTANCE, CHEST_UP);
            SerialPistolShotService.handle(shooter, victim.getId(), Hand.MAIN_HAND);
            checkPool(body, "a serial pistol at the chest", CHEST_SHOT);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "a wound kills nobody");
            check(shooter.getItemCooldownManager().isCoolingDown(main)
                            && !shooter.getItemCooldownManager().isCoolingDown(left),
                    "the shot cooled the main pistol down, and only it");

            // The left pistol fires from the off hand: lethal at the head. / 左持枪从副手开火：命中头部致死。
            aim(shooter, round.feet, SHOT_DISTANCE, HEAD_UP);
            SerialPistolShotService.handle(shooter, victim.getId(), Hand.OFF_HAND);
            round.checkFirstKill(victim, shooter, GameConstants.DeathReasons.GUN, "the left pistol at the head");
            check(shooter.getItemCooldownManager().isCoolingDown(left), "the shot cooled the left pistol down");

            // A left pistol alone lies in a hotbar slot (a purchase lands there and its guards never let it change
            // hands): it fires from the main hand. Health mode off: the shot kills outright.
            // 单独一把左持枪躺在快捷栏位里（买到的会落在那里，而栏位防护不允许它换手）：它从主手开火。血量模式关闭：这一枪直接击杀。
            round.reviveAll();
            shooter.getItemCooldownManager().remove(main);
            shooter.getItemCooldownManager().remove(left);
            hold(shooter, new ItemStack(left));
            shooter.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
            round.mode.setEnabled(false);
            aim(shooter, round.feet, SHOT_DISTANCE, CHEST_UP);
            SerialPistolShotService.handle(shooter, victim.getId(), Hand.MAIN_HAND);
            round.checkFirstKill(victim, shooter, GameConstants.DeathReasons.GUN,
                    "with health mode off a left pistol in the main hand");
            check(shooter.getItemCooldownManager().isCoolingDown(left), "and cools down");

            // Kept after the shots, taken by the holder's death. / 开火之后仍然保留，持有者死亡时收走。
            round.reviveAll();
            holdPistols(shooter, main, left);
            sweep(shooter);
            checkPistols(shooter, 2, "the sweep still leaves the holder alone");
            GameFunctions.killPlayer(shooter, true, null, GameConstants.DeathReasons.GENERIC);
            check(!GameFunctions.isPlayerPlayingAndAlive(shooter), "the holder died");
            checkPistols(shooter, 0, "a dead holder keeps no pistol");
        } finally {
            round.restore();
        }
    }

    /**
     * A Serial Killer is a holder like any other (owner 2026-12-02): outside psycho mode it keeps both pistols across
     * the sweep and fires them, with health mode on and off; a death takes them.
     * 连环杀手也只是普通的持有者（所有者 2026-12-02）：不在疯魔中时，两把手枪在清扫后仍然保留并可以开火，无论血量模式开关；
     * 死亡时收走。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSerialKillerFiresAndKeepsThePistolsOutsidePsycho(TestContext context) {
        serialPistolsWorkFor(context, "pistols_serial", Noellesroles.SERIAL_KILLER, WatheRoles.CIVILIAN);
        context.complete();
    }

    /**
     * The psycho lifecycle stays the Serial Killer's: its start seats a pair (the main pistol in a free hotbar slot,
     * the left one in the off hand) and its end, here the timer running out, takes that pair back and leaves the
     * copies the Serial Killer carried before. A {@code stopPsycho} outside psycho (Wathe's reset) takes nothing, and
     * the kept pistol still fires.
     * 疯魔的生命周期仍属于连环杀手：开始时让一对手枪就位（主手枪放进空的快捷栏位，左持枪放进副手），结束时（此处为计时耗尽）
     * 收回这一对，连环杀手原本带着的副本留下。疯魔之外的 {@code stopPsycho}（Wathe 的重置）什么也不收，留下的手枪仍可开火。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePsychoEndTakesOnlyThePairItGave(TestContext context) {
        Round round = new Round(context, "pistols_psycho_end");
        ServerPlayerEntity shooter = null;
        try {
            shooter = round.enlist("shooter", Noellesroles.SERIAL_KILLER, ALOFT);
            ServerPlayerEntity victim = round.victim("victim", WatheRoles.CIVILIAN);
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(shooter);
            PlayerInventory inventory = shooter.getInventory();
            Item main = SparkDlcItems.serialPistol();
            Item left = SparkDlcItems.serialLeftPistol();
            // Copies that are the holder's own, as a Vending Machine purchase leaves them: in hotbar slots.
            // 属于持有者自己的副本，位置与售货机购买后一致：在快捷栏位里。
            inventory.selectedSlot = 0;
            inventory.setStack(1, new ItemStack(main));
            inventory.setStack(2, new ItemStack(left));
            check(psycho.getPsychoTicks() == 0 && shooter.getOffHandStack().isEmpty(), "no psycho runs yet");

            check(psycho.startPsycho() && psycho.getPsychoTicks() > 0, "the Serial Killer's psycho starts");
            check(inventory.getStack(0).isOf(main) && shooter.getOffHandStack().isOf(left),
                    "the start seats the main pistol in the free hotbar slot and the left one in the off hand");
            checkPistols(shooter, 4, "the pair came on top of the two own copies");
            sweep(shooter);
            checkPistols(shooter, 4, "the sweep leaves a Serial Killer in psycho mode alone");

            // The timer's last tick: Wathe counts down to 0, then calls stopPsycho.
            // 计时的最后一 tick：Wathe 先倒数到 0，再调用 stopPsycho。
            psycho.psychoTicks = 1;
            psycho.serverTick();
            check(psycho.getPsychoTicks() == 0, "the psycho ended");
            check(shooter.getOffHandStack().isEmpty(), "the end takes the left pistol out of the off hand");
            check(count(shooter, main) == 1 && count(shooter, left) == 1 && inventory.getStack(2).isOf(left),
                    "the end takes one main pistol and leaves the Serial Killer's own copies: " + count(shooter, main)
                            + " main, " + count(shooter, left) + " left");

            psycho.stopPsycho();
            sweep(shooter);
            checkPistols(shooter, 2, "a stopPsycho outside psycho and the sweep take nothing");

            // The copy that stayed fires outside psycho mode. / 留下的副本在疯魔之外可以开火。
            inventory.selectedSlot = SerialPistolHotbar.findSerialPistolSlot(inventory);
            check(shooter.getMainHandStack().isOf(main), "the kept main pistol is in a hotbar slot");
            aim(shooter, round.feet, SHOT_DISTANCE, CHEST_UP);
            SerialPistolShotService.handle(shooter, victim.getId(), Hand.MAIN_HAND);
            checkPool(body, "a kept pistol outside psycho mode", CHEST_SHOT);
        } finally {
            if (shooter != null) {
                PlayerPsychoComponent.KEY.get(shooter).psychoTicks = 0;
            }
            round.restore();
        }
        context.complete();
    }

    // ---- The Bandit's revolver / 强盗改装左轮 ----

    /**
     * A civilian who is no Bandit fires a loaded Bandit revolver: a wound on the pool, a kill at the head, a kill
     * outright with health mode off; the Bandit's tick leaves the revolver with its holder.
     * 不是强盗的平民用装好子弹的强盗改装左轮开火：血量池上造成伤势，命中头部则击杀；血量模式关闭时直接击杀；强盗的每 tick 流程
     * 不会动持有者手里的左轮。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianFiresAndKeepsTheBanditRevolver(TestContext context) {
        Round round = new Round(context, "bandit_civilian");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.CIVILIAN, ALOFT);
            ServerPlayerEntity victim = round.victim("victim", WatheRoles.KILLER);
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            ItemStack gun = new ItemStack(SparkDlcItems.banditRevolver());
            int ps12 = BanditAmmo.PS12.code();
            BanditRevolverState loaded = new BanditRevolverState(0, 0, 0, List.of(ps12, ps12), List.of());
            BanditRevolverItem.write(gun, loaded);
            hold(shooter, gun);

            BanditRevolverService.tick(round.world);
            check(shooter.getMainHandStack() == gun && BanditRevolverItem.state(gun).rounds().size() == 2,
                    "the Bandit's tick leaves a civilian's loaded revolver alone");

            aim(shooter, round.feet, SHOT_DISTANCE, LEG_UP);
            BanditRevolverShotService.handle(shooter, victim.getId());
            checkLegHit(round, body, victim, BanditRevolverRules.PS12_SHOT_DAMAGE, "a PS12 at a leg");
            check(BanditRevolverItem.state(gun).rounds().size() == 1
                    && shooter.getItemCooldownManager().isCoolingDown(gun.getItem()),
                    "the shot spent its round and wrote the cooldown");

            body.restoreAll();
            shooter.getItemCooldownManager().remove(gun.getItem());
            aim(shooter, round.feet, SHOT_DISTANCE, HEAD_UP);
            BanditRevolverShotService.handle(shooter, victim.getId());
            round.checkFirstKill(victim, shooter, GameConstants.DeathReasons.GUN, "a PS12 at the head");

            round.reviveAll();
            BanditRevolverItem.write(gun, loaded);
            shooter.getItemCooldownManager().remove(gun.getItem());
            round.mode.setEnabled(false);
            aim(shooter, round.feet, SHOT_DISTANCE, LEG_UP);
            BanditRevolverShotService.handle(shooter, victim.getId());
            round.checkFirstKill(victim, shooter, GameConstants.DeathReasons.GUN, "with health mode off a PS12");
            check(BanditRevolverItem.state(gun).rounds().size() == 1, "and spent its round");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Drivers / 驱动 ----

    /**
     * A fully charged left click of {@code attacker} on {@code victim}, as the server's attack packet handler raises
     * it: the whole {@code AttackEntityCallback} event, every listener of the mod, Wathe and NoellesRoles in its phase.
     * {@code attacker} 对 {@code victim} 的一次满蓄力左键，与服务端攻击数据包处理器触发的一致：完整的
     * {@code AttackEntityCallback} 事件，本模组、Wathe 与 NoellesRoles 的每个监听器都按其阶段参与。
     */
    private static ActionResult swing(Round round, ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        charge(attacker);
        return AttackEntityCallback.EVENT.invoker().interact(attacker, round.world, Hand.MAIN_HAND, victim, null);
    }

    private static void charge(ServerPlayerEntity player) {
        try {
            Field ticks = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 100);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot charge the attack of the test player: " + failure);
        }
        check(player.getAttackCooldownProgress(0.0F) >= 1.0F, "the attack is fully charged");
    }

    /**
     * One player's turn in the pistols' per-tick sweep ({@code SerialPistolGuardService.sweep}); the tick itself walks
     * the server's player list, which a test player never joins.
     * 手枪每 tick 清扫中一名玩家的一轮（{@code SerialPistolGuardService.sweep}）；tick 本身遍历服务器的玩家列表，而测试玩家从不加入它。
     */
    private static void sweep(ServerPlayerEntity player) {
        try {
            Method sweep = SerialPistolGuardService.class.getDeclaredMethod("sweep", PlayerEntity.class);
            sweep.setAccessible(true);
            sweep.invoke(null, player);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot run the pistols' sweep: " + failure);
        }
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
        check(player.getMainHandStack() == stack, "the player holds " + stack);
    }

    /** The Serial Killer's layout: the main pistol selected in the hotbar, the left one in the off hand. / 连环杀手的布局：主手枪在快捷栏并被选中，左持枪在副手。 */
    private static void holdPistols(ServerPlayerEntity player, Item main, Item left) {
        hold(player, new ItemStack(main));
        player.setStackInHand(Hand.OFF_HAND, new ItemStack(left));
        checkPistols(player, 2, "the pistols were handed out");
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int held = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(item)) {
                held++;
            }
        }
        return held;
    }

    private static void checkPistols(ServerPlayerEntity player, int expected, String what) {
        int held = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (SerialPistolItem.isSerialPistol(player.getInventory().getStack(slot))) {
                held++;
            }
        }
        check(held == expected, what + ": " + held + " pistols instead of " + expected);
    }

    private static Role undercover() {
        return WatheRoles.ROLES.stream().filter(role -> UndercoverRoleRules.UNDERCOVER_ID.equals(role.identifier()))
                .findFirst().orElseThrow(() -> new GameTestException("the Undercover role is registered"));
    }

    // ---- Helpers / 辅助 ----

    /**
     * A hit of {@code amount} on one leg of a whole pool: that leg is emptied, the other parts share the overflow,
     * nothing is lethal and nobody died (see {@code MeleeBodyHitGameTest#checkLegHit}).
     * 一次落在完好血量池一条腿上的 {@code amount} 受击：该腿清空，其余部位分担溢出，没有任何部位致死，也无人死亡
     * （见 {@code MeleeBodyHitGameTest#checkLegHit}）。
     */
    private static void checkLegHit(Round round, BodyHealthComponent body, ServerPlayerEntity victim, float amount,
                                    String what) {
        int left = body.health(BodyPart.LEFT_LEG);
        int right = body.health(BodyPart.RIGHT_LEG);
        check((left == 0) != (right == 0), what + ": one leg is emptied: " + Arrays.toString(pool(body)));
        int total = 0;
        int whole = 0;
        for (BodyPart part : BodyPart.values()) {
            total += body.health(part);
            whole += part.maxHealth();
        }
        check(whole - total == Math.round(amount * 10), what + ": the pool lost " + (whole - total) + " for " + amount);
        check(!body.isLethal() && GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(),
                what + ": a wound, nobody died");
    }

    /**
     * Puts the attacker's eyes {@code distance} south of a victim standing at {@code feet}, two pixels off its axis,
     * looking north and pitched so that the look passes the body axis {@code targetUp} above the soles.
     * 把攻击者的眼睛放在站于 {@code feet} 处的受害者以南 {@code distance} 处、偏离其轴线两个像素，朝北看，并调整俯仰角，使视线在
     * 脚底以上 {@code targetUp} 处穿过身体轴线。
     */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double distance, double targetUp) {
        double eyeUp = attacker.getStandingEyeHeight();
        Vec3d eyes = new Vec3d(feet.x + 2 * PX, feet.y + eyeUp, feet.z + distance);
        attacker.setPosition(eyes.x, eyes.y - eyeUp, eyes.z);
        attacker.setYaw(NORTH);
        attacker.setHeadYaw(NORTH);
        attacker.bodyYaw = NORTH;
        // A positive pitch looks down. / 俯仰角为正表示向下看。
        attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, distance)));
        check(attacker.getEyePos().distanceTo(eyes) < 1.0e-6, "the attacker's eyes are where the test put them");
    }

    /** Stands the player on the block, facing south. / 让玩家站在该方块上，面朝南。 */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player, BlockPos block) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(block));
        player.setPosition(feet);
        player.setYaw(SOUTH);
        player.setHeadYaw(SOUTH);
        player.bodyYaw = SOUTH;
        player.setPitch(0.0F);
        return feet;
    }

    // ---- Harness (see GunBodyDamageGameTest) / 测试支架（见 GunBodyDamageGameTest） ----

    /**
     * A faked running round; every player is in the world, since the pistols find their target by entity id and the
     * Undercover's tick walks the world's players. Nothing global is touched before {@link #begin}; {@link #restore}
     * puts back the round status, the roles, profiles and deaths of its players, the psycho counter, the health-mode
     * switch, the round clock and the bodies, and takes its players out of the world.
     * 伪造的进行中对局；每名玩家都在世界中，因为手枪按实体 id 查找目标，卧底的每 tick 流程遍历世界中的玩家。在 {@link #begin}
     * 之前不触碰任何全局状态；{@link #restore} 会恢复对局状态、其玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟与
     * 尸体，并把其玩家移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        private final TestContext context;
        private final String name;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final List<ServerPlayerEntity> members = new ArrayList<>();
        private final List<Role> roles = new ArrayList<>();
        private final List<Vec3d> spots = new ArrayList<>();
        /** Where the victim stands. / 受害者站立的位置。 */
        Vec3d feet;

        Round(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            startRecording();
        }

        /** The victim, at the test's victim block. / 受害者，位于测试的受害者方块。 */
        ServerPlayerEntity victim(String who, Role role) {
            ServerPlayerEntity player = enlist(who, role, VICTIM_BLOCK);
            feet = spots.get(members.indexOf(player));
            return player;
        }

        /** A fresh player of the round, standing on {@code block} and in the world. / 本局的一名新玩家，站在 {@code block} 上并位于世界中。 */
        ServerPlayerEntity enlist(String who, Role role, BlockPos block) {
            ServerPlayerEntity player = newPlayer(context, name + "_" + who);
            spots.add(stand(context, player, block));
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player, who + " is in the world");
            members.add(player);
            roles.add(role);
            return player;
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            for (int index = 0; index < members.size(); index++) {
                game.addRole(members.get(index), roles.get(index));
            }
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity member : members) {
                check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(member),
                        "the faked round counts its players as alive");
            }
            KILLS.clear();
        }

        List<Kill> kills() {
            return List.copyOf(KILLS);
        }

        /**
         * The first death committed since the last check is {@code victim}'s, by {@code killer}, with the very
         * {@code reason} object. Later deaths are not judged here: a weapon's own consequence for its holder (the
         * tomahawk's 小脑) may follow.
         * 自上次检查以来落定的第一次死亡是 {@code victim} 的死亡，凶手为 {@code killer}，死因就是 {@code reason} 这个对象本身。
         * 之后的死亡不在此评判：武器自身对其持有者的后果（战术斧的小脑）可能随之发生。
         */
        void checkFirstKill(ServerPlayerEntity victim, ServerPlayerEntity killer, Identifier reason, String what) {
            check(!KILLS.isEmpty(), what + ": nobody died");
            Kill kill = KILLS.get(0);
            check(kill.victim() == victim && kill.killer() == killer && kill.reason() == reason,
                    what + ": the first death is " + kill + " of " + KILLS);
            check(!GameFunctions.isPlayerPlayingAndAlive(victim), what + ": the victim is dead");
            KILLS.clear();
        }

        /** Brings every dead player back into the round, whole and where it stood. / 让每名死亡的玩家回到对局，状态完整并站回原位。 */
        void reviveAll() {
            for (ServerPlayerEntity player : members) {
                if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                    continue;
                }
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                player.changeGameMode(GameMode.SURVIVAL);
                player.setPosition(spots.get(members.indexOf(player)));
                BodyHealthComponent.KEY.get(player).restoreAll();
                check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                        "the revived player is alive");
            }
            KILLS.clear();
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            // A holder dies wherever it was aimed, near the victim or aloft. / 持有者死在被摆放的位置，可能在受害者附近，也可能在高处。
            Box reach = new Box(feet, feet).expand(64.0);
            return world.getEntitiesByClass(PlayerBodyEntity.class, reach, corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : members) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                if (feet != null) {
                    bodiesOf(player).forEach(Entity::discard);
                }
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /**
     * Records every death Wathe commits while a {@link Round} is open. The listener is registered once and stays; it
     * does nothing outside a round of this class.
     * 在 {@link Round} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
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

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-any-holder-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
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

    private static int[] pool(BodyHealthComponent body) {
        int[] actual = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            actual[part.ordinal()] = body.health(part);
        }
        return actual;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = pool(body);
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
