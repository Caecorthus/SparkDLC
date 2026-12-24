package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.client.item.blade.BladeClientRules;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.item.ninja.NinjaKnifeItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.NonPlayerTargetWeapons;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeComponent;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeService;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedWeapons;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.killer.combat.CloseQuartersService;
import dev.caecorthus.sparkdlc.trait.killer.combat.ForcedMeleeCooldownService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * The Wathe knife in body-health mode ({@code item.blade}, {@code item.knife}): the pure rules, the plain click, the
 * raised stance and what ends it, the instant sharpening of the Veteran and the Scavenger, and the stab on every
 * server path of the knife (Wathe's receiver for the plain knife and the Scavenger, the Veteran's and the Silencer's
 * takeovers), with health mode on and off. The stabs go
 * through {@code KnifeStabPayload.Receiver.receive} itself, with every handler the mod hooks on it, so what is checked
 * is what a real packet does. The expected body points are worked out by hand from the rules (a stab is 7 vanilla
 * points, 70 body points, on the one part its ray strikes).
 *
 * <p>The harness is that of {@code BodyDamageGameTest}: real server players that never join, a faked running round,
 * one server task per test, and a {@code finally} that puts every global back. Two things are added. The victim of a
 * stab is put into the world for the length of the test, because Wathe's receiver looks its target up by entity id;
 * it is taken out again in the {@code finally}. And a server tick of the attacker's stance is run by calling the
 * component's own {@code serverTick()}, which is what the server calls: the players are never ticked.</p>
 *
 * 部位血量模式下的 Wathe 小刀（{@code item.blade}、{@code item.knife}）：纯规则、普通左键、举刀架势及其结束条件、老兵与清道夫的
 * “立刻磨好”，以及小刀每条服务端路径上的刺击（普通小刀与清道夫所走的 Wathe 接收器、老兵与静语者的接管），血量模式开启与关闭两种情况。刺击直接经过
 * {@code KnifeStabPayload.Receiver.receive}，连同本模组挂在其上的全部处理器，因此检验的就是真实数据包的行为。期望的部位点数依据
 * 规则手工算出（一刺为 7 点原版伤害，即 70 点部位伤害，落在其射线击中的那一个部位上）。
 *
 * <p>测试支架沿用 {@code BodyDamageGameTest}：从未加入的真实服务端玩家、伪造的进行中对局、每个测试一个服务器任务，并在
 * {@code finally} 中把所有全局状态恢复原状。另外增加两点。刺击的受害者在测试期间被放入世界，因为 Wathe 的接收器按实体 id 查找
 * 目标；它会在 {@code finally} 中被移出。攻击者架势的一个服务端刻通过调用组件自身的 {@code serverTick()} 来执行——服务器调用的
 * 正是它：这些玩家从不被 tick。</p>
 */
