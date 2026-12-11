package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.item.orafist.OraFistComponent;
import dev.caecorthus.sparkdlc.item.orafist.OraFistHold;
import dev.caecorthus.sparkdlc.item.orafist.OraFistRules;
import dev.caecorthus.sparkdlc.item.orafist.OraFistService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaTimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.check;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.cooldownTicks;
import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.invokeStatic;

/**
 * The Ora Fist (欧拉一拳, owner 2026-12-09) in the hands of players who are NOT Jotaro (iron rule: an item works for
 * whoever holds it): the bind by the aim ray, the hold on the bound player and his place in front of the holder, the
 * 20 punches that kill in both damage modes with the fist's death reason and the holder as killer, a protection that
 * answers that kill, the timeout and both cooldowns, the endings without a cooldown, a time-frozen target, and the
 * doors.
 *
 * <p>Friendly fire (owner 2026-12-11, {@code InnocentKillPunishment}): a holder of the civilian side whose twentieth
 * punch really kills a player of the civilian side dies of {@code wathe:shot_innocent} right after, with no killer. The
 * rule reads the two sides, never the role: one Jotaro holds the fist here only to show that he is judged like a plain
 * Civilian. A killer's fist, a fist that kills a killer and a punch a shield took cost the holder nothing.</p>
 *
 * 欧拉一拳（所有者 2026-12-09）在“不是”承太郎的玩家手中（铁令：物品谁拿着谁就能用）：靠瞄准射线绑定、对被绑定玩家的定身及其在
 * 持有者前方的位置、两种伤害模式下以欧拉一拳死因与持有者为击杀者的 20 拳击杀、应答这次击杀的防护、超时与两种冷却、不进入冷却的
 * 结束方式、被时停冻结的目标，以及门。
 *
 * <p>误杀（所有者 2026-12-11，{@code InnocentKillPunishment}）：平民一方的持有者的第二十拳真正杀死平民一方的玩家后，持有者随即
 * 死于 {@code wathe:shot_innocent}，没有击杀者。规则只读取双方阵营，从不读取职业：这里有一名承太郎拿着拳头，只为证明他与普通平民
 * 受到同样的判定。杀手的拳、杀死杀手的拳以及被护盾接下的一拳都不让持有者付出代价。</p>
 */
public final class OraFistGameTest implements FabricGameTest {
    /** Holder at x 2.5 looking east (yaw -90), target two blocks in front. / 持有者面向东，目标在前方两格。 */
    private static final float EAST = -90.0F;
    /** Every death Wathe committed while recording, in order. / 记录期间 Wathe 落定的每一次死亡，按先后顺序。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    private static ServerPlayerEntity holder(JotaroTestStage stage, Role role, List<String> heard) {
        // The hold spot needs ground under it (it never hangs the bound player over a drop). / 固定位置需要脚下有地面
        // （绝不把被绑定的玩家悬在落差之上）。
        stage.floor(0, 0, 7, 7);
        ServerPlayerEntity holder = stage.join("holder", role, 2.5, 4.5, EAST, heard);
        holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.oraFist()));
        return holder;
    }

    /** One real right click with the held fist. / 用手持的欧拉一拳真实右键一次。 */
    private static void click(ServerPlayerEntity holder) {
        ItemStack stack = holder.getMainHandStack();
        stack.getItem().use(holder.getWorld(), holder, Hand.MAIN_HAND);
    }

    /** Runs the fist's own server tick {@code times} times. / 运行欧拉一拳自身的服务端刻 {@code times} 次。 */
    private static void tick(JotaroTestStage stage, int times) {
        for (int i = 0; i < times; i++) {
            invokeStatic(OraFistService.class, "tick", new Class<?>[]{MinecraftServer.class},
                    stage.world.getServer());
        }
    }

    /** Punches until {@code total} have landed, two ticks apart. / 每隔两刻出一拳，直到累计 {@code total} 拳。 */
    private static void punchUpTo(JotaroTestStage stage, ServerPlayerEntity holder, int total) {
        while (OraFistService.punches(holder) < total && OraFistHold.isRushing(holder)) {
            int before = OraFistService.punches(holder);
            tick(stage, OraFistRules.MIN_PUNCH_INTERVAL_TICKS);
            click(holder);
            if (OraFistHold.isRushing(holder)) {
                check(OraFistService.punches(holder) == before + 1, "a punch two ticks later counts");
            }
        }
    }

    /** The binding click, then punches two ticks apart until the twentieth. / 绑定的一击，随后每隔两刻出一拳直到第二十拳。 */
    private static void twentyPunches(JotaroTestStage stage, ServerPlayerEntity holder) {
        click(holder);
        punchUpTo(stage, holder, 19);
        check(OraFistService.punches(holder) == 19, "nineteen punches landed: " + OraFistService.punches(holder));
        tick(stage, OraFistRules.MIN_PUNCH_INTERVAL_TICKS);
        click(holder);
    }

    /** {@code target} killed by {@code holder} with the fist's reason. / {@code target} 被 {@code holder} 以欧拉一拳死因击杀。 */
    private static boolean fistKill(Kill kill, ServerPlayerEntity target, ServerPlayerEntity holder) {
        return kill.victim() == target && kill.killer() == holder
                && SparkDlcDeathReasons.ORA_FIST.equals(kill.reason());
    }

    /**
     * The friendly-fire punishment of {@code holder}: dead of Wathe's {@code shot_innocent}, by nobody.
     * {@code holder} 的误杀惩罚：死于 Wathe 的 {@code shot_innocent}，没有击杀者。
     */
    private static boolean punished(Kill kill, ServerPlayerEntity holder) {
        return kill.victim() == holder && kill.killer() == null
                && GameConstants.DeathReasons.SHOT_INNOCENT.equals(kill.reason());
    }

    /** Starts keeping {@link #KILLS}; the listener is registered once and idle otherwise. / 开始记录；监听器只注册一次。 */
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