public final class KnifeBladeGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim the attacker's eyes are. / 攻击者的眼睛位于受害者前方的距离。 */
    private static final double STRIKE_DISTANCE = 2.0;
    /** The victim faces west (-X). / 受害者面朝西（-X）。 */
    private static final float VICTIM_YAW = 90.0F;
    /** An attacker in front of that victim looks east (+X). / 位于该受害者前方的攻击者朝东（+X）看。 */
    private static final float STRIKER_YAW = -90.0F;
    /** Heights above the victim's soles at which a look passes the chest and the head. / 视线穿过胸部与头部时距受害者脚底的高度。 */
    private static final double CHEST_UP = 20 * PX;
    private static final double HEAD_UP = 28 * PX;
    /**
     * Heights at which a look passes the abdomen (between the hips at 12 px and the waist at 16.8 px) and a leg.
     * 视线穿过腹部（髋部 12 像素与腰部 16.8 像素之间）与一条腿时的高度。
     */
    private static final double ABDOMEN_UP = 14 * PX;
    private static final double LEG_UP = 6 * PX;
    private static final Identifier TRAIT_CLOSE_QUARTERS = SparkDLC.id("close_quarters");

    /**
     * The owner's numbers and the pure decisions: a plain click is 0.1 (1 body point), a stab 7 (70), the stance 200
     * ticks; a charge is complete from the windup tick on; a completed charge raises the stance once per use and
     * never for a holder who is always ready; a holder who sharpens at once has the stance raised by the press of the
     * use key; a stab is accepted only with the blade in the main hand, off cooldown, from the stance or always
     * ready, once per tick; and a blow costs a kill where the pool did not apply or it was lethal. The knife itself
     * has nobody who is always ready: its Veteran and Scavenger sharpen at once and stab from the stance. A profile
     * carries the numbers of the other blades.
     * 所有者给定的数值与纯判定：普通左键 0.1（1 点部位伤害），刺击 7（70 点），架势 200 刻；蓄力自前摇那一刻起算完成；完成的蓄力
     * 每次使用只举起一次架势，对随时可刺的持有者从不举起；能立刻磨好的持有者按下使用键即举起架势；只有刀在主手、不在冷却、
     * 处于架势或随时可刺、且每刻一次的刺击才被接受；血量池不适用或一击致命时，这一击才付出击杀的代价。小刀本身没有随时可刺的
     * 持有者：它的老兵与清道夫是立刻磨好，并从架势中刺出。配置可以承载其他刀刃的数值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRulesOfTheBladeArePure(TestContext context) {
        check(BladeRules.KNIFE_PLAIN_DAMAGE == 0.1F && BodyDamageRules.fromVanilla(BladeRules.KNIFE_PLAIN_DAMAGE) == 1,
                "a plain knife click is 0.1, one body point");
        check(BladeRules.KNIFE_STAB_DAMAGE == 7.0F && BodyDamageRules.fromVanilla(BladeRules.KNIFE_STAB_DAMAGE) == 70,
                "a knife stab is 7, seventy body points");
        check(BladeRules.STANCE_TICKS == 200, "the stance lasts 200 ticks: " + BladeRules.STANCE_TICKS);
        check(MeleeAttackDamage.of(new ItemStack(WatheItems.KNIFE)) == 0.1F && WatheKnife.PROFILE.stabDamage() == 7.0F
                        && WatheKnife.PROFILE.stanceTicks() == 200 && WatheKnife.PROFILE.reach() == 3.0,
                "the knife's attribute and profile carry the knife's numbers");
        check(WatheKnife.PROFILE.deathReason() == GameConstants.DeathReasons.KNIFE,
                "the knife kills with Wathe's own KNIFE constant, the same instance");
        check(WatheKnife.PROFILE.matches(new ItemStack(WatheItems.KNIFE))
                        && !WatheKnife.PROFILE.matches(new ItemStack(WatheItems.BAT))
                        && !WatheKnife.PROFILE.matches(ItemStack.EMPTY),
                "the knife's profile is the Wathe knife and nothing else");

        check(!BladeRules.sharpened(10, 11) && BladeRules.sharpened(11, 11) && BladeRules.sharpened(100, 11),
                "a charge is complete from its windup tick on");
        check(!BladeRules.sharpened(100, 0) && !BladeRules.sharpened(100, -1),
                "a weapon without a windup is never sharpened");

        check(!BladeRules.sharpenedAtRelease(8, 11) && BladeRules.sharpenedAtRelease(9, 11)
                        && !BladeRules.sharpenedAtRelease(0, 3) && BladeRules.sharpenedAtRelease(1, 3)
                        && !BladeRules.sharpenedAtRelease(100, 0),
                "a release counts a charge as complete two ticks early, never before the first held tick");

        check(BladeRules.raises(true, false, false, false), "a completed charge raises the stance");
        check(!BladeRules.raises(false, false, false, false), "an incomplete charge raises nothing");
        check(!BladeRules.raises(true, true, false, false), "one item use raises the stance once");
        check(!BladeRules.raises(true, false, true, false), "a running stance is not raised again");
        check(!BladeRules.raises(true, false, false, true), "a holder who is always ready has no stance");

        check(BladeRules.sharpensAtOnce(true, true, false, false, false),
                "the use key of an instant holder sharpens at once");
        check(!BladeRules.sharpensAtOnce(false, true, false, false, false), "nobody else sharpens at once");
        check(!BladeRules.sharpensAtOnce(true, false, false, false, false),
                "no instant sharpening where no stance may be raised");
        check(!BladeRules.sharpensAtOnce(true, true, true, false, false), "a running stance is not raised again at once");
        check(!BladeRules.sharpensAtOnce(true, true, false, true, false), "a cooling blade is not sharpened at once");
        check(!BladeRules.sharpensAtOnce(true, true, false, false, true),
                "a blocked weapon action sharpens nothing at once");
        check(!WatheKnife.PROFILE.alwaysReady(null), "nobody stabs with the knife without the stance");

        check(BladeRules.keepsStance(true, true, true, true, false), "a stance with nothing against it goes on");
        check(!BladeRules.keepsStance(false, true, true, true, false), "health mode off ends the stance");
        check(!BladeRules.keepsStance(true, false, true, true, false), "leaving the round ends the stance");
        check(!BladeRules.keepsStance(true, true, false, true, false), "another main-hand item ends the stance");
        check(!BladeRules.keepsStance(true, true, true, false, false), "another hotbar slot ends the stance");
        check(!BladeRules.keepsStance(true, true, true, true, true), "a cooldown ends the stance");

        check(BladeRules.acceptsStab(true, false, true, true, false, false), "a stab from the stance is accepted");
        check(BladeRules.acceptsStab(true, false, false, false, true, false), "a stab of an always-ready holder is accepted");
        check(!BladeRules.acceptsStab(true, false, false, true, false, false), "a stab outside the stance is refused");
        check(!BladeRules.acceptsStab(true, false, true, false, false, false),
                "a stab from a stance with no stab left is refused");
        check(!BladeRules.acceptsStab(false, false, true, true, true, false), "a stab without the blade in the main hand");
        check(!BladeRules.acceptsStab(true, true, true, true, true, false), "a stab with the blade cooling down");
        check(!BladeRules.acceptsStab(true, false, true, true, true, true), "a second stab in one server tick");
        // Owner, 2026-12-03: three stabs a stance; 10 s after a stance without a stab, 33 % of the kill cooldown per
        // stab, nothing where a kill costs no cooldown. / 所有者，2026-12-03：每次架势三刺；一刺未出 10 秒，每刺击杀冷却的
        // 33%，击杀不付冷却之处不付。
        check(BladeRules.hasStabsLeft(0) && BladeRules.hasStabsLeft(2) && !BladeRules.hasStabsLeft(3),
                "a stance allows three stabs");
        check(BladeRules.stanceCooldownTicks(0, 1200) == 200, "no stab: 10 s");
        check(BladeRules.stanceCooldownTicks(1, 1200) == 396, "one stab: 33 % of a minute");
        check(BladeRules.stanceCooldownTicks(2, 1200) == 792, "two stabs: 66 %");
        check(BladeRules.stanceCooldownTicks(3, 1200) == 1188, "three stabs: 99 %");
        check(BladeRules.stanceCooldownTicks(1, 200) == 66, "one stab of a 10 s kill cooldown: 66 ticks");
        check(BladeRules.stanceCooldownTicks(1, 1) == 1, "the share is rounded up");
        check(BladeRules.stanceCooldownTicks(0, 0) == 0 && BladeRules.stanceCooldownTicks(3, 0) == 0,
                "no kill cooldown, no stance cooldown");

        check(BladeRules.costsAKill(false, false) && BladeRules.costsAKill(false, true)
                && BladeRules.costsAKill(true, true), "a kill attempt and a lethal blow cost a kill");
        check(!BladeRules.costsAKill(true, false), "a blow the victim survived costs nothing");
        check(BladeRules.tickDown(200) == 199 && BladeRules.tickDown(1) == 0 && BladeRules.tickDown(0) == 0,
                "the stance counts down to zero and stops there");

        // The other blades' shapes (their real profiles: BladeWeaponsGameTest): a profile is all a weapon needs.
        // 其他刀刃的形态（真实配置见 BladeWeaponsGameTest）：一把武器只需要一个配置。
        BladeProfile kunai = BladeProfile.of(Items.STICK, GameConstants.DeathReasons.KNIFE)
                .stabDamage(BladeRules.KUNAI_STAB_DAMAGE)
                .reach(4.0)
                .alwaysReadyFor(holder -> true)
                .build();
        check(BladeRules.KUNAI_PLAIN_DAMAGE == 0.2F && kunai.stabDamage() == 10.0F && kunai.reach() == 4.0
                        && kunai.alwaysReady(null) && kunai.windupTicks(null, new ItemStack(Items.STICK)) <= 0
                        && !kunai.sharpensInstantly(null),
                "the Kunai: 0.2 / 10, always ready, never sharpened");
        BladeProfile crossSword = BladeProfile.of(stack -> stack.isOf(Items.BLAZE_ROD), GameConstants.DeathReasons.KNIFE)
                .stabDamage(BladeRules.CROSS_SWORD_STAB_DAMAGE)
                .sharpenedAfter((holder, stack) -> 11)
                .stanceTicks(100)
                .build();
        check(BladeRules.CROSS_SWORD_PLAIN_DAMAGE == 0.5F && crossSword.stabDamage() == 12.0F
                        && crossSword.stanceTicks() == 100
                        && crossSword.windupTicks(null, new ItemStack(Items.BLAZE_ROD)) == 11
                        && !crossSword.alwaysReady(null) && !crossSword.sharpensInstantly(null),
                "the Cross Sword: 0.5 / 12, sharpened");
        check(BladeRules.VENDETTA_KNIFE_PLAIN_DAMAGE == 0.1F && BladeRules.VENDETTA_KNIFE_STAB_DAMAGE == 7.0F
                        && BladeRules.SWORDFISH_PLAIN_DAMAGE == 0.1F && BladeRules.SWORDFISH_STAB_DAMAGE == 7.0F,
                "the Vendetta knife and the Swordfish: 0.1 / 7");
        context.complete();
    }

    /**
     * A plain left-click with the knife: one body point on the part the look strikes, whatever the attack charge
     * (an uncharged vanilla click would be worth two), with vanilla's hurt cooldown still refusing a second click
     * inside its window. A click that empties a vital part kills with {@code wathe:knife_stab}, puts the knife on
     * Wathe's cooldown and ends the stance. With health mode off the click touches nothing.
     * 手持小刀的普通左键：对视线击中的部位造成 1 点部位伤害，与攻击蓄力无关（未蓄力的原版左键本会折合 2 点），原版受击冷却
     * 仍然会拒绝窗口内的第二次点击。打空要害部位的一击以 {@code wathe:knife_stab} 击杀，让小刀进入 Wathe 的冷却并结束架势。
     * 血量模式关闭时，这一击不改变任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlainKnifeClickIsOneBodyPointAndKillsAsAKnife(TestContext context) {
        Round round = new Round(context, "click");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            aim(attacker, round.feet, CHEST_UP);

            attacker.attack(victim);
            checkPool(round.body, "a knife click with health mode off", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(victim.getUuid()), "a knife click with health mode off kills nobody");

            round.mode.setEnabled(true);
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "one knife click at the chest", 35, 84, 70, 60, 60, 65, 65, 20, 20);
            // The first click was uncharged (0.2 of vanilla's damage). A fully charged one inside the window would
            // pass vanilla's hurt cooldown by the difference if the cooldown saw vanilla's numbers; it sees 0.1 twice.
            // 第一次点击没有蓄力（原版伤害的 0.2 倍）。若受击冷却看到的是原版数值，窗口内蓄满的一击会以差额穿过冷却；
            // 而它两次看到的都是 0.1。
            chargeAttack(attacker);
            attacker.attack(victim);
            checkPool(round.body, "a second, fully charged click inside the hurt cooldown", 35, 84, 70, 60, 60, 65, 65, 20, 20);
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "a click after the hurt cooldown", 35, 83, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker), "a click the victim survived starts no cooldown");

            round.sharpen();
            round.body.setHealth(BodyPart.CHEST, 1);
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            check(round.game.isPlayerDead(victim.getUuid()), "a click that empties the chest kills");
            round.checkKnifeBody(victim);
            check(cooldownTicks(attacker) == 30 * 20, "a lethal click costs 30 s");
            check(!round.stance.isActive(), "a lethal click ends the stance");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The plain click reads the attack damage of the stack that hits ({@code MeleeAttackDamage.of}), not a number of
     * the item: a knife stack whose base attack-damage modifier was patched to a total of 0.3 clicks for three body
     * points, and the knife as it is registered, in the same hand right after, for one.
     * 普通左键读取的是用来打击的物品堆的攻击伤害（{@code MeleeAttackDamage.of}），而不是物品的某个固定数值：基础攻击伤害修饰被改写为
     * 合计 0.3 的小刀物品堆一击造成 3 点部位伤害，紧接着换到同一只手上的原样小刀则造成 1 点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlainKnifeClickReadsTheAttackDamageOfItsStack(TestContext context) {
        Round round = new Round(context, "patched");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            aim(attacker, round.feet, CHEST_UP);

            ItemStack patched = new ItemStack(WatheItems.KNIFE);
            patched.set(DataComponentTypes.ATTRIBUTE_MODIFIERS, MeleeAttackDamage.attackDamage(0.3F));
            attacker.getInventory().setStack(0, patched);
            check(MeleeAttackDamage.of(attacker.getMainHandStack()) == 0.3F
                            && MeleeAttackDamage.of(new ItemStack(WatheItems.KNIFE)) == BladeRules.KNIFE_PLAIN_DAMAGE,
                    "the patched knife carries 0.3 attack damage and the knife itself still its 0.1");
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "one click of a knife patched to 0.3 attack damage", 35, 82, 70, 60, 60, 65, 65, 20, 20);

            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "one click of the knife as it is registered", 35, 81, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(victim.getUuid()), "neither click kills");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Sharpening: holding the knife in use raises the stance at Wathe's windup (11 ticks), not a tick earlier (a
     * release of the use key may come two ticks early, the client counts on its own clock), and the stance lasts 200
     * ticks whether the use key is held or not. In it the use key starts no new charge. A stance that runs out (or is
     * ended) without a stab leaves the knife cooling down for 10 s (owner, 2026-12-03), in which the use key raises
     * nothing; after that the knife can be sharpened again, but the use that raised a stance, still held, raises
     * nothing a second time. With health mode off a full charge raises nothing and leaves no cooldown.
     * 磨刀：持续使用小刀到 Wathe 的前摇（11 刻）时举起架势，早一刻都不行（松开使用键可以早两刻，因为客户端按自己的时钟计数）；
     * 无论是否按住使用键，架势都持续 200 刻。架势中使用键
     * 不会开始新的蓄力。一刺未出就耗尽（或被结束）的架势让小刀冷却 10 秒（所有者，2026-12-03），其间使用键举不起任何东西；之后
     * 可以再次磨刀，但举起过架势的那次使用若仍按着，不会第二次举起架势。血量模式关闭时，蓄满既不会举起任何架势，也不留下冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void sharpeningRaisesTheStanceAndAStanceWithoutAStabLeavesTenSeconds(TestContext context) {
        Round round = new Round(context, "sharpen");
        try {
            ServerPlayerEntity attacker = round.attacker;
            BladeStanceComponent stance = round.stance;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);

            round.use();
            check(attacker.isUsingItem(), "the knife is raised by the use key");
            setUseTicks(attacker, 100);
            stance.serverTick();
            check(!stance.isActive(), "with health mode off a full charge raises no stance");
            attacker.stopUsingItem();
            stance.serverTick();
            check(!cooling(attacker), "with health mode off a full charge leaves no cooldown");

            round.mode.setEnabled(true);
            // The client counts the charge itself and may release up to two ticks before the server's count is full.
            // 客户端自行计蓄力，可能在服务端计数满之前至多两刻松手。
            round.use();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 3);
            attacker.stopUsingItem();
            check(!stance.isActive(), "a release after eight ticks raises nothing");
            stance.serverTick();
            round.use();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 2);
            attacker.stopUsingItem();
            check(stance.isActive() && stance.ticksLeft() == 200 && !attacker.isUsingItem(),
                    "a release after nine ticks raises the stance");
            BladeStance.end(attacker);
            stance.serverTick();
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance ended without a stab leaves 10 s");

            round.use();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 1);
            stance.serverTick();
            check(!stance.isActive(), "ten ticks of charge raise nothing");
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == 200 && BladeStance.isActive(attacker),
                    "eleven ticks of charge raise the stance for 200 ticks: " + stance.ticksLeft());

            // Letting go keeps the stance; the use key then starts no new charge.
            // 松手后架势仍在；此时使用键不会开始新的蓄力。
            attacker.stopUsingItem();
            check(stance.isActive() && !attacker.isUsingItem(), "releasing the use key keeps the stance");
            check(BladeStance.blocksUse(attacker, Hand.MAIN_HAND) && !BladeStance.blocksUse(attacker, Hand.OFF_HAND),
                    "the main-hand use key is refused in the stance");
            round.use();
            check(!attacker.isUsingItem(), "the use key starts no new charge in the stance");

            for (int tick = 1; tick < 200; tick++) {
                stance.serverTick();
            }
            check(stance.isActive() && stance.ticksLeft() == 1, "199 ticks later one tick is left: " + stance.ticksLeft());
            stance.serverTick();
            check(!stance.isActive() && !BladeStance.isActive(attacker), "the stance runs out after 200 ticks");
            check(!BladeStance.blocksUse(attacker, Hand.MAIN_HAND), "the stance no longer refuses the use key");
            // Owner, 2026-12-03: a stance without a stab costs 10 s. / 所有者，2026-12-03：一刺未出的架势付 10 秒。
            check(cooldownTicks(attacker) == BladeRules.IDLE_STANCE_COOLDOWN_TICKS,
                    "a stance that ran out without a stab leaves 10 s: " + cooldownTicks(attacker));
            round.use();
            check(!attacker.isUsingItem() && !stance.isActive(), "the use key of the cooling knife raises nothing");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "the 10 s are still there");

            // Once the cooldown is over: a new use, a new charge, a new stance. / 冷却结束后：新的使用、新的蓄力、新的架势。
            round.sharpen();
            // The use that raised a stance raises none again while it is held. / 举起过架势的那次使用，只要还按着就不会再举起。
            BladeStance.end(attacker);
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance ended without a stab leaves 10 s");
            setUseTicks(attacker, 50);
            stance.serverTick();
            check(!stance.isActive(), "a charge that already raised a stance raises none again");
            attacker.stopUsingItem();
            stance.serverTick();
            round.sharpen();
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * What ends a running stance at once: a cancelled item use (the {@code clearActiveItem()} of every stun, feign,
     * session and parry), a lock that is applied while no use runs (the Taotie daze), another hotbar slot, the knife
     * leaving the main hand, the knife cooling down, leaving the round, and health mode going off. An ordinary
     * release of the use key ends nothing. Each of these stances saw no stab, so each end leaves the 10 s of such a
     * stance on the knife (owner, 2026-12-03), a shorter cooldown that ended it included (it is raised to the 10 s);
     * leaving the round and health mode going off leave none.
     * 立即结束进行中架势的情况：被取消的物品使用（所有眩晕、假死、会话与格挡所调用的 {@code clearActiveItem()}）、在没有使用物品时
     * 施加的锁（饕餮眩晕）、切换快捷栏格、小刀离开主手、小刀进入冷却、离开对局，以及血量模式被关闭。正常松开使用键不会结束它。
     * 这些架势都一刺未出，因此每种结束都在小刀上留下这种架势的 10 秒冷却（所有者，2026-12-03），结束它的较短冷却也不例外（被
     * 提高到 10 秒）；离开对局与血量模式被关闭则不留下冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void whatEndsTheStance(TestContext context) {
        Round round = new Round(context, "ends");
        try {
            ServerPlayerEntity attacker = round.attacker;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);

            round.sharpen();
            attacker.stopUsingItem();
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == 199, "an ordinary release ends nothing");

            round.resharpen();
            attacker.clearActiveItem();
            check(!stance.isActive(), "a cancelled item use ends the stance");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance a cancelled use ended leaves 10 s");

            round.resharpen();
            attacker.stopUsingItem();
            TaotieHeadDaze.apply(attacker, 40);
            check(!stance.isActive(), "a daze ends the stance although no use is running");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance a daze ended leaves 10 s");
            TaotieHeadDaze.clear(attacker);

            round.resharpen();
            attacker.getInventory().selectedSlot = 1;
            stance.serverTick();
            check(!stance.isActive(), "another hotbar slot ends the stance");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance another hotbar slot ended leaves 10 s");
            attacker.getInventory().selectedSlot = 0;

            round.resharpen();
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.BAT));
            stance.serverTick();
            check(!stance.isActive(), "the knife leaving the main hand ends the stance");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS,
                    "a stance the knife left leaves 10 s on the knife it was raised with");
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));

            round.resharpen();
            attacker.getItemCooldownManager().set(WatheItems.KNIFE, 100);
            stance.serverTick();
            check(!stance.isActive(), "the knife cooling down ends the stance");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS,
                    "a 5 s cooldown that ended a stance without a stab is raised to the stance's 10 s");

            round.resharpen();
            round.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            stance.serverTick();
            check(!stance.isActive(), "leaving the round ends the stance");
            check(!cooling(attacker), "a holder who left the round is left no cooldown");
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            round.resharpen();
            round.mode.setEnabled(false);
            stance.serverTick();
            check(!stance.isActive(), "health mode going off ends the stance");
            check(!cooling(attacker), "a stance health mode ended leaves no cooldown");
        } finally {
            TaotieHeadDaze.clear(round.attacker);
            round.restore();
        }
        context.complete();
    }

    /**
     * Where the pool applies, a stab from a knife that was not sharpened is dropped whole: no damage, no kill, no
     * cooldown. Where it does not apply (health mode off) the same packet is today's knife: one stab, one kill,
     * the cooldown paid.
     * 血量池适用时，没有磨过的刀刺出的一刺被整个丢弃：没有伤害、没有击杀、没有冷却。不适用时（血量模式关闭），同一个数据包就是
     * 现在的小刀：一刺、一杀、付出冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStabOutsideTheStanceIsRefusedOnlyWhereThePoolApplies(TestContext context) {
        Round round = new Round(context, "refused");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, HEAD_UP);

            round.stab();
            checkPool(round.body, "a stab outside the stance", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(victim.getUuid()) && !cooling(attacker),
                    "a stab outside the stance kills nobody and starts no cooldown");

            round.mode.setEnabled(false);
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "with health mode off one stab is one kill");
            round.checkKnifeBody(victim);
            check(cooling(attacker), "with health mode off the stab pays the cooldown");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * One excess player must not shorten the base, but a kill still earns the first Bloodthirsty stack before payment.
     * 多出一名玩家不缩短基础冷却；击杀仍会在写入冷却前获得第一层嗜血。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void knifeCooldownIgnoresExcessPlayersButKeepsBloodthirsty(TestContext context) {
        Round round = new Round(context, "knife_cd");
        ServerPlayerEntity extra = newPlayer(context, "extra");
        int dividend = round.game.getKillerDividend();
        try {
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            extra.setPosition(round.feet.add(2, 0, 0));
            round.game.addRole(extra, WatheRoles.CIVILIAN);
            round.game.setKillerDividend(1);
            check(round.world.spawnEntity(extra) && round.world.getPlayers().size() > 1,
                    "Wathe counts more than one player for one killer at a dividend of one");
            round.stab();
            round.takeCooldown(30 * 20, "the excess player gives no discount");

            round.revive(round.victim);
            SparkTraitsApi.restoreActiveTraitsForRuntime(round.attacker, List.of(SparkDLC.id("bloodthirsty")), List.of());
            round.stab();
            round.takeCooldown(570, "one Bloodthirsty stack discounts the 30 s by 5%");
        } finally {
            round.game.getRoles().remove(extra.getUuid());
            round.game.getGameProfiles().remove(extra.getUuid());
            extra.remove(Entity.RemovalReason.DISCARDED);
            round.game.setKillerDividend(dividend);
            round.restore();
        }
        context.complete();
    }

    /**
     * Stabs from the stance: each lands 70 body points on the part its ray strikes, whatever the victim's hurt
     * cooldown says, without touching that cooldown and without knocking the victim back; one stab per server tick;
     * the first stab ends the item use the knife was still held in and keeps the stance. A stab the victim survives
     * costs nothing. The lethal one kills with {@code wathe:knife_stab}, puts the knife on its cooldown and ends
     * the stance.
     * 架势中的刺击：每一刺对其射线击中的部位造成 70 点部位伤害，不受受害者受击冷却的影响，也不改动该冷却，并且不击退受害者；
     * 每个服务端刻一刺；第一刺会结束小刀仍处于的物品使用，而架势保留。受害者承受住的一刺不付出任何代价。致命的一刺以
     * {@code wathe:knife_stab} 击杀，让小刀进入冷却，并结束架势。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void stanceStabsIgnoreHurtFramesAndOnlyALethalBlowPaysTheCooldown(TestContext context) {
        Round round = new Round(context, "stance_stab");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();

            victim.timeUntilRegen = 20;
            Vec3d velocity = victim.getVelocity();
            round.stab();
            checkPool(round.body, "a stance stab at the chest inside the hurt cooldown", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(victim.timeUntilRegen == 20, "a stab leaves the hurt cooldown alone: " + victim.timeUntilRegen);
            check(victim.getVelocity().equals(velocity), "a stab does not knock back: " + victim.getVelocity());
            check(!round.game.isPlayerDead(victim.getUuid()) && !cooling(attacker) && round.stance.isActive(),
                    "a stab the victim survived: nobody died, no cooldown, the stance goes on");
            check(!attacker.isUsingItem(), "the stab ended the item use the knife was held in");

            round.stab();
            checkPool(round.body, "a second stab in the same server tick", 35, 15, 70, 60, 60, 65, 65, 20, 20);

            // A leg holds 65: it is emptied and the last 5 points overflow to the rest. / 一条腿只有 65 点：被打空后余下 5 点溢出到其余部位。
            round.stance.serverTick();
            aim(attacker, round.feet, 6 * PX);
            round.stab();
            check(round.body.totalHealth() == BodyHealthRules.TOTAL_MAX - 140 && round.body.health(BodyPart.CHEST) > 0
                            && round.body.health(BodyPart.LEFT_LEG) * round.body.health(BodyPart.RIGHT_LEG) == 0
                            && !round.game.isPlayerDead(victim.getUuid()) && !cooling(attacker)
                            && round.stance.isActive(),
                    "a stab at a leg takes 70 more points, empties the leg and costs nothing: "
                            + Arrays.toString(values(round.body)));

            round.stance.serverTick();
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the stab that empties the chest kills");
            round.checkKnifeBody(victim);
            check(cooling(attacker), "the lethal blow puts the knife on its cooldown");
            check(!round.stance.isActive(), "the lethal blow ends the stance");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A stab during the hold that sharpens the knife. The client stabs from the tick its own count of the charge is
     * full; the component raises the stance in its own tick, which runs before the player's and so one tick after the
     * server's count is full. A stab that arrives in between is taken as the release it stands for: with the charge
     * complete at a release (two ticks short at most) it raises the stance and lands, and it ends the item use. A
     * stab during a charge that is not complete yet is refused and raises nothing, and the hold goes on.
     * 磨刀的按住期间刺出的一刺。客户端从自己的蓄力计数计满的那一刻起就会刺出；组件在自己的刻中举起架势，而它先于玩家的刻执行，
     * 因此要在服务端计数满之后再过一刻。在这之间到达的一刺被当作它所代表的那次松手：蓄力在松手时算完成（至多差两刻）时，它举起
     * 架势并命中，同时结束物品使用。蓄力尚未完成时的一刺被拒绝，不举起任何东西，按住继续。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStabDuringACompleteChargeRaisesTheStanceAndLands(TestContext context) {
        Round round = new Round(context, "held_stab");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);

            // The client's half: it expects the stance on the tick its own count is full, once per use and under
            // the conditions of a release; and the gauge leaves a raised blade only for another weapon's charge.
            // 客户端的部分：它在自己的计数计满的那一刻预期架势，每次使用一次，条件与松手相同；仪表只在另一件武器蓄力时
            // 才离开举起的刀。
            check(BladeClientRules.expectsStanceAtCharge(false, true, false, false, true, false),
                    "a charge that completes in the hold is expected to raise the stance");
            check(!BladeClientRules.expectsStanceAtCharge(true, true, false, false, true, false)
                            && !BladeClientRules.expectsStanceAtCharge(false, false, false, false, true, false)
                            && !BladeClientRules.expectsStanceAtCharge(false, true, true, false, true, false)
                            && !BladeClientRules.expectsStanceAtCharge(false, true, false, true, true, false)
                            && !BladeClientRules.expectsStanceAtCharge(false, true, false, false, false, false)
                            && !BladeClientRules.expectsStanceAtCharge(false, true, false, false, true, true),
                    "not twice in one use, nor without the mechanic, in a stance, after one, uncharged or always ready");
            check(BladeClientRules.gaugeShowsStance(true, false, false) && BladeClientRules.gaugeShowsStance(true, true, false)
                            && BladeClientRules.gaugeShowsStance(true, false, true)
                            && !BladeClientRules.gaugeShowsStance(true, true, true)
                            && !BladeClientRules.gaugeShowsStance(false, false, false),
                    "the gauge reads the stance unless the other hand winds up a weapon it covers");

            round.use();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 3);
            round.stab();
            checkPool(round.body, "a stab three ticks before the windup", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!stance.isActive() && attacker.isUsingItem(),
                    "a stab during an incomplete charge raises nothing and the knife stays raised");

            // The server's count is full, the component has not ticked since: the stance is not raised yet.
            // 服务端的计数已满，组件此后尚未执行刻：架势还没有举起。
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
            check(!stance.isActive(), "the charge is complete and no tick has raised the stance yet");
            round.stab();
            checkPool(round.body, "a stab the moment the charge is complete", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS,
                    "that stab raised the stance for its full length: " + stance.ticksLeft());
            check(!attacker.isUsingItem() && !cooling(attacker) && !round.game.isPlayerDead(victim.getUuid()),
                    "it ended the item use, and a stab the victim survived costs nothing");

            // The stance goes on like any other. / 架势与其他架势一样继续。
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS - 1,
                    "the stance raised by a stab counts down like any other: " + stance.ticksLeft());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The off hand (owner, 2026-12-01, "刀规则接入副手"): with the knife in the off hand and no blade in the main hand
     * (a stick there), the knife is the blade the mechanic reads. A stab outside the stance is refused; the off-hand
     * charge raises the stance at the windup (and a release two ticks early does, as in the main hand); another hotbar
     * slot does not end an off-hand stance; one ended without a stab leaves the knife its 10 s (owner, 2026-12-03); a
     * stab from it lands 70 points, costs nothing and swings the off hand; the lethal stab kills as a knife, pays the
     * knife's cooldown and ends the stance.
     * 副手（所有者，2026-12-01，“刀规则接入副手”）：小刀在副手而主手没有刀（主手拿一根木棍）时，机制读取的就是这把刀。架势之外的
     * 刺击被拒绝；副手蓄力在前摇时举起架势（与主手一样，早两刻的松手同样可以）；切换快捷栏格不会结束副手的架势；一刺未出就结束的
     * 副手架势让小刀冷却 10 秒（所有者，2026-12-03）；架势中的一刺造成 70 点伤害、不付出代价并挥动副手；致命的一刺以小刀击杀、
     * 付出小刀冷却并结束架势。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOffHandKnifeSharpensStabsAndPaysTheCooldown(TestContext context) {
        Round round = new Round(context, "off_hand");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            attacker.getInventory().setStack(0, new ItemStack(Items.STICK));
            attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(WatheItems.KNIFE));
            check(BladeStance.bladeHand(attacker) == Hand.OFF_HAND && BladeStance.bladeStack(attacker).isOf(WatheItems.KNIFE),
                    "with no blade in the main hand the off-hand knife is the blade");
            aim(attacker, round.feet, CHEST_UP);

            round.stab();
            checkPool(round.body, "an off-hand stab outside the stance", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker), "a refused off-hand stab pays nothing");

            // A release two ticks early raises the stance from the off hand too. / 早两刻的松手同样能从副手举起架势。
            round.useOff();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 2);
            attacker.stopUsingItem();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS,
                    "a release after nine ticks raises the off-hand stance");
            BladeStance.end(attacker);
            stance.serverTick();
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS,
                    "an off-hand stance ended without a stab leaves 10 s on the knife");

            round.useOff();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 1);
            stance.serverTick();
            check(!stance.isActive(), "ten ticks of off-hand charge raise nothing");
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS,
                    "eleven ticks of off-hand charge raise the stance");
            attacker.stopUsingItem();
            check(stance.isActive(), "releasing the use key keeps the off-hand stance");
            check(BladeStance.blocksUse(attacker, Hand.OFF_HAND) && !BladeStance.blocksUse(attacker, Hand.MAIN_HAND),
                    "in the off-hand stance the knife's use key is refused, the stick's is not");

            attacker.getInventory().selectedSlot = 1;
            stance.serverTick();
            check(stance.isActive(), "another hotbar slot does not end an off-hand stance");
            attacker.getInventory().selectedSlot = 0;

            round.stab();
            checkPool(round.body, "an off-hand stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(stance.isActive() && !cooling(attacker) && !round.game.isPlayerDead(victim.getUuid()),
                    "an off-hand stab the victim survived costs nothing and keeps the stance");
            check(attacker.handSwinging && attacker.preferredHand == Hand.OFF_HAND,
                    "the off-hand stab swings the off hand: " + attacker.preferredHand);

            stance.serverTick();
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the second off-hand stab at the chest kills");
            round.checkKnifeBody(victim);
            check(cooling(attacker), "the lethal off-hand stab pays the knife's cooldown");
            check(!stance.isActive(), "the lethal off-hand stab ends the stance");
            stance.serverTick();
            round.useOff();
            check(!attacker.isUsingItem() && !stance.isActive(), "a cooling off-hand knife is not raised");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A blade in each hand (owner's decision, 2026-12-01): the main hand wins, as vanilla tries its use first. The
     * off-hand knife charges nothing and is not sharpened at once; the main-hand knife raises the stance, which then
     * refuses the use key of both knives and stabs with a main-hand swing. A swap of the two knives leaves a knife in
     * the raised hand and keeps the stance; a swap that moves the raised knife to the other hand ends it, and so does a
     * blade put into the main hand over an off-hand stance. Each of those ends leaves the knife the stance's cooldown
     * (owner, 2026-12-03): a third of the kill cooldown after the one stab, 10 s after none. The Scavenger sharpens an
     * off-hand knife at once only when the main hand holds no blade.
     * 两只手都持刀（所有者决定，2026-12-01）：主手优先，与原版先尝试主手使用的顺序一致。副手的刀不蓄力，也不会立刻磨好；主手的刀
     * 举起架势，此后两把刀的使用键都被拒绝，刺击挥动的是主手。两把刀互换后举起的那只手中仍有刀，架势保留；把举起的刀换到另一只手
     * 会结束架势，副手架势期间主手拿起一把刀同样会结束它。这些结束都会在小刀上留下架势的冷却（所有者，2026-12-03）：出过一刺为击杀
     * 冷却的三分之一，一刺未出为 10 秒。清道夫只有在主手没有刀时才会立刻磨好副手的刀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withABladeInEachHandTheMainHandWins(TestContext context) {
        Round round = new Round(context, "both_hands");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(WatheItems.KNIFE));
            check(BladeStance.bladeHand(attacker) == Hand.MAIN_HAND, "with a knife in each hand the main hand wins");

            round.useOff();
            check(attacker.isUsingItem() && attacker.getActiveHand() == Hand.OFF_HAND,
                    "the off-hand knife can still be raised as an item");
            setUseTicks(attacker, 50);
            stance.serverTick();
            check(!stance.isActive(), "the off-hand charge raises nothing while the main hand holds a blade");
            attacker.stopUsingItem();
            check(!stance.isActive(), "nor does its release");
            stance.serverTick();

            round.sharpen();
            check(BladeStance.blocksUse(attacker, Hand.MAIN_HAND) && BladeStance.blocksUse(attacker, Hand.OFF_HAND),
                    "in the stance neither knife's use key starts a charge");
            round.useOff();
            check(!attacker.isUsingItem() || attacker.getActiveHand() == Hand.MAIN_HAND,
                    "the off-hand knife is not raised in the stance");
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            checkPool(round.body, "a main-hand stance stab with a knife in each hand", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(attacker.preferredHand == Hand.MAIN_HAND, "the main-hand stab swings the main hand");

            // A swap of two knives leaves a knife in the raised hand. / 两把刀互换后举起的那只手中仍有刀。
            stance.serverTick();
            swapHands(attacker);
            stance.serverTick();
            check(stance.isActive(), "a swap of two knives keeps the stance of the main hand");

            // The raised knife moved to the off hand by a swap: the stance ends. / 换手把举起的刀移到副手：架势结束。
            attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.STICK));
            swapHands(attacker);
            stance.serverTick();
            check(!stance.isActive(), "a swap that moves the raised knife to the other hand ends the stance");
            check(BladeStance.bladeHand(attacker) == Hand.OFF_HAND, "the knife is now the off hand's");
            // That stance saw one stab: a third of the kill cooldown (owner, 2026-12-03). / 该架势出过一刺：击杀冷却的三分之一。
            round.takeCooldown(stabsShare(1, killCooldown(attacker)), "a stance a swap ended after one stab leaves 33 %");

            // An off-hand stance ends when a blade is put into the main hand. / 主手拿起一把刀会结束副手的架势。
            round.sharpenOff();
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            stance.serverTick();
            check(!stance.isActive(), "a blade put into the main hand ends an off-hand stance");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS,
                    "an off-hand stance a main-hand blade ended without a stab leaves 10 s");

            // Instant sharpening follows the same hand. / “立刻磨好”遵循同一只手。
            attacker.clearActiveItem();
            round.game.addRole(attacker, Noellesroles.SCAVENGER);
            check(BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND) && !BladeStance.sharpensAtOnce(attacker, Hand.OFF_HAND),
                    "with a knife in each hand only the main hand sharpens at once");
            attacker.getInventory().setStack(0, new ItemStack(Items.STICK));
            check(BladeStance.sharpensAtOnce(attacker, Hand.OFF_HAND) && !BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND),
                    "with no blade in the main hand the off-hand knife sharpens at once");
            round.useOff();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS && !attacker.isUsingItem(),
                    "the Scavenger's off-hand use key raises the stance on the spot");
            stance.serverTick();
            check(stance.isActive(), "the instant off-hand stance holds");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Where an attack press goes while the raised blade is in the off hand (owner 2026-12-01, the main hand wins;
     * {@code client.item.blade.BladeClientRules.offHandPress}, a pure client rule). Outside an item use, with an M16A4
     * (or any item that cancels {@code doAttack} at HEAD for itself) or anything else in the main hand, the stab waits
     * for {@code doAttack}'s body, which a claiming main-hand item never lets it reach, so its press is the M16A4's alone
     * and the stance is left up. During an item use there is no {@code doAttack} to ask: the press is the main hand's
     * when that hand is in use or holds anything, and the off-hand blade held up by the use key stabs at once only over
     * an empty main hand. The server side is untouched: the stance of the off hand still runs while the main hand holds
     * an M16A4.
     * 副手举起刀时一次攻击键按下的去向（所有者 2026-12-01，主手优先；{@code client.item.blade.BladeClientRules.offHandPress}，纯
     * 客户端规则）。物品使用之外，主手持 M16A4（或任何在 HEAD 处为自身取消 {@code doAttack} 的物品）或其他任何东西时，刺击都要等到
     * {@code doAttack} 的方法体，而占用按下的主手物品永远不会让它到达那里，因此这次按下只归 M16A4，架势保持举起。物品使用期间
     * 没有 {@code doAttack} 可问：主手正在使用或持有任何东西时按下归主手；被使用键举着的副手刀只有在主手为空时才立即刺出。服务端
     * 不受影响：主手持 M16A4 时副手的架势照常进行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOffHandPressGoesToAMainHandItemThatClaimsIt(TestContext context) {
        check(BladeClientRules.offHandPress(false, false, false) == BladeClientRules.OffHandPress.STAB_UNLESS_CLAIMED,
                "outside an item use, over a main-hand M16A4, the stab waits for doAttack's body (claimed by the M16A4)");
        check(BladeClientRules.offHandPress(false, false, true) == BladeClientRules.OffHandPress.STAB_UNLESS_CLAIMED,
                "outside an item use, over an empty main hand, the stab waits for doAttack's body too");
        check(BladeClientRules.offHandPress(true, true, false) == BladeClientRules.OffHandPress.MAIN_HAND,
                "with the main-hand M16A4 in use the press is the M16A4's");
        check(BladeClientRules.offHandPress(true, false, false) == BladeClientRules.OffHandPress.MAIN_HAND,
                "with the off-hand blade held up and an M16A4 in the main hand the press is the M16A4's");
        check(BladeClientRules.offHandPress(true, false, true) == BladeClientRules.OffHandPress.STAB_NOW,
                "with the off-hand blade held up over an empty main hand it stabs at once");

        Round round = new Round(context, "claimed");
        try {
            ServerPlayerEntity attacker = round.attacker;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            attacker.getInventory().setStack(0, ItemStack.EMPTY);
            attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(WatheItems.KNIFE));
            round.sharpenOff();
            attacker.stopUsingItem();
            attacker.getInventory().setStack(0, new ItemStack(SparkDlcItems.m16a4()));
            round.stance.serverTick();
            check(round.stance.isActive() && BladeStance.bladeHand(attacker) == Hand.OFF_HAND,
                    "an M16A4 taken into the main hand leaves the off-hand stance up");
            attacker.getInventory().setStack(0, ItemStack.EMPTY);
            round.stance.serverTick();
            check(round.stance.isActive(), "with a plain main hand again the off-hand stance is still up");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A stab goes through the armour over the part it strikes: behind a whole Bodyguard vest (20 armour, 9 toughness
     * on the chest slot) 7 vanilla points keep a factor of 1 − (20 − 7 / 4.25) / 25 = 0.266, so the chest takes 19
     * of the 70 points, and the vest loses 7 durability, one per vanilla point that landed on it.
     * 刺击会经过其击中部位上的护甲：隔着完好的保镖防弹衣（胸部槽 20 护甲、9 韧性），7 点原版伤害的系数为
     * 1 − (20 − 7 / 4.25) / 25 = 0.266，因此胸部承受 70 点中的 19 点，防弹衣损耗 7 点耐久——落在其上的每点原版伤害损耗一点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStanceStabGoesThroughTheArmourOverThePartItStrikes(TestContext context) {
        Round round = new Round(context, "armour");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();

            round.stab();
            checkPool(round.body, "a stance stab at the chest behind a vest", 35, 66, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 7, "the vest lost " + vest.getDamage());
            check(!cooling(attacker) && round.stance.isActive(), "a stab the vest softened costs nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A lethal blow whose kill a shield absorbs is still a lethal blow: Wathe's psycho armour takes the kill, the
     * victim lives, and the attacker pays the cooldown and loses the stance all the same. The blow itself is rolled
     * back with the kill that was taken back: the head is what it was before it.
     * 击杀被护盾吸收的致命一击仍然是致命一击：Wathe 的狂暴护甲吸收了这次击杀，受害者存活，而攻击者照样付出冷却并失去架势。
     * 这一击本身随被取消的击杀一并回滚：头部恢复为这一击之前的状态。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAbsorbedLethalBlowStillPaysTheCooldown(TestContext context) {
        Round round = new Round(context, "absorbed");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            aim(attacker, round.feet, HEAD_UP);
            round.sharpen();

            round.stab();
            check(psycho.getArmour() == 0, "the psycho armour absorbed the kill: " + psycho.getArmour());
            check(!round.game.isPlayerDead(victim.getUuid()) && round.bodiesOf(victim).isEmpty(),
                    "an absorbed lethal blow kills nobody");
            checkPool(round.body, "a blow whose kill was taken back did not happen", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(cooling(attacker), "an absorbed lethal blow pays the cooldown");
            check(!round.stance.isActive(), "an absorbed lethal blow ends the stance");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Instant sharpening (owner, 2026-11-30): the use key of a holder who sharpens the knife at once raises the stance
     * on the spot, for its full 200 ticks, without an item use. Tried with the NoellesRoles Scavenger. Outside the
     * stance that holder cannot stab a victim the pool covers, and the left-click is the plain click, one body point.
     * In the stance the use key does nothing more. No instant sharpening with the knife cooling down, in the off
     * hand, for a holder outside the round, or with health mode off, where the use key is what it was (for the
     * Scavenger on the server, Wathe's raise).
     * “立刻磨好”（所有者，2026-11-30）：能立刻磨好小刀的持有者按下使用键即当场举起架势，时长为完整的 200 刻，且不开始物品使用。
     * 以 NoellesRoles 的清道夫验证。架势之外，该持有者无法刺中血量池覆盖的受害者，左键只是普通左键，即 1 点部位伤害。架势中
     * 使用键不再有任何作用。小刀在冷却中、在副手、持有者不在对局中，或血量模式关闭时都不会立刻磨好——此时使用键与以往一致
     * （对服务端的清道夫而言即 Wathe 的举刀）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInstantHolderSharpensWithTheUseKeyAndStabsOnlyFromTheStance(TestContext context) {
        Round round = new Round(context, "instant");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(false, Noellesroles.SCAVENGER, WatheRoles.CIVILIAN);
            round.join(victim);
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            aim(attacker, round.feet, CHEST_UP);
            check(WatheKnife.sharpensInstantly(attacker) && WatheKnife.PROFILE.sharpensInstantly(attacker)
                    && !WatheKnife.PROFILE.alwaysReady(attacker), "the Scavenger sharpens the knife at once");

            // Health mode off: the use key is Wathe's raise, and no stance comes of it.
            // 血量模式关闭：使用键就是 Wathe 的举刀，不会因此举起任何架势。
            check(!BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND), "no instant sharpening with health mode off");
            round.use();
            check(attacker.isUsingItem() && !stance.isActive(), "with health mode off the use key raises the knife only");
            attacker.clearActiveItem();
            stance.serverTick();

            round.mode.setEnabled(true);
            round.stab();
            checkPool(round.body, "an instant holder's stab outside the stance", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(victim.getUuid()) && !cooling(attacker) && !stance.isActive(),
                    "outside the stance an instant holder stabs nobody the pool covers");
            stance.serverTick();

            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "an instant holder's plain click outside the stance", 35, 84, 70, 60, 60, 65, 65, 20, 20);
            check(!stance.isActive(), "a plain click raises nothing");

            check(BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND) && !BladeStance.sharpensAtOnce(attacker, Hand.OFF_HAND),
                    "the main-hand use key of an instant holder sharpens at once");
            round.use();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS && BladeStance.isActive(attacker),
                    "the use key raises the stance on the spot, for 200 ticks: " + stance.ticksLeft());
            check(!attacker.isUsingItem(), "instant sharpening starts no item use");
            check(BladeStance.blocksUse(attacker, Hand.MAIN_HAND) && !BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND),
                    "in the stance the use key is refused");
            round.use();
            check(stance.ticksLeft() == BladeRules.STANCE_TICKS && !attacker.isUsingItem(),
                    "the use key neither restarts the stance nor raises the knife in it");
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS - 1, "the stance counts down");

            round.stab();
            checkPool(round.body, "an instant holder's stance stab at the chest", 35, 14, 70, 60, 60, 65, 65, 20, 20);
            check(stance.isActive() && !cooling(attacker), "a stab the victim survived costs nothing");

            // What refuses it. / 拒绝“立刻磨好”的情况。
            BladeStance.end(attacker);
            stance.serverTick();
            attacker.getItemCooldownManager().set(WatheItems.KNIFE, 100);
            check(!BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND), "a cooling knife is not sharpened at once");
            round.use();
            check(!stance.isActive(), "the use key of a cooling knife raises nothing");
            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);

            round.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            check(!BladeStance.maySharpen(attacker) && !BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND),
                    "a holder outside the round sharpens nothing");
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(BladeStance.maySharpen(attacker), "the holder is back in the round");

            round.game.addRole(attacker, WatheRoles.KILLER);
            check(!WatheKnife.sharpensInstantly(attacker) && !BladeStance.sharpensAtOnce(attacker, Hand.MAIN_HAND),
                    "an ordinary killer does not sharpen at once");
            round.use();
            check(attacker.isUsingItem() && !stance.isActive(), "an ordinary killer's use key starts the charge");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The NoellesRoles Scavenger: its stab arrives at Wathe's receiver from the stance its use key raised, deals 70
     * and costs nothing while the victim lives; the lethal blow pays the knife cooldown and ends the stance. With
     * health mode off its stab is one kill with no stance asked, as before.
     * NoellesRoles 的清道夫：它的刺击从使用键举起的架势中到达 Wathe 的接收器，造成 70 点伤害，受害者存活时不付出任何代价；致命
     * 一击付出小刀冷却并结束架势。血量模式关闭时，它的一刺即一杀，不要求任何架势，与以往相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theScavengerStabsFromItsInstantStanceAndPaysTheCooldownOnALethalBlow(TestContext context) {
        Round round = new Round(context, "scavenger");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, Noellesroles.SCAVENGER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);

            round.use();
            check(round.stance.isActive(), "the Scavenger's use key raises the stance");
            round.stab();
            checkPool(round.body, "the Scavenger's stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(round.stance.isActive() && !cooling(attacker), "the stance goes on and no cooldown is paid");
            round.stance.serverTick();
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()) && cooling(attacker),
                    "the Scavenger's lethal blow kills and pays the cooldown");
            round.checkKnifeBody(victim);
            check(!round.stance.isActive(), "the lethal blow ends the Scavenger's stance");

            // Health mode off: one stab, one kill, no stance. / 血量模式关闭：一刺、一杀，没有架势。
            round.mode.setEnabled(false);
            round.revive(victim);
            round.stance.serverTick();
            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()) && cooling(attacker) && !round.stance.isActive(),
                    "with health mode off the Scavenger's stab kills at once and pays the cooldown");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Veteran: the use key raises the stance at once, and only from it does a stab land, for 70. Outside it the
     * stab is dropped and the left-click is the plain click. A use is spent by a lethal blow only, by a stab or by a
     * plain click alike, the knife goes with the second, and there is never a cooldown; a lethal blow ends the stance
     * and the use key raises it again at once. With health mode off every stab is a kill attempt and spends a use,
     * as before.
     * 老兵：按下使用键立刻举起架势，只有从架势中刺出的一刺才会命中，造成 70 点伤害。架势之外的刺击被丢弃，左键只是普通左键。
     * 只有致命一击才扣次数，无论来自刺击还是普通左键；第二次时刀随之消失，并且始终没有冷却；致命一击结束架势，而使用键可以
     * 立刻再次举起。血量模式关闭时，每一刺都是一次击杀尝试并扣一次次数，与以往相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVeteranSharpensAtOnceAndAUseIsSpentOnlyByALethalBlow(TestContext context) {
        Round round = new Round(context, "veteran");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.VETERAN, WatheRoles.KILLER);
            round.join(victim);
            round.world.getServer().setPvpEnabled(true);
            endJoinProtection(victim);
            VeteranKnifeService.assignForRole(attacker, WatheRoles.VETERAN);
            VeteranKnifeComponent uses = VeteranKnifeComponent.KEY.get(attacker);
            check(uses.getStabUsesLeft() == 2 && WatheKnife.sharpensInstantly(attacker), "a Veteran starts with two uses");

            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            checkPool(round.body, "the Veteran's stab outside the stance", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(uses.getStabUsesLeft() == 2 && !round.stance.isActive(), "a dropped stab spends no use");
            round.stance.serverTick();

            // Outside the stance the left-click only shoves: one body point. / 架势之外左键只是推人：1 点部位伤害。
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            checkPool(round.body, "the Veteran's plain click outside the stance", 35, 84, 70, 60, 60, 65, 65, 20, 20);
            check(uses.getStabUsesLeft() == 2 && !round.game.isPlayerDead(victim.getUuid()),
                    "a plain click the victim survived spends no use");

            round.use();
            check(round.stance.isActive() && round.stance.ticksLeft() == BladeRules.STANCE_TICKS && !attacker.isUsingItem(),
                    "the Veteran's use key raises the stance at once, with no item use");
            round.stab();
            checkPool(round.body, "the Veteran's stance stab at the chest", 35, 14, 70, 60, 60, 65, 65, 20, 20);
            check(uses.getStabUsesLeft() == 2 && !round.game.isPlayerDead(victim.getUuid()),
                    "a stab the victim survived spends no use: " + uses.getStabUsesLeft());
            check(!cooling(attacker) && round.stance.isActive(), "the Veteran has no cooldown and keeps the stance");

            round.stab();
            checkPool(round.body, "a second stab in the same server tick", 35, 14, 70, 60, 60, 65, 65, 20, 20);

            round.stance.serverTick();
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the Veteran's second stab at the chest kills");
            round.checkKnifeBody(victim);
            check(uses.getStabUsesLeft() == 1 && attacker.getMainHandStack().isOf(WatheItems.KNIFE),
                    "the lethal blow spent one use and the knife stays: " + uses.getStabUsesLeft());
            check(!cooling(attacker), "the Veteran's kill starts no cooldown");
            check(!round.stance.isActive(), "the lethal blow ends the Veteran's stance");

            // At once again: the use key raises the next stance. / 立刻再来：使用键举起下一次架势。
            round.revive(victim);
            round.stance.serverTick();
            round.use();
            check(round.stance.isActive() && round.stance.ticksLeft() == BladeRules.STANCE_TICKS,
                    "after a kill the Veteran's use key raises the stance again at once");

            // A plain click that turns out lethal is a knife kill too. / 结果致命的普通左键同样是一次刀杀。
            round.body.setHealth(BodyPart.CHEST, 1);
            aim(attacker, round.feet, CHEST_UP);
            victim.timeUntilRegen = 0;
            attacker.attack(victim);
            check(round.game.isPlayerDead(victim.getUuid()), "the Veteran's click that empties the chest kills");
            check(uses.getStabUsesLeft() == 0 && !attacker.getInventory().contains(new ItemStack(WatheItems.KNIFE)),
                    "the second kill spent the last use and the knife: " + uses.getStabUsesLeft());
            check(!cooling(attacker) && !round.game.isPlayerDead(attacker.getUuid()),
                    "killing a killer costs the Veteran nothing else");
            check(!round.stance.isActive(), "the lethal click ends the stance");

            // Health mode off: a new knife, one stab, one kill, one use. / 血量模式关闭：一把新刀，一刺、一杀、一次次数。
            round.mode.setEnabled(false);
            round.revive(victim);
            round.stance.serverTick();
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            VeteranKnifeService.addPurchasedKnife(attacker);
            aim(attacker, round.feet, CHEST_UP);
            round.use();
            check(!round.stance.isActive() && !attacker.isUsingItem(),
                    "with health mode off the Veteran's use key raises neither a stance nor the knife");
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "with health mode off the Veteran's stab kills at once");
            check(uses.getStabUsesLeft() == 1 && !cooling(attacker),
                    "with health mode off the stab spent a use and started no cooldown: " + uses.getStabUsesLeft());
        } finally {
            VeteranKnifeService.reset(round.attacker);
            round.restore();
        }
        context.complete();
    }

    /**
     * The Veteran's punishment for knifing a good player fires only when that player dies: a stab the civilian
     * survives costs the Veteran nothing, the lethal one kills the Veteran too.
     * 老兵刀到好人的惩罚只在该玩家死亡时触发：平民承受住的一刺不让老兵付出任何代价，致命的一刺则让老兵一同死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVeteranIsPunishedOnlyWhenTheGoodVictimDies(TestContext context) {
        Round round = new Round(context, "veteran_innocent");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.VETERAN, WatheRoles.CIVILIAN);
            round.join(victim);
            VeteranKnifeService.assignForRole(attacker, WatheRoles.VETERAN);
            aim(attacker, round.feet, CHEST_UP);

            round.use();
            check(round.stance.isActive(), "the Veteran's use key raises the stance");
            round.stab();
            checkPool(round.body, "the Veteran's stab at a civilian's chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!round.game.isPlayerDead(attacker.getUuid()) && !round.game.isPlayerDead(victim.getUuid()),
                    "a stab the civilian survived punishes nobody");
            round.stance.serverTick();
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the second stab kills the civilian");
            check(round.game.isPlayerDead(attacker.getUuid()), "the Veteran who killed a civilian dies too");
        } finally {
            VeteranKnifeService.reset(round.attacker);
            round.restore();
        }
        context.complete();
    }

    /**
     * The Silencer's knife is the plain knife without its sounds: refused outside the stance where the pool applies,
     * 70 per stab from it, the cooldown and the end of the stance on the lethal blow. With health mode off one stab
     * is one kill and pays the cooldown, as before.
     * 静语者的刀就是去掉音效的普通小刀：血量池适用时，架势之外的刺击被拒绝，架势中每一刺造成 70 点伤害，致命一击带来冷却并结束
     * 架势。血量模式关闭时，一刺一杀并付出冷却，与以往相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSilencerSharpensLikeAnyKnife(TestContext context) {
        Round round = new Round(context, "silencer");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, Noellesroles.SILENCER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);

            round.stab();
            checkPool(round.body, "the Silencer's stab outside the stance", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker), "a refused stab starts no cooldown");

            round.sharpen();
            round.stab();
            checkPool(round.body, "the Silencer's stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker) && round.stance.isActive() && !round.game.isPlayerDead(victim.getUuid()),
                    "a stab the victim survived costs the Silencer nothing");
            round.stance.serverTick();
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the Silencer's second stab at the chest kills");
            round.checkKnifeBody(victim);
            check(cooldownTicks(attacker) == 30 * 20 && !round.stance.isActive(),
                    "the lethal blow costs 30 s and ends the stance");

            round.mode.setEnabled(false);
            round.revive(victim);
            round.stance.serverTick();
            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()) && cooling(attacker),
                    "with health mode off the Silencer's stab kills at once and pays the cooldown");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Close Quarters keeps working. Its raised knife is sharpened after its own windup (3 ticks), a stab from the
     * stance needs no release although the trait otherwise accepts a stab only right after one, the stab ends the
     * raise as the release used to, and the holder may raise the knife again while the stance runs without the
     * stance starting over. A raised Close Quarters knife parries a stance stab once: nothing lands, the attacker's
     * knife is locked and the attacker's stance is over; a stab that was dropped for coming from outside the stance
     * does not spend that parry.
     * 狭路相逢照常生效。它的举刀在自身前摇（3 刻）之后即磨好；从架势刺出的一刺不需要松手——尽管该词条在其他情况下只接受紧跟
     * 松手的刺击；这一刺像以往的松手一样结束举刀；架势进行期间持有者可以再次举刀，而架势不会重新开始。举起的狭路相逢小刀
     * 能格挡一次架势刺击：没有任何伤害落下，攻击者的刀被锁定，攻击者的架势结束；因来自架势之外而被丢弃的刺击不会消耗这次格挡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void closeQuartersKeepsItsWindupItsRaiseAndItsParry(TestContext context) {
        Round round = new Round(context, "close_quarters");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            SparkTraitsApi.restoreActiveTraitsForRuntime(attacker, List.of(TRAIT_CLOSE_QUARTERS), List.of());
            ItemStack knife = attacker.getMainHandStack();
            check(SparkTraitsApi.raisesKnifeAsGuard(attacker, knife)
                            && SparkTraitsApi.getKnifeWindupTicks(attacker, knife, WatheKnife.WINDUP_TICKS) == 3,
                    "a killer with Close Quarters raises the knife after 3 ticks");
            aim(attacker, round.feet, CHEST_UP);

            round.use();
            setUseTicks(attacker, 2);
            round.stance.serverTick();
            check(!round.stance.isActive(), "two ticks of a Close Quarters raise sharpen nothing");
            setUseTicks(attacker, 3);
            round.stance.serverTick();
            check(round.stance.isActive(), "three ticks of a Close Quarters raise sharpen the knife");

            // No release precedes this stab. / 这一刺之前没有松手。
            round.stab();
            checkPool(round.body, "a Close Quarters stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!attacker.isUsingItem() && round.stance.isActive(), "the stab ended the raise, not the stance");

            int left = round.stance.ticksLeft();
            check(!BladeStance.blocksUse(attacker, Hand.MAIN_HAND), "a Close Quarters holder may raise in the stance");
            round.use();
            check(attacker.isUsingItem(), "the knife is raised again as a guard");
            setUseTicks(attacker, 3);
            round.stance.serverTick();
            check(round.stance.ticksLeft() == left - 1, "raising again does not start the stance over: "
                    + round.stance.ticksLeft());
        } finally {
            round.restoreCloseQuarters();
            round.restore();
        }

        Round parry = new Round(context, "parry");
        try {
            ServerPlayerEntity attacker = parry.attacker;
            ServerPlayerEntity victim = parry.victim;
            // A civilian who holds a knife stabs through Wathe's plain path; the guard is a killer with the trait.
            // 持刀的平民经由 Wathe 的普通路径刺击；格挡者是带有该词条的杀手。
            parry.begin(true, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            parry.join(victim);
            SparkTraitsApi.restoreActiveTraitsForRuntime(victim, List.of(TRAIT_CLOSE_QUARTERS), List.of());
            victim.getInventory().selectedSlot = 0;
            victim.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            victim.interactionManager.interactItem(victim, parry.world, victim.getMainHandStack(), Hand.MAIN_HAND);
            check(victim.isUsingItem(), "the guard raises the knife");
            aim(attacker, parry.feet, CHEST_UP);

            parry.stab();
            checkPool(parry.body, "a stab outside the stance at a raised guard", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(victim.isUsingItem() && SparkTraitsApi.getForcedMeleeCooldownTicks(attacker,
                            attacker.getMainHandStack()) == 0,
                    "a dropped stab spends no parry and locks nobody");

            parry.sharpen();
            parry.stab();
            checkPool(parry.body, "a parried stance stab", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!victim.isUsingItem(), "the parry spent the guard's raise");
            check(SparkTraitsApi.getForcedMeleeCooldownTicks(attacker, attacker.getMainHandStack()) > 0,
                    "the parry locks the attacker's knife");
            check(!parry.stance.isActive(), "the parry ends the attacker's stance");
        } finally {
            parry.restoreCloseQuarters();
            parry.restore();
        }
        context.complete();
    }

    /**
     * Three stabs a stance (owner, 2026-12-03, "一次举刀最多只能刺 3 次"): three stance stabs that the victim survives
     * land their 70 each and cost nothing yet; the stance is still up in the tick of the third, where a fourth stab is
     * refused as a second stab of that tick; the server tick after the third ends the stance, and the knife then cools
     * down for three stabs' worth, 99 % of its kill cooldown ({@code BladeRules.stanceCooldownTicks(3, …)}). A fourth
     * stab in a later tick is refused and changes nothing, with that cooldown running and with it taken off.
     * 每次架势三刺（所有者，2026-12-03，“一次举刀最多只能刺 3 次”）：受害者承受得住的三次架势刺击各造成 70 点伤害，此时尚不付出
     * 代价；第三刺的那一刻架势仍举着，此刻的第四刺作为同一刻的第二刺被拒绝；第三刺之后的那个服务端刻结束架势，小刀随即冷却三刺的
     * 份额，即击杀冷却的 99%（{@code BladeRules.stanceCooldownTicks(3, …)}）。之后某一刻的第四刺被拒绝且不改变任何东西，无论该冷却
     * 是否仍在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStanceAllowsThreeStabsAndItsEndCoolsTheKnife(TestContext context) {
        Round round = new Round(context, "three_stabs");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            int kill = killCooldown(attacker);
            check(kill > 0, "an ordinary killer's knife kill costs a cooldown: " + kill);
            check(BladeRules.stanceCooldownTicks(3, kill) == stabsShare(3, kill),
                    "the rule prices three stabs at 99 % of the kill cooldown, rounded up: " + stabsShare(3, kill));

            round.sharpen();
            round.threeStabs("an ordinary killer");
            check(!cooling(attacker), "the three stabs cost nothing while the stance is up");
            int[] afterThree = values(round.body);
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            check(Arrays.equals(values(round.body), afterThree) && stance.isActive(),
                    "a fourth stab in the tick of the third is refused");

            stance.serverTick();
            check(!stance.isActive() && !BladeStance.isActive(attacker),
                    "the server tick after the third stab ends the stance");
            check(cooldownTicks(attacker) == stabsShare(3, kill),
                    "three stabs leave 99 % of the kill cooldown (" + stabsShare(3, kill) + " of " + kill + "): "
                            + cooldownTicks(attacker));

            // At the chest (15 left) a stab that landed would kill. / 胸部只剩 15 点，落下的一刺即致命。
            stance.serverTick();
            round.stab();
            check(Arrays.equals(values(round.body), afterThree) && !round.game.isPlayerDead(victim.getUuid())
                            && cooldownTicks(attacker) == stabsShare(3, kill) && !stance.isActive(),
                    "a fourth stab in a later tick is refused and changes nothing");
            round.takeCooldown(stabsShare(3, kill), "the stance's cooldown is still all there");
            stance.serverTick();
            round.stab();
            check(Arrays.equals(values(round.body), afterThree) && !round.game.isPlayerDead(victim.getUuid())
                            && !cooling(attacker) && !stance.isActive(),
                    "with the cooldown taken off a fourth stab still finds no stance");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * What a stance that runs out costs (owner, 2026-12-03): 10 s when it saw no stab ("如果一次都没刺那 10s 后还能举刀"),
     * otherwise 33 % of the knife's kill cooldown per stab, rounded up ("刺一次在举刀时间结束后给正常 cd 的 33%"): one
     * stab 33 %, two 66 %. Each stance runs its full 200 ticks first, and the cooldown starts when it is down.
     * 耗尽的架势的代价（所有者，2026-12-03）：一刺未出为 10 秒（“如果一次都没刺那 10s 后还能举刀”），否则每刺小刀击杀冷却的
     * 33%，向上取整（“刺一次在举刀时间结束后给正常 cd 的 33%”）：一刺 33%，两刺 66%。每次架势都先走完 200 刻，放下时冷却才开始。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStanceThatRunsOutCostsTenSecondsOrAThirdOfTheKillCooldownPerStab(TestContext context) {
        Round round = new Round(context, "run_out");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            int kill = killCooldown(attacker);
            check(kill > 0 && stabsShare(1, kill) != BladeRules.IDLE_STANCE_COOLDOWN_TICKS,
                    "an ordinary killer's knife kill costs a cooldown whose third is not 10 s: " + kill);

            round.sharpen();
            attacker.stopUsingItem();
            check(round.runOut() == BladeRules.STANCE_TICKS, "a stance without a stab runs its 200 ticks");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance that ran out without a stab leaves 10 s");

            round.sharpen();
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            checkPool(round.body, "the one stab of the stance", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker), "a stab the victim survived costs nothing while the stance is up");
            check(round.runOut() == BladeRules.STANCE_TICKS, "a stance with one stab runs its 200 ticks");
            round.takeCooldown(stabsShare(1, kill), "a stance that ran out after one stab leaves 33 % of the kill cooldown");

            round.body.restoreAll();
            round.sharpen();
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            stance.serverTick();
            aim(attacker, round.feet, ABDOMEN_UP);
            round.stab();
            checkPool(round.body, "the two stabs of the stance", 35, 15, 0, 60, 60, 65, 65, 20, 20);
            check(round.runOut() == BladeRules.STANCE_TICKS - 1, "a stance with two stabs runs out at its 200th tick");
            round.takeCooldown(stabsShare(2, kill), "a stance that ran out after two stabs leaves 66 % of the kill cooldown");
            check(!round.game.isPlayerDead(victim.getUuid()), "nobody died");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A blow that costs a kill ends the stance and is paid as a kill (owner, 2026-12-03): the lethal third stab after
     * two wounding ones puts the knife on Wathe's whole knife cooldown, not on the 66 % share of the two stabs before
     * it (nor the 99 % of three), and the stance is over at once, with nothing more left at the next tick.
     * 付出击杀代价的一击结束架势，并按击杀付费（所有者，2026-12-03）：两次致伤之后致命的第三刺让小刀进入 Wathe 完整的小刀冷却，
     * 而不是此前两刺的 66% 份额（也不是三刺的 99%），架势立即结束，下一刻也不再留下任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLethalStabAfterTwoWoundsPaysTheWholeKillCooldown(TestContext context) {
        Round round = new Round(context, "lethal_third");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            int kill = killCooldown(attacker);
            check(kill > 0 && kill != stabsShare(2, kill) && kill != stabsShare(3, kill),
                    "the whole kill cooldown is neither share: " + kill);

            round.sharpen();
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            stance.serverTick();
            aim(attacker, round.feet, ABDOMEN_UP);
            round.stab();
            checkPool(round.body, "two wounding stabs", 35, 15, 0, 60, 60, 65, 65, 20, 20);
            check(!cooling(attacker) && stance.isActive(), "two wounding stabs cost nothing yet");
            stance.serverTick();
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the third stab, at the chest, kills");
            round.checkKnifeBody(victim);
            check(!stance.isActive(), "the lethal stab ends the stance at once");
            check(cooldownTicks(attacker) == kill,
                    "the lethal stab pays Wathe's whole knife cooldown (" + kill + "), not the stance's share: "
                            + cooldownTicks(attacker));
            stance.serverTick();
            check(cooldownTicks(attacker) == kill && !stance.isActive(), "the next tick changes nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A stance ended early pays like one that ran out (owner, 2026-12-03), on the knife it was raised with: after one
     * stab, another hotbar slot leaves 33 % of the kill cooldown. A cooldown that ended the stance stays when it is
     * longer than the stance's own and is raised to it, in place (the same cooldown entry), when it is shorter. Nothing
     * is written for a holder who no longer wields the knife in the round (dead, or out of the round) or once health
     * mode is off.
     * 提前结束的架势与耗尽的架势付同样的代价（所有者，2026-12-03），记在举起它时所用的小刀上：出过一刺后切换快捷栏格留下击杀冷却的
     * 33%。结束架势的冷却若比架势自己的长则保留，比它短则被原地（同一个冷却条目）提高到架势的冷却。持有者已不在对局中持刀（死亡或
     * 离开对局）或血量模式已关闭时，不写入任何冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aStanceEndedEarlyPaysItsShareUnlessTheHolderIsOutOrHealthModeIsOff(TestContext context) {
        Round round = new Round(context, "ended_early");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            int kill = killCooldown(attacker);
            int share = stabsShare(1, kill);
            check(share > 1, "one stab of an ordinary killer is worth a cooldown: " + share);

            round.sharpenAndStabOnce();
            attacker.getInventory().selectedSlot = 1;
            stance.serverTick();
            check(!stance.isActive(), "another hotbar slot ends the stance");
            round.takeCooldown(share, "a stance another hotbar slot ended after one stab leaves 33 %");
            attacker.getInventory().selectedSlot = 0;

            round.sharpenAndStabOnce();
            attacker.getItemCooldownManager().set(WatheItems.KNIFE, share / 2);
            Object shorter = ExactItemCooldowns.liveEntry(attacker.getItemCooldownManager(), WatheItems.KNIFE);
            stance.serverTick();
            check(!stance.isActive(), "a shorter cooldown ends the stance");
            check(shorter != null
                            && ExactItemCooldowns.liveEntry(attacker.getItemCooldownManager(), WatheItems.KNIFE) == shorter,
                    "the shorter cooldown's entry is lengthened in place, not replaced");
            round.takeCooldown(share, "a shorter cooldown that ended the stance is raised to the stance's 33 %");

            round.sharpenAndStabOnce();
            attacker.getItemCooldownManager().set(WatheItems.KNIFE, share + 600);
            stance.serverTick();
            check(!stance.isActive(), "a longer cooldown ends the stance");
            round.takeCooldown(share + 600, "a longer cooldown that ended the stance is kept, not replaced");

            round.sharpenAndStabOnce();
            round.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            stance.serverTick();
            check(!stance.isActive() && !cooling(attacker), "leaving the round ends the stance and leaves no cooldown");
            round.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            round.sharpenAndStabOnce();
            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(attacker.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(attacker), "the attacker counts as dead");
            stance.serverTick();
            check(!stance.isActive() && !cooling(attacker), "a holder who died is left no cooldown");
            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().remove(attacker.getUuid());

            round.sharpenAndStabOnce();
            round.mode.setEnabled(false);
            stance.serverTick();
            check(!stance.isActive() && !cooling(attacker),
                    "health mode going off ends the stance and leaves no cooldown");
            check(!round.game.isPlayerDead(victim.getUuid()), "nobody died");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Holders whose knife kill costs no cooldown pay no stance cooldown either (owner, 2026-12-03), and still stab three
     * times a stance at most. The Veteran, who sharpens at once: after three stabs the stance ends at the next tick
     * with no cooldown and no use spent, a fourth stab is refused, and the use key raises the stance again at once; a
     * stance that runs out without a stab leaves nothing either. A creative-mode killer: three stabs, the stance ends,
     * no cooldown, the fourth refused, and a stance without a stab that runs out costs nothing.
     * 用小刀击杀不付冷却的持有者，架势同样不付冷却（所有者，2026-12-03），但每次架势仍至多三刺。立刻磨好的老兵：三刺之后架势在
     * 下一刻结束，没有冷却也不扣次数，第四刺被拒绝，使用键可以立刻再次举起架势；一刺未出就耗尽的架势同样不留下任何东西。创造模式的
     * 杀手：三刺后架势结束、没有冷却、第四刺被拒绝，一刺未出就耗尽的架势同样不付代价。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void holdersWhoseKillsCostNoCooldownPayNoStanceCooldownButStabThreeTimesAtMost(TestContext context) {
        Round round = new Round(context, "veteran_three");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.VETERAN, WatheRoles.KILLER);
            round.join(victim);
            VeteranKnifeService.assignForRole(attacker, WatheRoles.VETERAN);
            VeteranKnifeComponent uses = VeteranKnifeComponent.KEY.get(attacker);
            check(uses.getStabUsesLeft() == 2 && killCooldown(attacker) == 0,
                    "a Veteran has two uses and a knife kill that costs no cooldown");

            round.use();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS && !attacker.isUsingItem(),
                    "the Veteran's use key raises the stance at once");
            round.threeStabs("the Veteran");
            int[] afterThree = values(round.body);
            stance.serverTick();
            check(!stance.isActive(), "the server tick after the Veteran's third stab ends the stance");
            check(!cooling(attacker) && uses.getStabUsesLeft() == 2,
                    "the Veteran's stance with three stabs leaves no cooldown and spends no use: " + uses.getStabUsesLeft());
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            check(Arrays.equals(values(round.body), afterThree) && !round.game.isPlayerDead(victim.getUuid())
                            && uses.getStabUsesLeft() == 2,
                    "the Veteran's fourth stab is refused although no cooldown runs");

            round.use();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS,
                    "the Veteran's use key raises the next stance at once");
            check(round.runOut() == BladeRules.STANCE_TICKS && !cooling(attacker),
                    "the Veteran's stance that ran out without a stab leaves no cooldown");
            round.use();
            check(stance.isActive(), "and the use key raises the stance again at once");
        } finally {
            VeteranKnifeService.reset(round.attacker);
            round.restore();
        }

        Round creative = new Round(context, "creative_three");
        try {
            ServerPlayerEntity attacker = creative.attacker;
            ServerPlayerEntity victim = creative.victim;
            BladeStanceComponent stance = creative.stance;
            creative.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            creative.join(victim);
            attacker.changeGameMode(GameMode.CREATIVE);
            check(attacker.isCreative() && killCooldown(attacker) == 0,
                    "a creative-mode killer's knife kill costs no cooldown");

            creative.sharpen();
            creative.threeStabs("a creative-mode killer");
            int[] afterThree = values(creative.body);
            stance.serverTick();
            check(!stance.isActive() && !cooling(attacker),
                    "the creative stance ends at the tick after its third stab and leaves no cooldown");
            aim(attacker, creative.feet, CHEST_UP);
            creative.stab();
            check(Arrays.equals(values(creative.body), afterThree) && !creative.game.isPlayerDead(victim.getUuid()),
                    "the creative killer's fourth stab is refused although no cooldown runs");

            creative.sharpen();
            attacker.stopUsingItem();
            check(creative.runOut() == BladeRules.STANCE_TICKS && !cooling(attacker),
                    "a creative stance that ran out without a stab leaves no cooldown");
        } finally {
            creative.attacker.changeGameMode(GameMode.SURVIVAL);
            creative.restore();
        }
        context.complete();
    }

    /**
     * With health mode off none of this exists (owner, 2026-12-03, the rule is the body-health stance's): a full
     * charge and its release raise no stance and leave no cooldown, ending a stance that is not there writes nothing,
     * and one stab is one kill that pays Wathe's whole knife cooldown, as before.
     * 血量模式关闭时这一切都不存在（所有者，2026-12-03，该规则属于部位血量模式的架势）：蓄满与松手既不举起架势也不留下冷却，结束
     * 一个并不存在的架势不写入任何东西，一刺即一杀并付出 Wathe 完整的小刀冷却，与以往相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffTheKnifeHasNoStanceCooldown(TestContext context) {
        Round round = new Round(context, "classic");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);

            round.use();
            setUseTicks(attacker, 100);
            stance.serverTick();
            attacker.stopUsingItem();
            stance.serverTick();
            check(!stance.isActive() && !cooling(attacker),
                    "with health mode off a full charge and its release raise no stance and leave no cooldown");
            BladeStance.end(attacker);
            check(!cooling(attacker), "ending a stance that is not there writes nothing");

            int kill = killCooldown(attacker);
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "with health mode off one stab is one kill");
            round.checkKnifeBody(victim);
            check(cooldownTicks(attacker) == kill && !stance.isActive(),
                    "with health mode off the stab pays Wathe's whole knife cooldown (" + kill + "): "
                            + cooldownTicks(attacker));
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The hotbar packet, through vanilla's own handler ({@code ServerPlayNetworkHandler.onUpdateSelectedSlot}), which
     * clears the active item on every slot change of a player whose active hand is the main hand and who uses nothing.
     * That clear cancels nothing and ends no stance ({@code BladeStance.clearCancellingNothing}): an off-hand stance
     * raised with no item use (the Scavenger's, at once) goes on through a slot change with no cooldown (owner,
     * 2026-12-01, another hotbar slot does not end an off-hand stance), as does one raised by an off-hand charge (whose
     * released use leaves the off hand active, so vanilla clears nothing), and a main-hand stance is
     * still up right after the packet and ends at the next server tick, its slot left behind, at the stance's price
     * (owner, 2026-12-03: 33 % after one stab). A slot change during a main-hand use does cancel it: a charge in
     * progress is dropped and raises nothing, and a stance whose raising use is still held ends at once, at its
     * price (10 s without a stab).
     * 快捷栏数据包，经由原版自身的处理器（{@code ServerPlayNetworkHandler.onUpdateSelectedSlot}）：玩家活动手为主手且未在使用物品时，
     * 每次切换格子它都会清除活动物品。这样的清除没有取消任何东西，也不结束架势（{@code BladeStance.clearCancellingNothing}）：不经物品
     * 使用举起的副手架势（清道夫立刻举起的）在切换格子后继续且没有冷却（所有者，2026-12-01，切换快捷栏格不结束副手架势），经副手蓄力
     * 举起的同样如此（松开的使用让副手保持为活动手，原版根本不清除）；主手架势在数据包之后仍举着，在下一个服务端刻因离开原格子而
     * 结束，并付出架势的价格（所有者，2026-12-03：一刺之后为 33%）。主手正在使用时切换格子则会取消这次使用：进行中的蓄力被放弃且
     * 不举起任何东西；举起架势的那次使用仍按着时，架势立即结束并付出其价格（一刺未出为 10 秒）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theHotbarPacketEndsOnlyAMainHandStanceOrUse(TestContext context) {
        Round round = new Round(context, "hotbar_packet");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(victim);
            check(attacker.networkHandler != null, "the test attacker has a server network handler");
            int share = stabsShare(1, killCooldown(attacker));

            // The off hand, raised with no item use at all (the Scavenger sharpens at once): the player's active hand
            // is the main hand, so the packet does clear, and that clear cancels nothing.
            // 副手，完全不经物品使用而举起（清道夫立刻磨好）：玩家的活动手是主手，因此数据包确实会清除，而这次清除没有取消任何东西。
            attacker.getInventory().setStack(0, new ItemStack(Items.STICK));
            attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(WatheItems.KNIFE));
            round.game.addRole(attacker, Noellesroles.SCAVENGER);
            round.useOff();
            check(stance.isActive() && !attacker.isUsingItem() && attacker.getActiveHand() == Hand.MAIN_HAND,
                    "the Scavenger's off-hand stance is up, nothing is in use and the active hand is the main hand");
            round.selectSlot(1);
            check(stance.isActive() && !cooling(attacker), "a hotbar packet keeps the off-hand stance and costs nothing");
            stance.serverTick();
            check(stance.isActive() && !cooling(attacker), "the off-hand stance goes on after the next tick");
            round.selectSlot(0);
            check(stance.isActive(), "and through a packet back to the first slot");
            BladeStance.end(attacker);
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "the test lowers the off-hand stance (10 s)");
            stance.serverTick();

            // The off hand, raised by a charge: a released off-hand use leaves the off hand active, and vanilla clears
            // nothing at all. / 副手，经蓄力举起：松开的副手使用让副手保持为活动手，原版根本不清除。
            round.game.addRole(attacker, WatheRoles.KILLER);
            round.sharpenOff();
            attacker.stopUsingItem();
            check(!attacker.isUsingItem() && stance.isActive(), "the charged off-hand stance is up with nothing in use");
            round.selectSlot(1);
            stance.serverTick();
            check(stance.isActive() && !cooling(attacker), "a charged off-hand stance goes on through a hotbar packet");
            round.selectSlot(0);
            BladeStance.end(attacker);
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "the test lowers the off-hand stance (10 s)");
            attacker.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            stance.serverTick();

            // The main hand, nothing in use: the stance ends by its own tick. / 主手、未在使用：架势由自身的刻结束。
            round.sharpenAndStabOnce();
            check(!attacker.isUsingItem(), "the stab ended the use the knife was raised in");
            round.selectSlot(1);
            check(stance.isActive(), "right after the packet the main-hand stance is still up");
            stance.serverTick();
            check(!stance.isActive(), "the next server tick ends the main-hand stance, its slot left behind");
            round.takeCooldown(share, "a main-hand stance a hotbar packet ended after one stab leaves 33 %");
            round.selectSlot(0);

            // A charge in progress: the packet cancels the use. / 进行中的蓄力：数据包取消这次使用。
            round.body.restoreAll();
            round.use();
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS - 5);
            round.selectSlot(1);
            check(!attacker.isUsingItem() && !stance.isActive(), "a hotbar packet cancels a charge in progress");
            stance.serverTick();
            check(!stance.isActive() && !cooling(attacker), "the cancelled charge raises nothing and costs nothing");
            round.selectSlot(0);

            // A stance whose raising use is still held: cancelled, the stance ends at once. / 举起架势的使用仍按着：被取消，架势立即结束。
            round.sharpen();
            check(attacker.isUsingItem(), "the use that raised the stance is still held");
            round.selectSlot(1);
            check(!attacker.isUsingItem() && !stance.isActive(),
                    "a hotbar packet during the raising use cancels it and ends the stance at once");
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "that stance saw no stab: 10 s");
            check(!round.game.isPlayerDead(victim.getUuid()), "nobody died");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Only the stance's own kill spares the stance's price (owner, 2026-12-03): a kill with another weapon, or one the
     * holder did not aim, lowers the stance at its price. A main-hand knife stance with two wounding stabs, then a
     * lethal Kunai stab from the off hand: the knife stance is over, the knife pays the 66 % of its two stabs, and the
     * Kunai its own 30 s kill cooldown. And a lethal replayed knife stab ({@code WatheKnife.strikeFrom}, the Magician's
     * path, aimed by nobody) while the owner is in a knife stance with one stab: the stance ends at its 33 %, not for
     * free.
     * 只有架势自己的击杀才免去架势的价格（所有者，2026-12-03）：用其他武器完成的击杀，或并非持有者亲手瞄准的击杀，按架势的价格
     * 放下它。主手小刀架势出过两次致伤的刺击后，副手苦无的一刺致命：小刀架势结束，小刀付出其两刺的 66%，苦无付出自己 30 秒的击杀
     * 冷却。以及：拥有者处于出过一刺的小刀架势中时，一次回放的致命小刀刺击（{@code WatheKnife.strikeFrom}，魔术师的路径，无人瞄准）：
     * 架势以其 33% 的价格结束，而不是免费。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillByAnotherWeaponOrAReplayLowersTheStanceAtItsPrice(TestContext context) {
        Round kunai = new Round(context, "kunai_kill");
        try {
            ServerPlayerEntity attacker = kunai.attacker;
            ServerPlayerEntity victim = kunai.victim;
            BladeStanceComponent stance = kunai.stance;
            kunai.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            kunai.join(victim);
            attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(SparkDlcItems.ninjaKnife()));
            check(BladeStance.bladeHand(attacker) == Hand.MAIN_HAND, "with the knife in the main hand it is the blade");
            int kill = killCooldown(attacker);

            kunai.sharpen();
            aim(attacker, kunai.feet, CHEST_UP);
            kunai.stab();
            stance.serverTick();
            aim(attacker, kunai.feet, ABDOMEN_UP);
            kunai.stab();
            checkPool(kunai.body, "two wounding knife stabs", 35, 15, 0, 60, 60, 65, 65, 20, 20);
            stance.serverTick();
            check(stance.isActive() && !cooling(attacker), "the knife stance is up and has cost nothing yet");

            aim(attacker, kunai.feet, CHEST_UP);
            kunai.useOff();
            check(kunai.game.isPlayerDead(victim.getUuid()), "the off-hand Kunai's stab at the chest kills");
            List<PlayerBodyEntity> bodies = kunai.bodiesOf(victim);
            check(bodies.size() == 1 && SparkDlcDeathReasons.NINJA_KNIFE_KILL.equals(bodies.get(0).getDeathReason()),
                    "the victim died of the Kunai");
            check(!stance.isActive(), "a kill by the Kunai ends the knife stance");
            check(cooldownTicks(attacker) == stabsShare(2, kill),
                    "the knife pays its stance's 66 % (" + stabsShare(2, kill) + "): " + cooldownTicks(attacker));
            int kunaiLeft = ExactItemCooldowns.remainingTicks(attacker, SparkDlcItems.ninjaKnife());
            check(kunaiLeft == NinjaKnifeItem.KNIFE_COOLDOWN_TICKS, "the Kunai pays its own 30 s: " + kunaiLeft);
        } finally {
            kunai.restore();
        }

        Round replay = new Round(context, "replay_kill");
        try {
            ServerPlayerEntity owner = replay.attacker;
            ServerPlayerEntity victim = replay.victim;
            replay.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            replay.join(victim);
            int kill = killCooldown(owner);

            replay.sharpenAndStabOnce();
            replay.stance.serverTick();
            // The Magician's replay strikes a stab nobody aims now (WatheKnife.stabFrom has no shooter).
            // 魔术师的回放打出一次此刻无人瞄准的刺击（WatheKnife.stabFrom 没有射手）。
            AttackOutcome blow = WatheKnife.stabFrom(owner, victim, owner.getEyePos(), owner.getRotationVec(1.0F))
                    .strike(() -> GameFunctions.killPlayer(victim, true, owner, GameConstants.DeathReasons.KNIFE));
            check(blow.costsAKill() && replay.game.isPlayerDead(victim.getUuid()), "the replayed stab kills: " + blow);
            replay.checkKnifeBody(victim);
            check(!replay.stance.isActive(), "a replayed kill ends the owner's stance");
            check(cooldownTicks(owner) == stabsShare(1, kill),
                    "a stance a replayed kill ended after one stab leaves 33 % (" + stabsShare(1, kill) + "): "
                            + cooldownTicks(owner));
        } finally {
            replay.restore();
        }
        context.complete();
    }

    /**
     * A Dual-Faced blade (a knife marked {@code sparkdlc:dual_faced_weapon}, here the Lone Dancer's) kills without the
     * native knife cooldown, so its stance costs none either (owner, 2026-12-03); what decides is the stack, not the
     * holder. A stance with no stab runs out with no cooldown and the blade is sharpened again at once; a stance with
     * a stab (the Dancer's, through Wathe's receiver and the Dual-Faced scope) runs out with no cooldown too. The same
     * holder's plain knife pays the 10 s of an idle stance.
     * 双面人的刀刃（带 {@code sparkdlc:dual_faced_weapon} 标记的小刀，此处为孤舞者的）击杀不付原生小刀冷却，因此其架势同样不付
     * （所有者，2026-12-03）；决定这一点的是物品堆，而不是持有者。一刺未出的架势耗尽后没有冷却，刀可以立刻再次磨好；出过一刺的
     * 架势（孤舞者的一刺，经由 Wathe 的接收器与双面人的作用域）耗尽后同样没有冷却。同一持有者手中的普通小刀则付一刺未出架势的 10 秒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDualFacedBladesStanceCostsNoCooldown(TestContext context) {
        Round round = new Round(context, "dual_faced");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            BladeStanceComponent stance = round.stance;
            round.begin(true, DualFacedRoles.resolve(DualFacedRoles.DANCER), WatheRoles.CIVILIAN);
            round.join(victim);
            ItemStack blade = DualFacedWeapons.dancerBlade();
            attacker.getInventory().setStack(0, blade);
            check(DualFacedWeapons.isMarked(blade) && WatheKnife.PROFILE.matches(blade)
                            && WatheKnife.PROFILE.killCooldownTicks(attacker, blade) == 0
                            && WatheKnife.PROFILE.killCooldownTicks(attacker, new ItemStack(WatheItems.KNIFE)) > 0,
                    "a marked knife's kill costs no knife cooldown, a plain knife's does");
            // Only the Dancer and Oath blades skip the native knife cooldown on a kill; the Undecided and Revenge
            // knives pay Wathe's, so their stance is priced like any knife. / 只有舞者之刃与影誓刀的击杀跳过原生小刀冷却；
            // 未定之刃与复仇之刃支付 Wathe 的冷却，因此其架势与普通小刀一样计价。
            int plainKill = WatheKnife.PROFILE.killCooldownTicks(attacker, new ItemStack(WatheItems.KNIFE));
            for (String id : new String[]{"undecided", "revenge", "oath_blade"}) {
                ItemStack marked = new ItemStack(WatheItems.KNIFE);
                marked.set(SparkDlcDataComponents.DUAL_FACED_WEAPON, id);
                int expected = id.equals("oath_blade") ? 0 : plainKill;
                check(DualFacedWeapons.isMarked(marked) && WatheKnife.PROFILE.killCooldownTicks(attacker, marked) == expected,
                        "the " + id + " knife's stance is priced from " + expected + " ticks");
            }
            // Owner 2026-12-16: the Oath and Dancer blades charge in a quarter of the knife's time (11 ticks -> 3). The
            // stack decides, so a civilian holding one charges as fast; the Undecided knife keeps the knife's time.
            // 所有者 2026-12-16：影誓之刃与独舞之刃的蓄力时间为小刀的四分之一（11 刻 → 3 刻）。由物品堆决定，因此平民拿着也一样快；
            // 未决之刃保持小刀的时间。
            check(WatheKnife.PROFILE.windupTicks(victim, blade) == 3
                            && WatheKnife.PROFILE.windupTicks(victim, DualFacedWeapons.oathBlade()) == 3
                            && WatheKnife.PROFILE.windupTicks(victim, DualFacedWeapons.undecidedKnife())
                            == WatheKnife.WINDUP_TICKS,
                    "the Oath and Dancer blades are sharpened after 3 ticks, an Undecided knife after 11");

            round.sharpen();
            attacker.stopUsingItem();
            check(round.runOut() == BladeRules.STANCE_TICKS && !cooling(attacker),
                    "a Dual-Faced blade's stance without a stab runs out with no cooldown");

            round.sharpen();
            aim(attacker, round.feet, CHEST_UP);
            round.stab();
            checkPool(round.body, "the Dancer's stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(stance.isActive() && !cooling(attacker), "a stab the victim survived keeps the stance");
            round.runOut();
            check(!cooling(attacker), "a Dual-Faced blade's stance with a stab runs out with no cooldown");
            round.sharpen();
            check(stance.isActive(), "and the blade is sharpened again at once");
            BladeStance.end(attacker);
            check(!cooling(attacker), "a Dual-Faced blade's stance ended early costs nothing either");

            // The same holder's plain knife pays. / 同一持有者手中的普通小刀要付。
            attacker.clearActiveItem();
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            stance.serverTick();
            round.sharpen();
            attacker.stopUsingItem();
            round.runOut();
            round.takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "the same holder's plain knife pays the idle 10 s");
            check(!round.game.isPlayerDead(victim.getUuid()), "nobody died");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A full charge also raises the stance in health mode. / 血量模式下，长按冲刺也会举起架势。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outlawKnifeCanDashAgainAfterMissing(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            Round round = new Round(context, "outlaw_retry_" + health);
            try {
                ServerPlayerEntity holder = round.attacker;
                ItemStack knife = new ItemStack(SparkDlcItems.outlawKnife());
                holder.setStackInHand(Hand.MAIN_HAND, knife);
                round.begin(health, SparkDlcRoles.loneWalker(), WatheRoles.CIVILIAN);
                round.use();
                setUseTicks(holder, WatheKnife.WINDUP_TICKS);
                round.stance.serverTick();
                holder.stopUsingItem();
                holder.networkHandler.onHandSwing(new HandSwingC2SPacket(Hand.MAIN_HAND));
                round.stance.serverTick();
                check(holder.getVelocity().x > 0 && !holder.getItemCooldownManager().isCoolingDown(knife.getItem()),
                        "a full dash and swing into empty space leave the knife ready");

                round.join(round.victim);
                if (health) round.body.scaleMaxAndFill(3.0);
                int before = round.body.totalHealth();
                round.use();
                check(holder.isUsingItem(), "a missed dash must allow an immediate second charge");
                setUseTicks(holder, LoneWalkerRules.KNIFE_CHARGE_TICKS);
                holder.stopUsingItem();
                round.stance.serverTick();
                if (health) {
                    check(before - round.body.totalHealth() == BodyDamageRules.fromVanilla(BladeRules.KNIFE_STAB_DAMAGE),
                            "the next dash lands one stab");
                } else {
                    check(round.game.isPlayerDead(round.victim.getUuid()), "the next dash kills");
                    round.checkKnifeBody(round.victim);
                }
                check(ExactItemCooldowns.remainingTicks(holder, knife.getItem()) == (health ? 30 : 10),
                        "only the dash hit or kill cooldown remains after the stance tick");
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    /** Stabs and plain clicks pay the same kill cooldown. / 刺击和普通左键的击杀冷却相同。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outlawKnifeKillsCostHalfASecond(TestContext context) {
        for (boolean click : new boolean[]{false, true}) {
            Round round = new Round(context, click ? "outlaw_click" : "outlaw_stab");
            try {
                ServerPlayerEntity holder = round.attacker;
                holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.outlawKnife()));
                round.begin(click, SparkDlcRoles.loneWalker(), WatheRoles.KILLER);
                round.join(round.victim);
                if (click) {
                    round.world.getServer().setPvpEnabled(true);
                    endJoinProtection(round.victim);
                    round.body.setHealth(BodyPart.CHEST, 1);
                    holder.attack(round.victim);
                } else {
                    round.stab();
                }
                check(round.game.isPlayerDead(round.victim.getUuid()), "the Outlaw Knife killed, click=" + click);
                int ticks = ExactItemCooldowns.remainingTicks(holder, SparkDlcItems.outlawKnife());
                check(ticks == 10, "expected 10 ticks on the Outlaw Knife, got " + ticks + ", click=" + click);
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    /** An empty dash must not charge for an unused stance later. / 空冲后架势自然结束也不补收冷却。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outlawKnifeMissDoesNotLeaveIdleCooldown(TestContext context) {
        Round round = new Round(context, "outlaw_idle");
        try {
            ServerPlayerEntity holder = round.attacker;
            ItemStack knife = new ItemStack(SparkDlcItems.outlawKnife());
            holder.setStackInHand(Hand.MAIN_HAND, knife);
            round.begin(true, SparkDlcRoles.loneWalker(), WatheRoles.CIVILIAN);
            round.sharpen();
            holder.stopUsingItem();
            round.runOut();
            check(!holder.getItemCooldownManager().isCoolingDown(knife.getItem()), "no delayed cooldown after a miss");

            holder.setVelocity(Vec3d.ZERO);
            round.sharpen();
            round.join(round.victim);
            int before = round.body.totalHealth();
            round.stab();
            check(round.body.health(BodyPart.CHEST) == 15
                            && before - round.body.totalHealth() == BodyDamageRules.fromVanilla(BladeRules.KNIFE_STAB_DAMAGE),
                    "a stab while holding the charge lands exactly once after a miss");
            check(!holder.isUsingItem() && holder.getVelocity().lengthSquared() == 0
                            && !holder.getItemCooldownManager().isCoolingDown(knife.getItem()),
                    "ending the charge for a stance stab must not trigger a dash");
            round.runOut();
            check(ExactItemCooldowns.remainingTicks(holder, knife.getItem()) == 4,
                    "one stab costs 33% of 10 ticks, rounded up");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Once the stance expires, its cooldown blocks the dash. / 架势到期后，其冷却会阻止冲刺。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outlawKnifeRespectsAUsedStance(TestContext context) {
        for (boolean expire : new boolean[]{false, true}) {
            Round round = new Round(context, "outlaw_used_" + expire);
            try {
                ServerPlayerEntity holder = round.attacker;
                ItemStack knife = new ItemStack(SparkDlcItems.outlawKnife());
                holder.setStackInHand(Hand.MAIN_HAND, knife);
                round.begin(true, SparkDlcRoles.loneWalker(), WatheRoles.CIVILIAN);
                round.sharpen();
                holder.stopUsingItem();
                round.join(round.victim);
                round.stab();
                check(round.body.health(BodyPart.CHEST) == 15, "a stance stab landed");
                int expected = expire ? 4 : 10;
                // At close range the dash ray enters the chest above the waist. / 贴近后冲刺射线从腰部以上进入胸部。
                holder.setPosition(round.feet.add(-0.5, 0, 0));
                round.stance.serverTick();
                round.use();
                check(holder.isUsingItem(), "a dash can charge while the stance is active");
                setUseTicks(holder, WatheKnife.WINDUP_TICKS);
                if (expire) round.runOut();
                holder.stopUsingItem();
                round.stance.serverTick();
                check(round.game.isPlayerDead(round.victim.getUuid()) == !expire,
                        "only a release before the cooldown can hit, expired=" + expire
                                + ", chest=" + round.body.health(BodyPart.CHEST)
                                + ", abdomen=" + round.body.health(BodyPart.ABDOMEN));
                check(ExactItemCooldowns.remainingTicks(holder, knife.getItem()) == expected,
                        "an expired stance costs one stab, a dash kill costs the full 10 ticks");
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    /**
     * The Throwing Knife's use key is the Wathe knife's (owner 2026-12-11, "右键蓄力当正常刀使用", its throw is the drop
     * key's, {@code ThrowingKnifeGameTest}): the blade profile takes it and its plain click is the knife's. In health
     * mode its charge raises the stance, a stance stab at the chest lands the knife's 70 points and costs nothing, and
     * the lethal stab kills as a knife, ends the stance and puts the knife cooldown on the Throwing Knife. The knife
     * stays in the hand throughout.
     * 飞刀的使用键是 Wathe 小刀的（所有者 2026-12-11，“右键蓄力当正常刀使用”；投掷归丢弃键，见 {@code ThrowingKnifeGameTest}）：
     * 刀刃配置接纳它，其普通左键即小刀的普通左键。血量模式下，其蓄力举起架势，架势中刺向胸部的一刺造成小刀的 70 点伤害且不付代价，
     * 致命的一刺以小刀击杀、结束架势并让飞刀进入小刀冷却。飞刀始终留在手中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theThrowingKnifeStabsAsAWatheKnife(TestContext context) {
        Round round = new Round(context, "throwing_knife_stab");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            ItemStack knife = new ItemStack(SparkDlcItems.throwingKnife());
            attacker.getInventory().setStack(0, knife);
            check(WatheKnife.PROFILE.matches(knife) && WatheKnife.knifeOf(attacker, WatheItems.KNIFE) == knife.getItem(),
                    "the blade mechanic takes the Throwing Knife as a Wathe knife");
            check(MeleeAttackDamage.of(knife) == MeleeAttackDamage.of(new ItemStack(WatheItems.KNIFE)),
                    "its plain click is the knife's: " + MeleeAttackDamage.of(knife));

            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.join(victim);
            aim(attacker, round.feet, CHEST_UP);
            round.sharpen();
            round.stab();
            checkPool(round.body, "a Throwing Knife stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(round.stance.isActive() && !attacker.getItemCooldownManager().isCoolingDown(knife.getItem()),
                    "a stab the victim survived keeps the stance and costs nothing");

            round.stance.serverTick();
            round.stab();
            check(round.game.isPlayerDead(victim.getUuid()), "the stab that empties the chest kills");
            round.checkKnifeBody(victim);
            check(attacker.getItemCooldownManager().isCoolingDown(knife.getItem()) && !cooling(attacker),
                    "the lethal stab cools the Throwing Knife, not Wathe's knife");
            check(!round.stance.isActive(), "the lethal stab ends the stance");
            check(attacker.getMainHandStack() == knife && knife.getCount() == 1, "the knife was never thrown");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A faked running round around a fresh attacker, who holds a Wathe knife in the selected hotbar slot, and a
     * fresh victim. Nothing global is touched before {@link #begin}; {@link #restore} puts back the round status, the
     * roles, profiles and deaths of both players, the psycho counter, the health-mode switch, the round clock, the
     * PvP switch and the bodies, and takes the victim out of the world again.
     * 围绕一名新建攻击者（其选中的快捷栏格中持有 Wathe 小刀）与一名新建受害者伪造的进行中对局。在 {@link #begin} 之前不触碰任何
     * 全局状态；{@link #restore} 会恢复对局状态、两名玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟、PvP 开关与
     * 尸体，并把受害者重新移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final BladeStanceComponent stance;
        final Vec3d feet;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private boolean joined;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            stance = BladeStanceComponent.KEY.get(attacker);
            attacker.getInventory().selectedSlot = 0;
            attacker.getInventory().setStack(0, new ItemStack(WatheItems.KNIFE));
            aim(attacker, feet, CHEST_UP);
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode, Role attackerRole, Role victimRole) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(attacker)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
        }

        /**
         * Puts the victim into the world, where Wathe's receiver finds it by its entity id.
         * 把受害者放入世界，使 Wathe 的接收器能按实体 id 找到它。
         */
        void join(ServerPlayerEntity player) {
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player,
                    "the victim is in the world");
            joined = true;
            check(attacker.canSee(player), "nothing stands between the attacker and the victim");
        }

        /** One press of the use key with the main-hand knife, as the server handles it. / 服务端处理的一次主手小刀使用键。 */
        void use() {
            attacker.interactionManager.interactItem(attacker, world, attacker.getMainHandStack(), Hand.MAIN_HAND);
        }

        /** One press of the use key with the off-hand item, as the server handles it. / 服务端处理的一次副手使用键。 */
        void useOff() {
            attacker.interactionManager.interactItem(attacker, world, attacker.getOffHandStack(), Hand.OFF_HAND);
        }

        /**
         * Raises the off-hand knife and holds it for its windup: the stance starts in the off hand.
         * 举起副手的小刀并按住到前摇：架势在副手开始。
         */
        void sharpenOff() {
            useOff();
            check(attacker.isUsingItem() && attacker.getActiveHand() == Hand.OFF_HAND, "the use key raises the off-hand knife");
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS, "sharpening raised the off-hand stance");
        }

        /** Raises the knife and holds it for its windup: the stance starts. / 举起小刀并按住到前摇：架势开始。 */
        void sharpen() {
            use();
            check(attacker.isUsingItem(), "the use key raises the knife");
            setUseTicks(attacker, WatheKnife.WINDUP_TICKS);
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS, "sharpening raised the stance");
        }

        /**
         * Lowers whatever is raised, then sharpens afresh. A stance still up is lowered by the cancelled use, with no
         * stab taken from it, so it leaves the 10 s of such a stance (owner, 2026-12-03): that is checked and taken
         * off, and the knife must not be cooling down before it is raised again.
         * 放下已举起的一切，然后重新磨刀。仍举着的架势由被取消的使用放下，且其中一刺未出，因此留下这种架势的 10 秒冷却（所有者，
         * 2026-12-03）：检查后将其移除；再次举刀之前小刀不得处于冷却。
         */
        void resharpen() {
            boolean raised = stance.isActive();
            attacker.clearActiveItem();
            stance.serverTick();
            check(!stance.isActive(), "nothing is raised before the knife is sharpened afresh");
            if (raised) {
                takeCooldown(BladeRules.IDLE_STANCE_COOLDOWN_TICKS, "a stance lowered without a stab leaves 10 s");
            }
            check(!cooling(attacker), "the knife is not cooling down when it is sharpened afresh");
            sharpen();
        }

        /**
         * Checks that the knife cools down for exactly {@code ticks} (the players are never ticked, so a cooldown
         * stands still), then takes it off, so that the next raise of the knife is not refused for it.
         * 检查小刀的冷却恰为 {@code ticks} 刻（玩家从不被 tick，冷却因此停在原处），然后将其移除，使下一次举刀不会因它被拒绝。
         */
        void takeCooldown(int ticks, String what) {
            int left = cooldownTicks(attacker);
            check(left == ticks, what + ": expected " + ticks + " ticks of cooldown but was " + left);
            attacker.getItemCooldownManager().remove(WatheItems.KNIFE);
            check(!cooling(attacker), "the test took the cooldown off again");
        }

        /**
         * Runs the stance's server ticks until it is down and returns how many it took (at most a little more than a
         * stance lasts). / 执行架势的服务端刻直到它放下，并返回所用的刻数（至多比一次架势的时长略多）。
         */
        int runOut() {
            int ticks = 0;
            while (stance.isActive() && ticks <= BladeRules.STANCE_TICKS) {
                stance.serverTick();
                ticks++;
            }
            check(!stance.isActive(), "the stance ran out");
            return ticks;
        }

        /**
         * The attacker's hotbar packet for {@code slot}, through vanilla's own handler
         * ({@code ServerPlayNetworkHandler.onUpdateSelectedSlot}) and every hook on it.
         * 攻击者选择 {@code slot} 的快捷栏数据包，经由原版自身的处理器（{@code ServerPlayNetworkHandler.onUpdateSelectedSlot}）及其上的
         * 全部钩子。
         */
        void selectSlot(int slot) {
            attacker.networkHandler.onUpdateSelectedSlot(new UpdateSelectedSlotC2SPacket(slot));
            check(attacker.getInventory().selectedSlot == slot, "the hotbar packet selected slot " + slot);
        }

        /** The attacker's stab packet at the victim, through Wathe's receiver. / 攻击者刺向受害者的数据包，经由 Wathe 的接收器。 */
        void stab() {
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(victim.getId()), new Sender(attacker));
        }

        /**
         * Sharpens afresh at a whole victim and lands one stance stab at the chest (85 → 15) that the victim survives;
         * the stance is left up. / 对满血的受害者重新磨刀，并在胸部落下一次受害者承受得住的架势刺击（85 → 15）；架势保持举起。
         */
        void sharpenAndStabOnce() {
            body.restoreAll();
            check(!cooling(attacker) && !stance.isActive(), "the knife is down and not cooling before it is sharpened");
            sharpen();
            aim(attacker, feet, CHEST_UP);
            stab();
            checkPool(body, "one stance stab at a whole chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(stance.isActive() && !cooling(attacker), "a stab the victim survived keeps the stance and costs nothing yet");
        }

        /**
         * Three stance stabs one server tick apart that the whole victim survives: the chest (85 → 15), the abdomen
         * (70 → 0) and a leg (65 → 0, its last 5 points overflowing to the rest), 210 points in all. The stance has to
         * be up; it is left in the tick of the third stab, still up.
         * 间隔一个服务端刻的三次架势刺击，满血的受害者都承受得住：胸部（85 → 15）、腹部（70 → 0）与一条腿（65 → 0，最后 5 点溢出到
         * 其余部位），共 210 点。调用时架势须已举起；结束时停在第三刺的那一刻，架势仍举着。
         */
        void threeStabs(String who) {
            aim(attacker, feet, CHEST_UP);
            stab();
            checkPool(body, who + ": the first stance stab, at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            stance.serverTick();
            aim(attacker, feet, ABDOMEN_UP);
            stab();
            checkPool(body, who + ": the second stance stab, at the abdomen", 35, 15, 0, 60, 60, 65, 65, 20, 20);
            stance.serverTick();
            check(stance.isActive(), who + ": the stance holds after two stabs");
            aim(attacker, feet, LEG_UP);
            stab();
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX - 3 * 70 && body.health(BodyPart.HEAD) > 0
                            && body.health(BodyPart.CHEST) > 0 && !game.isPlayerDead(victim.getUuid()),
                    who + ": the third stance stab, at a leg, takes 70 more and kills nobody: "
                            + Arrays.toString(values(body)));
            check(stance.isActive(), who + ": the stance is still up in the tick of its third stab");
        }

        /** Brings a dead player back into the round, whole and where the victim stands. / 让死亡的玩家回到对局，状态完整并站回原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(feet);
            BodyHealthComponent.KEY.get(player).restoreAll();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void checkKnifeBody(ServerPlayerEntity dead) {
            List<PlayerBodyEntity> bodies = bodiesOf(dead);
            check(bodies.size() == 1, "the death leaves one body: " + bodies.size());
            check(GameConstants.DeathReasons.KNIFE.equals(bodies.get(0).getDeathReason()),
                    "the body's death reason: " + bodies.get(0).getDeathReason());
        }

        /**
         * Takes back what a Close Quarters raise or parry left outside the two players: the trait's raise ledger and
         * its forced knife locks. / 收回狭路相逢的举刀或格挡在两名玩家之外留下的状态：该词条的举刀记录及其强制小刀锁定。
         */
        void restoreCloseQuarters() {
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                player.clearActiveItem();
                CloseQuartersService.clear(player);
                ForcedMeleeCooldownService.clearPlayer(player);
            }
        }

        void restore() {
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
            }
            if (joined) {
                victim.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /** The context of a packet {@code player} sent. / {@code player} 所发数据包的上下文。 */
    private record Sender(ServerPlayerEntity player) implements ServerPlayNetworking.Context {
        @Override
        public MinecraftServer server() {
            return player.getServer();
        }

        @Override
        public PacketSender responseSender() {
            throw new UnsupportedOperationException("a knife stab answers nothing");
        }
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-knife-blade-" + name).getBytes(StandardCharsets.UTF_8));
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

    /** See {@code BodyDamageGameTest#endJoinProtection}. / 见 {@code BodyDamageGameTest#endJoinProtection}。 */
    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    /**
     * Makes the item use of {@code player} {@code ticks} old. The server counts a use down in the player's tick, and
     * this player is never ticked; the counter is protected and nothing public sets it, so the test sets it by name
     * (the development run uses the names of the source).
     * 把 {@code player} 的物品使用设为已持续 {@code ticks} 刻。服务器在玩家的 tick 中为使用倒计时，而这个玩家从不被 tick；该计数器
     * 是受保护的，也没有公开方法能设置它，因此测试按字段名设置（开发环境运行时使用源码中的名称）。
     */
    private static void setUseTicks(ServerPlayerEntity player, int ticks) {
        check(player.isUsingItem(), "an item is in use");
        try {
            Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            left.setAccessible(true);
            left.setInt(player, player.getActiveItem().getMaxUseTime(player) - ticks);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot age the item use of the test player: " + failure);
        }
        check(player.getItemUseTime() == ticks, "the item use is " + player.getItemUseTime() + " ticks old");
    }

    /**
     * Lets the attack charge of {@code player} fill: the charge grows in the player's tick, and this player is never
     * ticked. Set by name, like the item use above.
     * 让 {@code player} 的攻击蓄力充满：蓄力在玩家的 tick 中增长，而这个玩家从不被 tick。与上面的物品使用一样按字段名设置。
     */
    private static void chargeAttack(ServerPlayerEntity player) {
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
     * Stands the player in the test structure, facing west, far enough in that the attacker's eyes, two blocks west,
     * are inside it too: the Kunai and the Dual-Faced blades pick their target with a ray that blocks stop (as in
     * {@code BladeWeaponsGameTest}). / 让玩家站在测试结构中、面朝西，且足够靠里，使西侧两格处攻击者的眼睛同样位于结构内：苦无与
     * 双面人的刀刃用会被方块挡住的射线选靶（与 {@code BladeWeaponsGameTest} 相同）。
     */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(3, 2, 1)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    /**
     * Puts the attacker's eyes {@link #STRIKE_DISTANCE} in front of a victim standing at {@code feet}, two pixels
     * left of its axis and at head height, looking at the victim's plane and pitched so that the look passes the body
     * axis {@code targetUp} above the soles.
     * 把攻击者的眼睛放在站于 {@code feet} 处的受害者前方 {@link #STRIKE_DISTANCE} 处，偏离其轴线两个像素、位于头部高度，正对
     * 受害者所在平面，并调整俯仰角，使视线在脚底以上 {@code targetUp} 处穿过身体轴线。
     */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
        attacker.setYaw(STRIKER_YAW);
        attacker.setHeadYaw(STRIKER_YAW);
        // A positive pitch looks down. / 俯仰角为正表示向下看。
        attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        // ProjectileUtil.getCollision (the Kunai's and the Dual-Faced blades' pick) reads the look of the previous
        // tick; this player is never ticked. / ProjectileUtil.getCollision（苦无与双面人刀刃的选靶）读取上一刻的视线；这个玩家从不被 tick。
        attacker.prevYaw = attacker.getYaw();
        attacker.prevHeadYaw = attacker.getYaw();
        attacker.prevPitch = attacker.getPitch();
        check(attacker.getEyePos().distanceTo(eyes) < 1.0e-6, "the attacker's eyes are where the test put them");
    }

    /**
     * Swaps the stacks of the two hands, as the swap key does (no item use runs here, so nothing else of that key
     * matters). / 交换双手的物品堆，与换手键相同（此时没有物品使用，因此该键的其他行为无关紧要）。
     */
    private static void swapHands(ServerPlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        player.setStackInHand(Hand.MAIN_HAND, player.getOffHandStack());
        player.setStackInHand(Hand.OFF_HAND, main);
    }

    private static boolean cooling(ServerPlayerEntity player) {
        return player.getItemCooldownManager().isCoolingDown(WatheItems.KNIFE);
    }

    /** The knife's cooldown left, in ticks, read exactly; 0 when none. / 小刀剩余的冷却刻数（精确读取）；没有时为 0。 */
    private static int cooldownTicks(ServerPlayerEntity player) {
        return ExactItemCooldowns.remainingTicks(player, WatheItems.KNIFE);
    }

    /**
     * What a knife kill would cost {@code attacker} right now: Wathe's knife cooldown, 0 for a holder who pays none.
     * 此刻 {@code attacker} 用小刀击杀一次的代价：Wathe 的小刀冷却；不付冷却的持有者为 0。
     */
    private static int killCooldown(ServerPlayerEntity attacker) {
        return NonPlayerTargetWeapons.knifeStabCooldownTicks(attacker);
    }

    /**
     * The owner's price of a stance with {@code stabs} stabs (2026-12-03), worked out here by hand rather than read from
     * {@code BladeRules}: 33 % of the kill cooldown per stab, rounded up.
     * 所有者给出的 {@code stabs} 刺架势的代价（2026-12-03），在此手工算出而不读取 {@code BladeRules}：每刺击杀冷却的 33%，向上取整。
     */
    private static int stabsShare(int stabs, int killCooldown) {
        return (killCooldown * 33 * stabs + 99) / 100;
    }

    private static int[] values(BodyHealthComponent body) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        return values;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = values(body);
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