    /**
     * A Civilian's click binds the player on his aim ray: the bound one is held (the stun seam) and item-locked, the
     * holder is free; the bound one follows the holder to 1.6 blocks in front of him; a click one tick later does not
     * count; switching the held item does not end it.
     * 平民的点击绑定其瞄准射线上的玩家：被绑定者被定身（眩晕接缝）并锁定物品，持有者自由；被绑定者跟随持有者，保持在其前方
     * 1.6 格；一刻之后的点击不计数；切换手持物品不会结束连打。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherRoleBindsAndCarriesTheTarget(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "ob", false)) {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity holder = holder(stage, WatheRoles.CIVILIAN, heard);
            ServerPlayerEntity target = stage.join("target", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
            ServerPlayerEntity aside = stage.join("aside", WatheRoles.CIVILIAN, 2.5, 6.5, 0.0F, null);
            // 禁止使用物品 (Decree Mage, 2026-12-09): a holder bound by such a domain binds nobody; the same click
            // binds once the domain is gone. / “禁止使用物品”（律令法师，2026-12-09）：被该领域约束的持有者绑定不了任何人；
            // 领域消失后同样的点击即可绑定。
            DecreeDomainService.cast(aside, Decree.ITEM_USE);
            check(Decrees.isRestricted(holder, Decree.ITEM_USE), "the holder stands bound in the domain");
            click(holder);
            check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(target)
                            && cooldownTicks(holder, SparkDlcItems.oraFist()) == 0,
                    "a bound holder's fist binds nobody and costs no cooldown");
            DecreeDomainService.end(aside.getUuid());
            DecreeDomainService.tick(stage.world);
            click(holder);
            check(OraFistHold.isRushing(holder) && OraFistHold.isHeld(target) && !OraFistHold.isHeld(aside),
                    "the click bound the player on the ray, nobody else");
            check(OraFistService.punches(holder) == 1, "the binding click is punch 1");
            check(OraFistComponent.KEY.get(target).side() == OraFistComponent.Side.BOUND
                    && OraFistComponent.KEY.get(holder).side() == OraFistComponent.Side.RUSHING, "both sides synced");
            check(ControlExpertStun.isStunned(target) && !ControlExpertStun.isStunned(holder),
                    "the bound player is held and item-locked, the holder is free");
            check(heard.contains(OraFistRules.RUSH_KEY), "the holder reads his count: " + heard);
            check(target.getPos().distanceTo(holder.getPos().add(1.6, 0.0, 0.0)) < 1.0E-3,
                    "the bound player stands 1.6 blocks in front: " + target.getPos());

            click(holder);
            check(OraFistService.punches(holder) == 1, "a click in the same tick does not count");

            holder.setPosition(stage.at(2.5, 2.5));
            JotaroTestStage.look(holder, 0.0F);
            tick(stage, 1);
            check(target.getPos().distanceTo(holder.getPos().add(0.0, 0.0, 1.6)) < 1.0E-3,
                    "he is carried in front of the holder's new look: " + target.getPos());

            holder.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            tick(stage, 5);
            check(OraFistHold.isRushing(holder) && OraFistHold.isHeld(target), "switching items does not let go");
        }
        context.complete();
    }

    /**
     * The bound player is never hung over a drop: with the floor ending 0.5 blocks in front of the holder (an open
     * train door, a roof edge) he is held at the last sampled step that still has ground under his box, not 1.6
     * blocks out; a holder who is himself in the air with nothing under the way keeps him at the holder's own
     * position; back on the floor he is carried at 1.6 blocks again.
     * 被绑定的玩家绝不会被悬在落差之上：地面在持有者前方 0.5 格处结束时（打开的车门、车顶边缘），他被固定在碰撞箱脚下仍有地面的最后
     * 一个采样步，而不是 1.6 格之外；持有者自己身在空中、路径之下空无一物时，他留在持有者自己的位置；回到地面后又被带在 1.6 格处。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBoundPlayerIsNeverHeldOverADrop(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "ol", false)) {
            // Ground for x 0..2 only: the ledge is at x 3, the holder stands at x 2.5 looking east over it.
            // 只有 x 0..2 有地面：边缘在 x 3，持有者站在 x 2.5 面向东，朝向边缘之外。
            stage.floor(0, 0, 2, 7);
            ServerPlayerEntity holder = stage.join("holder", WatheRoles.CIVILIAN, 2.5, 4.5, EAST, null);
            holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.oraFist()));
            ServerPlayerEntity target = stage.join("target", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
            click(holder);
            check(OraFistHold.isRushing(holder) && OraFistHold.isHeld(target), "the click bound the player over the drop");
            double out = target.getX() - holder.getX();
            // Steps of 0.2: the box (0.6 wide) leaves the floor after the third. / 每步 0.2：碰撞箱（宽 0.6）在第三步之后离开地面。
            check(Math.abs(out - 0.6) < 1.0E-3 && Math.abs(target.getY() - holder.getY()) < 1.0E-6
                    && Math.abs(target.getZ() - holder.getZ()) < 1.0E-6,
                    "he is held at the last step with ground under him, not over the drop: " + target.getPos());
            check(target.getBoundingBox().minX < stage.at(3.0, 0.0).x, "his box still stands on the floor");
            tick(stage, 3);
            check(Math.abs(target.getX() - holder.getX() - 0.6) < 1.0E-3 && GameFunctions.isPlayerPlayingAndAlive(target),
                    "he stays there while the rush runs: " + target.getPos());

            // The holder in the air beyond the ledge (a jump off the edge): nothing under any step.
            // 持有者在边缘之外的空中（从边缘跳出）：任何一步之下都空无一物。
            holder.setPosition(stage.at(5.5, 4.5).add(0.0, 1.0, 0.0));
            tick(stage, 1);
            check(target.getPos().distanceTo(holder.getPos()) < 1.0E-3,
                    "with no ground under the way he stays at the holder's own position: " + target.getPos());

            // Back on the floor, looking along it. / 回到地面上，沿地面方向看。
            holder.setPosition(stage.at(0.5, 4.5));
            tick(stage, 1);
            check(target.getPos().distanceTo(holder.getPos().add(1.6, 0.0, 0.0)) < 1.0E-3,
                    "on solid ground he is carried 1.6 blocks in front again: " + target.getPos());
        }
        context.complete();
    }

    /**
     * Twenty punches kill, in classic mode and in health mode alike: the fist's death reason, the holder as killer,
     * then 12 s on the item. The target is a Killer, so the Civilian holder is not punished: one death, and he lives.
     * 二十拳击杀，经典模式与健康模式相同：欧拉一拳死因、持有者为击杀者，随后物品冷却 12 秒。目标是杀手，因此平民持有者不受罚：
     * 只有一次死亡，他活着。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void twentyPunchesKillInBothDamageModes(TestContext context) {
        startRecording();
        try {
            for (boolean healthMode : new boolean[]{false, true}) {
                try (JotaroTestStage stage = new JotaroTestStage(context, healthMode ? "oh" : "oc", healthMode)) {
                    ServerPlayerEntity holder = holder(stage, WatheRoles.CIVILIAN, null);
                    ServerPlayerEntity target = stage.join("target", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
                    KILLS.clear();
                    click(holder);
                    punchUpTo(stage, holder, 19);
                    check(OraFistService.punches(holder) == 19 && GameFunctions.isPlayerPlayingAndAlive(target),
                            "nineteen punches do not kill (health mode " + healthMode + ")");
                    check(target.getHealth() == target.getMaxHealth(), "and do no damage");
                    tick(stage, OraFistRules.MIN_PUNCH_INTERVAL_TICKS);
                    click(holder);
                    check(stage.game.isPlayerDead(target.getUuid()), "the twentieth kills (health mode " + healthMode
                            + ")");
                    DeathCause cause = DeathCause.last(target);
                    check(cause != null && SparkDlcDeathReasons.ORA_FIST.equals(cause.weapon())
                            && cause.attacker() == holder, "the fist's reason, the holder as killer: " + cause);
                    check(KILLS.size() == 1 && fistKill(KILLS.get(0), target, holder)
                                    && GameFunctions.isPlayerPlayingAndAlive(holder),
                            "a Civilian who killed a Killer is not punished: one death, the holder lives (health mode "
                                    + healthMode + "): " + KILLS);
                    check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(target), "the rush is over");
                    check(cooldownTicks(holder, SparkDlcItems.oraFist()) == 12 * 20, "12 s on the item: "
                            + cooldownTicks(holder, SparkDlcItems.oraFist()));
                }
            }
        } finally {
            stopRecording();
        }
        context.complete();
    }

    /**
     * Friendly fire, in both damage modes: a Civilian whose twentieth punch kills a Civilian dies of
     * {@code shot_innocent} right after, by nobody (two deaths, in that order). The rule reads the sides, not the roles:
     * a Maid Sakuya who kills a Civilian and a Jotaro who kills a Maid Sakuya pay the same.
     * 误杀，两种伤害模式皆然：第二十拳杀死平民的平民随即死于 {@code shot_innocent}，没有击杀者（两次死亡，按此顺序）。规则只读取
     * 阵营，不读取职业：杀死平民的女仆长咲夜与杀死女仆长咲夜的承太郎付出同样的代价。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianSideHolderWhoKillsACivilianSidePlayerDiesOfShotInnocent(TestContext context) {
        startRecording();
        try {
            killsHimselfToo(context, "ofc", false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            killsHimselfToo(context, "ofh", true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            killsHimselfToo(context, "ofs", false, SparkDlcRoles.maidSakuya(), WatheRoles.CIVILIAN);
            killsHimselfToo(context, "ofj", false, SparkDlcRoles.jotaro(), SparkDlcRoles.maidSakuya());
        } finally {
            stopRecording();
        }
        context.complete();
    }

    private static void killsHimselfToo(TestContext context, String name, boolean healthMode, Role holderRole,
                                        Role targetRole) {
        try (JotaroTestStage stage = new JotaroTestStage(context, name, healthMode)) {
            ServerPlayerEntity holder = holder(stage, holderRole, null);
            ServerPlayerEntity target = stage.join("target", targetRole, 4.5, 4.5, 0.0F, null);
            String who = holderRole.identifier() + " on " + targetRole.identifier() + " (health mode " + healthMode
                    + "): ";
            KILLS.clear();
            twentyPunches(stage, holder);
            check(KILLS.size() == 2 && fistKill(KILLS.get(0), target, holder) && punished(KILLS.get(1), holder),
                    who + "the target dies by the fist, then the holder of shot_innocent: " + KILLS);
            check(stage.game.isPlayerDead(target.getUuid()) && stage.game.isPlayerDead(holder.getUuid()),
                    who + "both are dead");
            check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(target), who + "the rush is over");
        }
    }

    /**
     * A Killer's twentieth punch on a Civilian is an ordinary kill in both damage modes: one death, the holder lives.
     * 杀手对平民打出的第二十拳在两种伤害模式下都是普通击杀：只有一次死亡，持有者活着。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillerWhoPunchesACivilianToDeathIsNotPunished(TestContext context) {
        startRecording();
        try {
            for (boolean healthMode : new boolean[]{false, true}) {
                try (JotaroTestStage stage = new JotaroTestStage(context, healthMode ? "okh" : "okc", healthMode)) {
                    ServerPlayerEntity holder = holder(stage, WatheRoles.KILLER, null);
                    ServerPlayerEntity target = stage.join("target", WatheRoles.CIVILIAN, 4.5, 4.5, 0.0F, null);
                    KILLS.clear();
                    twentyPunches(stage, holder);
                    check(KILLS.size() == 1 && fistKill(KILLS.get(0), target, holder),
                            "a Killer's fist kills the Civilian and nobody else (health mode " + healthMode + "): "
                                    + KILLS);
                    check(GameFunctions.isPlayerPlayingAndAlive(holder), "a Killer's fist is never punished");
                }
            }
        } finally {
            stopRecording();
        }
        context.complete();
    }

    /**
     * A Civilian whose twentieth punch a shield takes (the Guardian Angel's, on a Civilian) killed nobody: the shield is
     * spent, both live, and nothing is paid.
     * 平民的第二十拳被护盾接下时（平民身上的守护天使护盾）没有杀死任何人：护盾被消耗，双方都活着，不付出任何代价。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianSavedFromTheTwentiethPunchCostsTheHolderNothing(TestContext context) {
        startRecording();
        try (JotaroTestStage stage = new JotaroTestStage(context, "osh", false)) {
            ServerPlayerEntity holder = holder(stage, WatheRoles.CIVILIAN, null);
            ServerPlayerEntity target = stage.join("target", WatheRoles.CIVILIAN, 4.5, 4.5, 0.0F, null);
            target.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            try {
                check(target.hasStatusEffect(GuardianAngelEffects.guardianShield()), "the target carries the shield");
                twentyPunches(stage, holder);
                check(!target.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                        "the shield took the twentieth punch and is spent");
                check(KILLS.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(target)
                                && GameFunctions.isPlayerPlayingAndAlive(holder),
                        "a saved target costs the holder nothing: " + KILLS);
                check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(target), "the rush is over");
            } finally {
                target.removeStatusEffect(GuardianAngelEffects.guardianShield());
            }
        } finally {
            stopRecording();
        }
        context.complete();
    }

    /**
     * The kill is offered to protections: a killer's twentieth punch on a Barbarian with 150 coins starts the berserk
     * form instead of killing him.
     * 击杀会交给防护应答：杀手对持有 150 金币的野人打出的第二十拳会触发魔了形态，而不是杀死他。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aProtectionAnswersTheTwentiethPunch(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "op", false)) {
            ServerPlayerEntity holder = holder(stage, WatheRoles.KILLER, null);
            ServerPlayerEntity target = stage.join("target", SparkDlcRoles.barbarian(), 4.5, 4.5, 0.0F, null);
            PlayerShopComponent.KEY.get(target).setBalance(BarbarianRules.BERSERK_COINS);
            click(holder);
            punchUpTo(stage, holder, 19);
            tick(stage, OraFistRules.MIN_PUNCH_INTERVAL_TICKS);
            click(holder);
            check(!stage.game.isPlayerDead(target.getUuid()) && BarbarianBerserkService.inForm(target),
                    "the Barbarian's protection answered the kill");
            check(!OraFistHold.isHeld(target) && cooldownTicks(holder, SparkDlcItems.oraFist()) == 12 * 20,
                    "the rush is over and the item cools down all the same");
        }
        context.complete();
    }

    /**
     * Nineteen punches and no twentieth: after 6 s the bound player is free again, alive, and the item cools down
     * 6 s. A click that misses the bound player does not count.
     * 打了十九拳而没有第二十拳：6 秒后被绑定玩家恢复自由且存活，物品冷却 6 秒。没有打中被绑定玩家的点击不计数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRushThatRunsOutLetsGoWithHalfTheCooldown(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "ot", false)) {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity holder = holder(stage, SparkDlcRoles.maidSakuya(), heard);
            ServerPlayerEntity target = stage.join("target", WatheRoles.CIVILIAN, 4.5, 4.5, 0.0F, null);
            click(holder);
            punchUpTo(stage, holder, 19);
            JotaroTestStage.look(holder, 90.0F);
            tick(stage, OraFistRules.MIN_PUNCH_INTERVAL_TICKS);
            // The tick carried him in front of the new look; aim away again before the click.
            // 这一刻已把他带到新的视线前方；点击之前再次移开准星。
            JotaroTestStage.look(holder, EAST);
            click(holder);
            check(OraFistService.punches(holder) == 19, "a click that misses the bound player does not count");
            tick(stage, OraFistRules.RUSH_TICKS);
            check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(target)
                    && !ControlExpertStun.isStunned(target), "after 6 s the bound player is free");
            check(GameFunctions.isPlayerPlayingAndAlive(target), "and alive");
            check(heard.contains(OraFistRules.TIMEOUT_KEY), "the holder is told: " + heard);
            int left = cooldownTicks(holder, SparkDlcItems.oraFist());
            check(left == 6 * 20, "6 s on the item: " + left);
        }
        context.complete();
    }

    /** The holder's death and the bound player's death end the rush without a cooldown. / 任一方死亡结束连打且无冷却。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDeathOnEitherSideEndsItWithoutACooldown(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "od", false)) {
            ServerPlayerEntity holder = holder(stage, WatheRoles.CIVILIAN, null);
            ServerPlayerEntity target = stage.join("target", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
            ServerPlayerEntity other = stage.join("other", WatheRoles.CIVILIAN, 2.5, 6.5, 0.0F, null);
            click(holder);
            check(OraFistHold.isHeld(target), "bound");
            GameFunctions.killPlayer(target, true, other, GameConstants.DeathReasons.GUN);
            check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(target), "the bound player's death ends it");
            check(cooldownTicks(holder, SparkDlcItems.oraFist()) == 0, "without a cooldown");

            ServerPlayerEntity second = stage.join("second", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
            click(holder);
            check(OraFistHold.isHeld(second), "bound again at once");
            GameFunctions.killPlayer(holder, true, other, GameConstants.DeathReasons.GUN);
            check(!OraFistHold.isRushing(holder) && !OraFistHold.isHeld(second)
                    && !ControlExpertStun.isStunned(second), "the holder's death ends it");
            check(cooldownTicks(holder, SparkDlcItems.oraFist()) == 0, "without a cooldown");
        }
        context.complete();
    }

    /**
     * In a time stop a holder who moves binds a frozen player, and the punches go on counting though the world clock
     * stands still; the twentieth kills.
     * 时停中能行动的持有者可以绑定被冻结的玩家，尽管世界时钟静止，出拳仍继续计数；第二十拳击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void itWorksOnATimeFrozenTarget(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "of", false)) {
            ServerPlayerEntity holder = holder(stage, SparkDlcRoles.maidSakuya(), null);
            ServerPlayerEntity target = stage.join("target", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
            MaidSakuyaTimeStopService.tryUse(holder);
            check(TimeStops.isActive(holder) && TimeStops.isFrozen(target) && !TimeStops.isFrozen(holder),
                    "a time stop runs, the target is frozen");
            long clock = stage.world.getTime();
            click(holder);
            check(OraFistHold.isHeld(target), "a frozen player is bound");
            punchUpTo(stage, holder, 19);
            check(OraFistService.punches(holder) == 19 && stage.world.getTime() == clock,
                    "the punches count while the world clock stands still");
            tick(stage, OraFistRules.MIN_PUNCH_INTERVAL_TICKS);
            click(holder);
            check(stage.game.isPlayerDead(target.getUuid()), "and the twentieth kills");
        }
        context.complete();
    }

    /**
     * The fist opens a closed train door for a Civilian and leaves a jammed one shut.
     * 欧拉一拳为平民打开关着的列车门，被卡住的门保持关闭。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void itOpensATrainDoorButNotAJammedOne(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "oo", false)) {
            ServerPlayerEntity holder = holder(stage, WatheRoles.CIVILIAN, null);
            BlockPos lower = context.getAbsolutePos(new BlockPos(4, 2, 4));
            BlockState state = WatheBlocks.NAVY_STEEL_DOOR.getDefaultState();
            stage.world.setBlockState(lower, state.with(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER));
            stage.world.setBlockState(lower.up(), state.with(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER));
            try {
                check(stage.world.getBlockEntity(lower) instanceof SmallDoorBlockEntity, "a train door stands");
                SmallDoorBlockEntity door = (SmallDoorBlockEntity) stage.world.getBlockEntity(lower);
                BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(lower), Direction.WEST, lower, false);
                check(!door.isOpen(), "closed");
                door.jam();
                stage.world.getBlockState(lower).onUse(stage.world, holder, hit);
                check(!door.isOpen(), "a jammed door stays shut");
                door.setJammed(0);
                stage.world.getBlockState(lower).onUse(stage.world, holder, hit);
                check(door.isOpen(), "the fist opens a closed train door");
                check(cooldownTicks(holder, SparkDlcItems.oraFist()) == 0, "free of any cooldown");
            } finally {
                stage.world.setBlockState(lower.up(), Blocks.AIR.getDefaultState());
                stage.world.setBlockState(lower, Blocks.AIR.getDefaultState());
            }
        }
        context.complete();
    }
}
