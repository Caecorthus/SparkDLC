package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.gun.DestructionDerringer;
import dev.caecorthus.sparkdlc.item.gun.WatheGunRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolRules;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightRules;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotAim;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverItem;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverService;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTrait;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits;
import dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.GunShootPayload;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.demonhunter.DemonHunterShootC2SPacket;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The hitscan guns on the body-health pool ({@code item.gun}): Wathe's revolver and derringer through Wathe's own
 * {@code GunShootPayload.Receiver} with every handler the mod hooks on it, the Niko burst round, Heavy Artillery, the
 * Dominator's forced shot, the Knight's derringer, the marked derringer the Devil's Sister's shop sells, the Saint's
 * shot (which stays off the pool) and NoellesRoles' Demon Hunter pistol through its own receiver;
 * with health mode on and off. Expected body points are worked out by hand from the owner's sheet: a revolver or
 * derringer shot is 8.5 vanilla points (85 body points), the pistol 10 (100), on the one part the shooter's look
 * strikes; behind a whole Bodyguard vest (20 armour, 9 toughness on the chest slot) 8.5 keeps a factor of
 * 1 − (20 − 8.5 / 4.25) / 25 = 0.28, so the chest takes 24 of the 85 points, and 10 keeps 0.294, 29 of the 100.
 *
 * <p>The harness is that of {@code KnifeBladeGameTest}: real server players that never join, a faked running round,
 * one server task per test and a {@code finally} that puts every global back (the backfire chance and the
 * innocent-shot punishment included); the victim is put into the world because the receivers look their target up by
 * entity id. Tasks the receivers queue on Wathe's {@code Scheduler} are found by comparing its queue before and after
 * a shot and cancelled at once, so nothing a test queued runs in another test.</p>
 *
 * 部位血量池上的即时射线枪（{@code item.gun}）：经由 Wathe 自身的 {@code GunShootPayload.Receiver}（连同本模组挂在其上的全部处理器）
 * 的左轮与德林加、Niko 连射的一发、重炮手、支配者的强制开枪、骑士的德林加、恶魔之妹商店出售的带标记德林加、圣徒的一枪
 * （不进入血量池），以及经由其自身接收器的
 * NoellesRoles 猎魔枪；血量模式
 * 开启与关闭两种情况。期望的部位点数依据所有者伤害表手工算出：左轮或德林加一枪 8.5 点原版伤害（85 点部位伤害），猎魔枪 10 点
 * （100 点），落在射手视线击中的那一个部位上；隔着完好的保镖防弹衣（胸部槽 20 护甲、9 韧性），8.5 保留 1 − (20 − 8.5 / 4.25) / 25
 * = 0.28 的系数，胸部承受 85 点中的 24 点；10 保留 0.294，即 100 点中的 29 点。
 *
 * <p>测试支架沿用 {@code KnifeBladeGameTest}：从未加入的真实服务端玩家、伪造的进行中对局、每个测试一个服务器任务，并在
 * {@code finally} 中把所有全局状态恢复原状（包括走火概率与误伤惩罚）；受害者被放入世界，因为接收器按实体 id 查找目标。接收器
 * 排入 Wathe {@code Scheduler} 的任务通过比较一枪前后的队列找出并立即取消，因此测试排入的任何任务都不会在别的测试中运行。</p>
 */
public final class GunBodyShotGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim the shooter's eyes are. / 射手的眼睛位于受害者前方的距离。 */
    private static final double SHOT_DISTANCE = 2.0;
    /** The victim faces west (-X). / 受害者面朝西（-X）。 */
    private static final float VICTIM_YAW = 90.0F;
    /** A shooter in front of that victim looks east (+X). / 位于该受害者前方的射手朝东（+X）看。 */
    private static final float SHOOTER_YAW = -90.0F;
    /** Heights above the victim's soles at which a look passes the chest and the head. / 视线穿过胸部与头部时距脚底的高度。 */
    private static final double CHEST_UP = 20 * PX;
    private static final double HEAD_UP = 28 * PX;

    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};
    /** The sum of {@link #WHOLE}. / {@link #WHOLE} 之和。 */
    private static final int WHOLE_TOTAL = BodyHealthRules.TOTAL_MAX;
    private static final Identifier FIRST = Identifier.of("sparkdlc_gametest", "gun_body_shot_first");
    /**
     * The victim's pool total when Wathe was last asked to kill it, while {@link #recordPoolAtKill} listens: a death
     * restores the pool, so only the pool at the kill shows whether a kill with health mode off left it alone.
     * Wathe 最近一次被要求击杀某受害者时其血量池的总和（{@link #recordPoolAtKill} 监听期间）：死亡会恢复血量池，因此只有击杀
     * 时的血量池才能表明血量模式关闭时的击杀是否没有动它。
     */
    private static final Map<UUID, Integer> POOL_AT_KILL = new HashMap<>();
    /** Every kill Wathe was asked to make while {@link #recordPoolAtKill} listens. / 监听期间 Wathe 被要求执行的每一次击杀。 */
    private static final List<Asked> ASKED = new ArrayList<>();
    /**
     * When {@link #takeAlongWhen} dies, the listener kills this player too, as a kill hook of that death could (a
     * linked death); both null when unused. / {@link #takeAlongWhen} 死亡时，监听器也击杀此玩家，正如该死亡的某个击杀钩子可能
     * 做的（连带死亡）；不使用时两者均为 null。
     */
    private static @Nullable ServerPlayerEntity takeAlong;
    private static @Nullable ServerPlayerEntity takeAlongWhen;
    private static final Identifier TAKEN_ALONG = Identifier.of("sparkdlc_gametest", "taken_along");
    private static boolean poolListening;
    private static boolean poolRecording;

    /** One kill Wathe was asked to make. / Wathe 被要求执行的一次击杀。 */
    private record Asked(UUID victim, Identifier reason) {
    }
    /** One 8.5 shot at the chest behind a whole vest. / 隔着完好防弹衣打在胸部的一枪 8.5。 */
    private static final int[] VEST_SHOT = {35, 61, 70, 60, 60, 65, 65, 20, 20};
    /** One 10 shot at the chest behind a whole vest. / 隔着完好防弹衣打在胸部的一枪 10。 */
    private static final int[] VEST_PISTOL_SHOT = {35, 56, 70, 60, 60, 65, 65, 20, 20};

    /**
     * The numbers are the owner's: 8.5 for either Wathe gun, 10 for the Demon Hunter pistol.
     * 数值来自所有者：Wathe 两把枪各 8.5，猎魔枪 10。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNumbersAreTheOwners(TestContext context) {
        check(WatheGunRules.REVOLVER_SHOT_DAMAGE == 8.5F && WatheGunRules.DERRINGER_SHOT_DAMAGE == 8.5F,
                "a Wathe gun shot is 8.5");
        check(WatheGunRules.shotDamage(true) == WatheGunRules.DERRINGER_SHOT_DAMAGE
                && WatheGunRules.shotDamage(false) == WatheGunRules.REVOLVER_SHOT_DAMAGE, "shotDamage by the gun");
        check(DemonHunterPistolRules.SHOT_DAMAGE == 10.0F, "a Demon Hunter pistol shot is 10");
        context.complete();
    }

    /**
     * A revolver shot lands on the part the shooter's look strikes, through the armour over it: the chest behind a
     * vest takes 24 and the vest wears; nobody dies. A shot at the bare head kills, as a gun shot.
     * 左轮的一枪落在射手视线击中的部位上，并经过其上的护甲：隔着防弹衣的胸部承受 24 点，防弹衣损耗；无人死亡。打在裸露头部的
     * 一枪致命，死因为枪击。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRevolverShotLandsOnThePartItStrikesThroughArmour(TestContext context) {
        Round round = new Round(context, "revolver", WatheItems.REVOLVER);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            round.victim.equipStack(EquipmentSlot.CHEST, vest);
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            checkPool(round.body, "a revolver shot at the chest behind a vest", VEST_SHOT);
            check(vest.getDamage() > 0, "the vest wore: " + vest.getDamage());
            check(!round.game.isPlayerDead(round.victim.getUuid()) && round.bodiesOf(round.victim).isEmpty(),
                    "a wound kills nobody");

            round.cool();
            aim(round.shooter, round.feet, HEAD_UP);
            round.shoot();
            check(round.game.isPlayerDead(round.victim.getUuid()), "a revolver shot at the bare head kills");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pigGodGetsTheVigilantesPostShotBenefits(TestContext context) {
        Round round = new Round(context, "pig_god", WatheItems.REVOLVER);
        try {
            round.begin(false, SparkDlcRoles.pigGod(), WatheRoles.KILLER);
            round.join(round.victim);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(round.shooter);
            mood.setMood(1.0F);
            round.shoot();
            check(round.game.isPlayerDead(round.victim.getUuid()), "the revolver killed the killer");
            near(mood.getMood(), 1.0F, "no passenger mood penalty");
            check(ExactItemCooldowns.remainingTicks(round.shooter, WatheItems.REVOLVER) == 10 * 20,
                    "the police revolver cooldown is ten seconds");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The derringer is spent by its shot and refilled by Wathe only when its shooter kills: a wound leaves it spent;
     * a lethal shot (85 on the bare chest) refills it, which Wathe does only for the killer of its own kill call, so
     * the kill had the shooter as killer.
     * 德林加开枪即用掉，只有射手杀人时 Wathe 才会回填：伤势让它保持已用；致命一枪（裸露胸部 85 点）让它回填——Wathe 只为其击杀
     * 调用中的凶手回填，因此这次击杀的凶手就是射手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDerringerIsRefilledOnlyByAKill(TestContext context) {
        Round round = new Round(context, "derringer", WatheItems.DERRINGER);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            checkPool(round.body, "a derringer shot at the chest behind a vest", VEST_SHOT);
            check(round.spent(), "a wound leaves the derringer spent");

            round.victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            round.body.restoreAll();
            round.reload();
            round.cool();
            round.shoot();
            check(round.game.isPlayerDead(round.victim.getUuid()), "85 on the bare chest kills");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
            check(!round.spent(), "the kill refilled the shooter's derringer: the shooter was the killer");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The marked derringer's rules read the stack alone: Wathe's derringer carrying the mark is it; a plain derringer,
     * one whose mark is false and another item carrying the mark are not. It reaches 20 blocks where every other stack
     * keeps the reach it is asked with; every outcome but a voided one gives the round back; the stack the shop sells
     * is loaded, and each call hands out a stack of its own.
     * 带标记德林加的规则只读取物品堆：带有标记的 Wathe 德林加才算；普通德林加、标记为 false 的德林加以及带有同一标记的其他物品都
     * 不算。它的射程为 20 格，其余物品堆保持询问时给出的射程；除被判无效之外的每种结局都返还子弹；商店出售的物品堆是已装填的，
     * 每次调用给出各自独立的物品堆。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMarkedDerringersRulesReadTheStackAlone(TestContext context) {
        ItemStack marked = DestructionDerringer.stack();
        ItemStack plain = WatheItems.DERRINGER.getDefaultStack();
        ItemStack markedFalse = WatheItems.DERRINGER.getDefaultStack();
        markedFalse.set(SparkDlcDataComponents.DESTRUCTION_DERRINGER, false);
        ItemStack markedRevolver = WatheItems.REVOLVER.getDefaultStack();
        markedRevolver.set(SparkDlcDataComponents.DESTRUCTION_DERRINGER, true);

        check(marked.isOf(WatheItems.DERRINGER) && DestructionDerringer.is(marked),
                "the shop's stack is Wathe's derringer, marked");
        check(!DestructionDerringer.is(plain) && !DestructionDerringer.is(markedFalse)
                && !DestructionDerringer.is(ItemStack.EMPTY), "a derringer without the mark is a plain one");
        check(!DestructionDerringer.is(markedRevolver), "the mark on another item makes no marked derringer");

        check(DestructionDerringer.range(marked, 7.0) == 20.0, "a marked derringer reaches 20 blocks: "
                + DestructionDerringer.range(marked, 7.0));
        check(DestructionDerringer.range(plain, 7.0) == 7.0 && DestructionDerringer.range(markedFalse, 7.0) == 7.0
                        && DestructionDerringer.range(markedRevolver, 7.0) == 7.0
                        && DestructionDerringer.range(ItemStack.EMPTY, 7.0) == 7.0,
                "every other stack keeps the reach it is asked with");

        for (AttackOutcome outcome : AttackOutcome.values()) {
            check(DestructionDerringer.refillsOn(outcome) == (outcome != AttackOutcome.VOIDED),
                    "only a voided shot gives no round back: " + outcome);
        }

        check(!Boolean.TRUE.equals(marked.get(WatheDataComponentTypes.USED)), "the shop's stack is loaded");
        check(DestructionDerringer.stack() != marked, "each call hands out a stack of its own");
        context.complete();
    }

    /**
     * The marked derringer gets its round back from a shot that reached a player without killing: with health mode
     * on, a wound behind a vest and a lethal shot Iron Man took whole both leave it loaded, where the plain derringer
     * of {@link #aDerringerIsRefilledOnlyByAKill} stays spent. The shooter is an ordinary killer, not the Devil's
     * Sister whose shop sells it: the rule reads the stack, never its holder's role.
     * 带标记的德林加在打中玩家却没有打死时取回子弹：血量模式开启时，隔着防弹衣的伤势与被铁人整个接下的致命一枪都让它保持已装填，
     * 而 {@link #aDerringerIsRefilledOnlyByAKill} 中的普通德林加保持已用。射手是普通杀手，而不是商店出售它的恶魔之妹：规则读取的是
     * 物品堆，从不读取持有者的职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMarkedDerringerIsRefilledByAWoundAndByAnAbsorbedShot(TestContext context) {
        Round round = new Round(context, "marked_wound", WatheItems.DERRINGER);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.hold(DestructionDerringer.stack());
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            checkPool(round.body, "a marked derringer shot at the chest behind a vest", VEST_SHOT);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim) && round.bodiesOf(round.victim).isEmpty(),
                    "a wound kills nobody");
            check(!round.spent(), "a wound gives the marked derringer its round back");

            round.victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            round.body.restoreAll();
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(round.victim);
            ironMan.applyBuff();
            aim(round.shooter, round.feet, HEAD_UP);
            round.cool();
            round.shoot();
            check(!ironMan.hasBuff(), "Iron Man took the lethal shot");
            checkPool(round.body, "an absorbed shot leaves the body whole", WHOLE);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "an absorbed shot kills nobody");
            check(!round.spent(), "an absorbed shot gives the marked derringer its round back");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The same in classic mode, where a shot is a kill call: a shot the Guardian Angel's shield took whole, and one a
     * layer of Wathe's psycho armour took, leave the victim alive and the marked derringer loaded; the plain derringer
     * behind the same shield stays spent. The shooter is a Vigilante: any holder of the marked stack gets its rule.
     * 原模式下同样如此，此时一枪就是一次击杀调用：被守护天使护盾整个接下的一枪，以及被 Wathe 一层疯魔护甲接下的一枪，都让受害者存活、
     * 带标记的德林加保持已装填；同一护盾之后的普通德林加保持已用。射手是义警：带标记物品堆的任何持有者都适用其规则。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMarkedDerringerIsRefilledByAShieldedShotInClassicMode(TestContext context) {
        Round round = new Round(context, "marked_shield", WatheItems.DERRINGER);
        try {
            round.begin(false, WatheRoles.VIGILANTE, WatheRoles.KILLER);
            round.join(round.victim);
            round.hold(DestructionDerringer.stack());
            aim(round.shooter, round.feet, CHEST_UP);

            round.victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.shoot();
            check(!round.victim.hasStatusEffect(GuardianAngelEffects.guardianShield())
                            && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "the Guardian Angel's shield takes the marked derringer's shot and the victim lives");
            check(!round.spent(), "a shielded shot gives the marked derringer its round back");

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(round.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            round.cool();
            round.shoot();
            check(psycho.getArmour() == 0 && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "a psycho armour layer takes the next shot and the victim lives: " + psycho.getArmour());
            check(!round.spent(), "a shot psycho armour took gives the marked derringer its round back");
            psycho.psychoTicks = 0;

            round.hold(new ItemStack(WatheItems.DERRINGER));
            round.victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.cool();
            round.shoot();
            check(!round.victim.hasStatusEffect(GuardianAngelEffects.guardianShield())
                            && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "the Guardian Angel's shield takes the plain derringer's shot too");
            check(round.spent(), "a shielded shot leaves the plain derringer spent");
        } finally {
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(round.victim);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            round.victim.removeStatusEffect(GuardianAngelEffects.guardianShield());
            round.restore();
        }
        context.complete();
    }

    /**
     * A marked derringer that kills is loaded afterwards exactly as a plain one is, by Wathe's own refill for the
     * killer: on the pool (85 on the bare chest) and with health mode off (the kill outright), and it is still the
     * marked stack.
     * 打死人的带标记德林加之后处于已装填状态，与普通德林加完全一样，由 Wathe 自己为凶手做的回填完成：血量池上（裸露胸部 85 点）与
     * 血量模式关闭时（直接击杀）皆然，并且它仍是那个带标记的物品堆。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMarkedDerringerIsLoadedAfterAKill(TestContext context) {
        Round round = new Round(context, "marked_kill", WatheItems.DERRINGER);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.hold(DestructionDerringer.stack());
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            check(round.game.isPlayerDead(round.victim.getUuid()), "85 on the bare chest kills");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
            check(!round.spent(), "the kill leaves the marked derringer loaded");

            round.revive(round.victim);
            round.mode.setEnabled(false);
            round.cool();
            round.shoot();
            check(round.game.isPlayerDead(round.victim.getUuid()), "health mode off: the shot kills outright");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
            check(!round.spent(), "health mode off: the kill leaves the marked derringer loaded");
            check(DestructionDerringer.is(round.shooter.getMainHandStack()),
                    "the shooter still holds the marked stack");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A voided shot gives nothing back: the Devil's Sister cannot hurt Remilia or the Maid Sakuya, so her marked
     * derringer's shot at either, in classic mode and on the pool, kills nobody, leaves the body whole and the
     * derringer spent. Her next shot, at a civilian behind the Guardian Angel's shield, reloads it: the immunity kept
     * the round, not the shooter's role.
     * 被判无效的一枪什么都不返还：恶魔之妹伤害不了蕾米莉亚与女仆长咲夜，因此她用带标记的德林加射向其中任何一人时，无论原模式还是
     * 血量池，都不会打死任何人，身体保持完好，德林加保持已用。她的下一枪射向守护天使护盾之后的平民，则会装填：扣下子弹的是免疫，
     * 而不是射手的职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aVoidedShotLeavesAMarkedDerringerSpent(TestContext context) {
        Round round = new Round(context, "marked_voided", WatheItems.DERRINGER);
        try {
            round.begin(false, SparkDlcRoles.furandoru(), SparkDlcRoles.remilia());
            round.join(round.victim);
            round.hold(DestructionDerringer.stack());
            aim(round.shooter, round.feet, CHEST_UP);
            for (Role spared : List.of(SparkDlcRoles.remilia(), SparkDlcRoles.maidSakuya())) {
                for (boolean healthMode : new boolean[] {false, true}) {
                    String what = "the Devil's Sister's shot at " + spared.identifier()
                            + (healthMode ? " on the pool" : " in classic mode");
                    round.game.addRole(round.victim, spared);
                    round.mode.setEnabled(healthMode);
                    round.reload();
                    round.cool();
                    round.shoot();
                    check(GameFunctions.isPlayerPlayingAndAlive(round.victim) && round.bodiesOf(round.victim).isEmpty(),
                            what + " kills nobody");
                    checkPool(round.body, what + " leaves the body whole", WHOLE);
                    check(round.spent(), what + " leaves the marked derringer spent");
                }
            }

            round.mode.setEnabled(false);
            round.game.addRole(round.victim, WatheRoles.CIVILIAN);
            round.victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.reload();
            round.cool();
            round.shoot();
            check(!round.victim.hasStatusEffect(GuardianAngelEffects.guardianShield())
                            && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "the Guardian Angel's shield takes her shot at a civilian");
            check(!round.spent(), "her shielded shot gives the marked derringer its round back");
        } finally {
            round.victim.removeStatusEffect(GuardianAngelEffects.guardianShield());
            round.restore();
        }
        context.complete();
    }

    /**
     * A miss gives nothing back: a marked derringer's shot at nobody (target id -1), with a player standing in front
     * of the shooter, spends the round and touches nobody.
     * 打空什么都不返还：带标记的德林加对空开出的一枪（目标 id 为 -1），即使射手面前站着一名玩家，也会用掉子弹且不触及任何人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMissLeavesAMarkedDerringerSpent(TestContext context) {
        Round round = new Round(context, "marked_miss", WatheItems.DERRINGER);
        try {
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.hold(DestructionDerringer.stack());
            aim(round.shooter, round.feet, CHEST_UP);
            check(!round.spent(), "the marked derringer starts loaded");
            round.miss();
            check(round.spent(), "a miss leaves the marked derringer spent");
            checkPool(round.body, "a miss touches nobody", WHOLE);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "a miss kills nobody");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Wathe's innocent-shot punishment follows a real death only (owner 2026-11-30). An innocent shooter with a
     * certain backfire and the "kill the shooter" punishment: a wound, and a lethal shot a shield absorbed whole,
     * cost nothing (no backfire, the gun kept, nothing queued); a shot that kills the victim backfires and kills the
     * shooter as well. With no backfire, the death queues Wathe's gun drop.
     * Wathe 的误伤惩罚只跟随真实死亡（所有者 2026-11-30）。好人射手、走火必然发生、惩罚为“处死射手”：伤势，以及被护盾整个吸收的
     * 致命一枪，都不付出任何代价（不走火、保留枪、不排入任何任务）；打死受害者的一枪走火并同样杀死射手。不走火时，死亡让 Wathe 的
     * 缴枪入队。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anInnocentShotIsPunishedOnlyForADeath(TestContext context) {
        Round round = new Round(context, "innocent", WatheItems.REVOLVER);
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(round.shooter);
            mood.setMood(1.0F);

            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            List<Scheduler.ScheduledTask> queued = round.shootQueuing();
            checkPool(round.body, "an innocent's shot at the chest behind a vest", VEST_SHOT);
            check(queued.isEmpty(), "a wound queues no punishment: " + queued.size());
            check(GameFunctions.isPlayerPlayingAndAlive(round.shooter) && round.holdsGun(),
                    "a wound neither backfires nor takes the gun");
            near(mood.getMood(), 1.0F, "a wound costs the passenger no mood");

            round.victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            round.body.restoreAll();
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(round.victim);
            ironMan.applyBuff();
            round.cool();
            aim(round.shooter, round.feet, HEAD_UP);
            queued = round.shootQueuing();
            check(!ironMan.hasBuff(), "Iron Man took the lethal shot");
            checkPool(round.body, "an absorbed shot leaves the body whole", WHOLE);
            check(queued.isEmpty() && GameFunctions.isPlayerPlayingAndAlive(round.shooter) && round.holdsGun(),
                    "an absorbed shot costs the shooter nothing");
            near(mood.getMood(), 1.0F, "an absorbed shot costs the passenger no mood");

            round.cool();
            queued = round.shootQueuing();
            check(round.game.isPlayerDead(round.victim.getUuid()), "the head shot kills the victim");
            check(round.game.isPlayerDead(round.shooter.getUuid()), "the death backfires on the innocent shooter");
            round.checkBody(round.shooter, GameConstants.DeathReasons.GUN_BACKFIRE);
            check(queued.isEmpty(), "a backfire queues nothing else");

            round.revive(round.victim);
            round.revive(round.shooter);
            round.game.setBackfireChance(0.0F);
            mood.setMood(1.0F);
            round.cool();
            queued = round.shootQueuing();
            check(round.game.isPlayerDead(round.victim.getUuid()), "the head shot kills the victim again");
            check(GameFunctions.isPlayerPlayingAndAlive(round.shooter), "no backfire at chance 0");
            check(queued.size() == 1, "the death queues Wathe's gun drop: " + queued.size());
            near(mood.getMood(), 0.65F, "the death costs the passenger Wathe's 0.35 mood");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * With health mode off the revolver is Wathe's, bit for bit: a certain backfire kills the innocent shooter before
     * the shot and the victim is untouched; without one the bare chest dies outright, the pool untouched, and the gun
     * drop is queued at the shot.
     * 血量模式关闭时左轮完全是 Wathe 的：必然的走火在开枪之前杀死好人射手，受害者毫发无损；不走火时裸露胸部直接死亡，血量池不变，
     * 缴枪在开枪时即入队。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffTheRevolverIsWathes(TestContext context) {
        Round round = new Round(context, "off", WatheItems.REVOLVER);
        try {
            round.begin(false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            aim(round.shooter, round.feet, CHEST_UP);
            List<Scheduler.ScheduledTask> queued = round.shootQueuing();
            check(round.game.isPlayerDead(round.shooter.getUuid()), "the backfire kills the shooter at once");
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "a backfire spares the victim");
            check(queued.isEmpty(), "a backfire queues nothing");

            round.revive(round.shooter);
            round.game.setBackfireChance(0.0F);
            round.cool();
            recordPoolAtKill();
            queued = round.shootQueuing();
            check(round.game.isPlayerDead(round.victim.getUuid()), "the shot kills outright");
            // The death restores the pool; the pool at the kill shows the shot never touched it.
            // 死亡会恢复血量池；击杀时的血量池表明这一枪从未动过它。
            Integer pool = POOL_AT_KILL.get(round.victim.getUuid());
            check(pool != null && pool == WHOLE_TOTAL, "health mode off: the kill found the pool whole: " + pool);
            check(queued.size() == 1, "the gun drop is queued at the shot: " + queued.size());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Standard Revolver never drops (owner 2026-12-14: "秃鹫的制式左轮会掉。不应该掉的"), whoever holds it. Under the
     * harshest setting (a certain backfire and the "kill the shooter" punishment) a shot that kills a civilian costs
     * the shooter nothing but the round: a Vulture with health mode off and on, and a civilian holder, the one Wathe's
     * revolver backfires on. A death then leaves the gun, rounds included, in the dead holder's inventory.
     * 制式左轮永不掉落（所有者 2026-12-14：“秃鹫的制式左轮会掉。不应该掉的”），无论谁持有。在最严厉的设置下（必然走火加“击杀射手”
     * 惩罚），打死平民的一枪除了那发子弹之外不让射手付出任何代价：血量模式关闭与开启时的秃鹫，以及平民持有者（Wathe 左轮会对其
     * 走火的那一类）。随后的死亡把枪连同子弹留在死者的物品栏里。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStandardRevolverNeverDrops(TestContext context) {
        Round round = new Round(context, "standard", SparkDlcItems.standardRevolver());
        try {
            round.begin(false, Noellesroles.VULTURE, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            for (int loaded = 1; loaded <= 4; loaded++) {
                check(StandardRevolverService.loadRound(round.shooter) == StandardRevolverService.LoadResult.LOADED
                        && StandardRevolverItem.rounds(round.shooter.getMainHandStack()) == loaded,
                        "the shop loads round " + loaded);
            }
            aim(round.shooter, round.feet, HEAD_UP);

            checkStandardRevolverShot(round, "a Vulture, health mode off", 3);

            round.mode.setEnabled(true);
            checkStandardRevolverShot(round, "a Vulture, health mode on", 2);

            round.mode.setEnabled(false);
            round.game.addRole(round.shooter, WatheRoles.CIVILIAN);
            checkStandardRevolverShot(round, "a civilian holder", 1);

            ItemStack held = round.shooter.getMainHandStack();
            check(!GameFunctions.shouldDropOnDeath(held, round.shooter), "Wathe's death loop is told to keep it");
            GameFunctions.killPlayer(round.shooter, true, null, GameConstants.DeathReasons.GENERIC);
            check(round.game.isPlayerDead(round.shooter.getUuid()), "the holder died");
            check(round.holdsGun() && StandardRevolverItem.rounds(round.shooter.getMainHandStack()) == 1,
                    "the dead holder keeps the gun and its round");
            check(droppedStandardRevolvers(round).isEmpty(), "the death drops no Standard Revolver");
        } finally {
            droppedStandardRevolvers(round).forEach(Entity::discard);
            round.restore();
        }
        context.complete();
    }

    /**
     * One killing shot of the round's Standard Revolver at the revived victim: the victim dies, nothing is queued (the
     * gun drop and the custom-faction punishment both go through Wathe's {@code Scheduler}), the shooter lives and
     * still holds the gun, now with {@code roundsLeft} rounds, and no Standard Revolver lies on the ground.
     * 用本局的制式左轮对复活后的受害者打出致命一枪：受害者死亡，没有任何任务入队（缴枪与自定义阵营惩罚都经由 Wathe 的
     * {@code Scheduler}），射手存活且仍持有这把枪（剩 {@code roundsLeft} 发），地上也没有制式左轮。
     */
    private static void checkStandardRevolverShot(Round round, String who, int roundsLeft) {
        if (round.game.isPlayerDead(round.victim.getUuid())) {
            round.revive(round.victim);
        }
        round.cool();
        List<Scheduler.ScheduledTask> queued = round.shootQueuing();
        check(round.game.isPlayerDead(round.victim.getUuid()), who + ": the shot kills the civilian");
        check(queued.isEmpty(), who + ": no punishment is queued: " + queued.size());
        check(GameFunctions.isPlayerPlayingAndAlive(round.shooter), who + ": no backfire, no shooter kill");
        check(round.holdsGun() && StandardRevolverItem.rounds(round.shooter.getMainHandStack()) == roundsLeft,
                who + ": the gun stays in hand, one round spent: "
                        + StandardRevolverItem.rounds(round.shooter.getMainHandStack()));
        check(droppedStandardRevolvers(round).isEmpty(), who + ": no Standard Revolver is dropped");
    }

    private static List<ItemEntity> droppedStandardRevolvers(Round round) {
        return round.world.getEntitiesByClass(ItemEntity.class, new Box(round.feet, round.feet).expand(16.0),
                item -> StandardRevolverItem.isStandardRevolver(item.getStack()));
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLateSaintPressReplaysTheShotAndItsDisarm(TestContext context) {
        Round round = new Round(context, "late_saint", WatheItems.REVOLVER);
        try {
            round.begin(false, WatheRoles.CIVILIAN, SparkDlcRoles.saint());
            round.join(round.victim);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(0.0F);
            FerrymanPlayerComponent skill = FerrymanPlayerComponent.KEY.get(round.victim);
            skill.setCooldown(0);
            PlayerShopComponent.KEY.get(round.victim).setBalance(75);
            aim(round.shooter, round.feet, HEAD_UP);
            check(round.shootQueuing().isEmpty() && skill.isPardoning(), "the shot is pending");
            skill.openPardon(round.shooter.getUuid(), GameConstants.DeathReasons.GUN, true, round.world.getTime());
            List<Scheduler.ScheduledTask> before = List.copyOf(tasks());
            boolean saved = FerrymanPardonService.onPress(round.victim);
            round.queued.addAll(tasks());
            round.queued.removeAll(before);
            check(!saved && round.game.isPlayerDead(round.victim.getUuid()), "the deadline is too late");
            check(round.queued.size() == 1, "the replay owes one disarm, got " + round.queued.size());
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSaintRefusingARevolverShotSparesTheGun(TestContext context) {
        for (boolean pool : new boolean[]{false, true}) {
            Round round = new Round(context, "refusal_" + pool, WatheItems.REVOLVER);
            try {
                round.begin(pool, WatheRoles.CIVILIAN, SparkDlcRoles.saint());
                round.join(round.victim);
                round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
                round.game.setBackfireChance(0.0F);
                PlayerShopComponent.KEY.get(round.victim).setBalance(75);
                FerrymanPlayerComponent.KEY.get(round.victim).setCooldown(0);
                aim(round.shooter, round.feet, HEAD_UP);
                check(round.shootQueuing().isEmpty(), "no disarm while the Saint can still refuse");
                check(FerrymanPardonService.onPress(round.victim), "the Saint refused the shot");
                check(round.holdsGun() && ExactItemCooldowns.remainingTicks(round.shooter, WatheItems.REVOLVER) == 200,
                        "the shooter keeps the revolver with ten seconds left");
                check(!HunterPlayerComponent.KEY.get(round.shooter).isRooted()
                        && !round.shooter.hasStatusEffect(StatusEffects.GLOWING), "an unarmed Saint applies neither effect");
            } finally {
                AdminCooldownClear.beforeRemove(round.shooter, WatheItems.REVOLVER);
                round.restore();
            }
        }
        context.complete();
    }

    /**
     * The Saint's gun never kills (owner 2026-11-28) and stays off the pool: with health mode on, her revolver shot at
     * the chest behind a vest (a wound on the pool) and at the bare chest (85, lethal on the pool) leaves the body
     * whole, and the victim lives, rooted and glowing. The wound is the case that tells: a lethal hit's kill would be
     * cancelled by her rule and rolled back anyway.
     * 圣徒的枪永不杀人（所有者 2026-11-28），且不进入血量池：血量模式开启时，她的左轮打在防弹衣后的胸部（在血量池上是伤势）与
     * 裸露的胸部（85 点，在血量池上致命）都让身体保持完好，受害者存活，被禁锢并发光。能分辨对错的是伤势这一枪：致命一击的击杀
     * 无论如何都会被她的规则取消并回滚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSaintsShotRootsAndStaysOffThePool(TestContext context) {
        Round round = new Round(context, "saint", WatheItems.REVOLVER);
        try {
            round.begin(true, SparkDlcRoles.saint(), WatheRoles.CIVILIAN);
            round.join(round.victim);
            aim(round.shooter, round.feet, CHEST_UP);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            round.shoot();
            checkSaintsShot(round, "behind a vest");
            round.victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            round.cool();
            round.shoot();
            checkSaintsShot(round, "at the bare chest");
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSaintsShotLeavesTofanaUnspent(TestContext context) {
        Round round = new Round(context, "saint_tofana", WatheItems.REVOLVER);
        try {
            round.begin(true, SparkDlcRoles.saint(), SparkDlcRoles.witchMaiden());
            round.join(round.victim);
            round.victim.getInventory().setStack(4, SparkDlcItems.tofanaElixir().getDefaultStack());
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            check(round.victim.getInventory().count(SparkDlcItems.tofanaElixir()) == 1,
                    "a non-lethal Saint shot does not consume the elixir");
            check(GameFunctions.isPlayerPlayingAndAlive(round.shooter), "the Saint suffers no retaliation");
            checkSaintsShot(round, "at a Tofana holder");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Saint's shot never triggers the Jester (owner 2026-12-12, 「圣徒枪有小丑词条的玩家时会触发小丑词条」): a lethal
     * revolver shot at a hidden Jester trait holder leaves them an unrevealed civilian, rooted and glowing like anyone
     * she shoots, and the same shot at NoellesRoles' real Jester starts no fake death.
     * 圣徒的枪击从不触发小丑（所有者 2026-12-12，「圣徒枪有小丑词条的玩家时会触发小丑词条」）：致命的左轮一枪打在隐藏小丑词条
     * 持有者身上，持有者仍是未揭示词条的平民，与她打中的任何人一样被禁锢并发光；同样一枪打在 NoellesRoles 的真正小丑身上也不会
     * 让其进入假死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSaintsShotNeverTriggersTheJester(TestContext context) {
        Round round = new Round(context, "saint_jester", WatheItems.REVOLVER);
        try {
            round.begin(true, SparkDlcRoles.saint(), WatheRoles.CIVILIAN);
            round.join(round.victim);
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(round.victim);
            traits.setActiveTraits(List.of(JesterTrait.ID), TraitAssignmentReason.COMMAND);
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            check(!round.game.isRole(round.victim, Noellesroles.JESTER)
                            && round.game.isRole(round.victim, WatheRoles.CIVILIAN)
                            && traits.hasActiveTrait(JesterTrait.ID) && !traits.isVisibleToOwner(JesterTrait.ID),
                    "a Saint's shot leaves the hidden Jester holder an unrevealed civilian");
            JesterPlayerComponent holder = JesterPlayerComponent.KEY.get(round.victim);
            check(holder.spectatorTicks <= 0 && !holder.isTransitioning() && !holder.inPsychoMode,
                    "a Saint's shot starts no fake death for the hidden Jester holder");
            checkSaintsShot(round, "at a hidden Jester");

            traits.clearActiveTraits(TraitRemovalReason.INTERNAL);
            round.game.addRole(round.victim, Noellesroles.JESTER);
            JesterPlayerComponent.KEY.get(round.victim).reset();
            round.cool();
            round.reload();
            round.shoot();
            JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(round.victim);
            check(jester.spectatorTicks <= 0 && !jester.isTransitioning() && !jester.inPsychoMode
                            && !round.victim.isSpectator(),
                    "a Saint's shot starts no fake death for the real Jester");
            checkSaintsShot(round, "at the real Jester");
        } finally {
            JesterPlayerComponent.KEY.get(round.victim).reset();
            round.restore();
        }
        context.complete();
    }

    /**
     * A Saint's shot left the pool whole, killed nobody, rooted the victim and made them glow; then clears both.
     * 圣徒的一枪让血量池保持完好、没有杀死任何人，并禁锢受害者、使其发光；随后清除这两者。
     */
    private static void checkSaintsShot(Round round, String where) {
        checkPool(round.body, "a Saint's shot " + where + " leaves the pool whole", WHOLE);
        check(GameFunctions.isPlayerPlayingAndAlive(round.victim) && round.bodiesOf(round.victim).isEmpty(),
                "a Saint's shot " + where + " kills nobody");
        HunterPlayerComponent hunter = HunterPlayerComponent.KEY.get(round.victim);
        check(hunter.isRooted(), "a Saint's shot " + where + " roots the victim");
        check(round.victim.hasStatusEffect(StatusEffects.GLOWING), "a Saint's shot " + where + " makes the victim glow");
        hunter.reset();
        round.victim.removeStatusEffect(StatusEffects.GLOWING);
    }

    /**
     * Heavy Artillery on the pool: a Vigilante's revolver shot within 5 blocks that a shield took whole lands once
     * more and kills; without the trait the shield takes it and the victim lives untouched; a wound is never repeated.
     * 血量池上的重炮手：义警 5 格内被护盾整个接下的左轮一枪再落一次并致命；没有该词条时护盾接下这一枪，受害者毫发无损；伤势从不
     * 重复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void heavyArtilleryRepeatsAShieldedShot(TestContext context) {
        Round round = new Round(context, "heavy_artillery", WatheItems.REVOLVER);
        try {
            round.begin(true, WatheRoles.VIGILANTE, WatheRoles.KILLER);
            round.join(round.victim);
            IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(round.victim);
            aim(round.shooter, round.feet, HEAD_UP);

            ironMan.applyBuff();
            round.shoot();
            check(!ironMan.hasBuff() && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "without Heavy Artillery Iron Man takes the shot and the victim lives");
            checkPool(round.body, "an absorbed shot leaves the body whole", WHOLE);

            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(round.shooter);
            traits.setActiveTraits(List.of(PoliceTraits.HEAVY_ARTILLERY), TraitAssignmentReason.INTERNAL);
            check(traits.hasActiveTrait(PoliceTraits.HEAVY_ARTILLERY), "the shooter holds Heavy Artillery");

            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            round.cool();
            round.shoot();
            checkPool(round.body, "Heavy Artillery does not repeat a wound", VEST_SHOT);

            round.body.restoreAll();
            ironMan.applyBuff();
            aim(round.shooter, round.feet, HEAD_UP);
            round.cool();
            round.shoot();
            check(!ironMan.hasBuff(), "Iron Man took the first strike");
            check(round.game.isPlayerDead(round.victim.getUuid()), "Heavy Artillery's repeat kills");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Heavy Artillery in classic mode (2026-12-03, mode parity): the owner's pool rule now holds there too, through the
     * core's repeat instead of a second kill call of its own. A Vigilante's revolver shot within 5 blocks that the
     * Guardian Angel's shield (a converted shield) took whole is struck once more by the outer kill wrap and kills;
     * without the trait the shield takes it and the victim lives.
     * 原模式下的重炮手（2026-12-03，模式互通）：所有者为血量池定下的规则如今在原模式下同样成立，由核心的重复完成，不再是它自己的
     * 第二次击杀调用。义警 5 格内被守护天使护盾（已转换的护盾）整个接下的左轮一枪由最外层击杀包装再出手一次并致命；没有该词条时护盾
     * 接下这一枪，受害者存活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void heavyArtilleryRepeatsAShieldedShotInClassicMode(TestContext context) {
        Round round = new Round(context, "heavy_artillery_classic", WatheItems.REVOLVER);
        try {
            round.begin(false, WatheRoles.VIGILANTE, WatheRoles.KILLER);
            round.join(round.victim);
            aim(round.shooter, round.feet, CHEST_UP);

            round.victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.shoot();
            check(!round.victim.hasStatusEffect(GuardianAngelEffects.guardianShield())
                            && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "without Heavy Artillery the Guardian Angel's shield takes the shot and the victim lives");

            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(round.shooter);
            traits.setActiveTraits(List.of(PoliceTraits.HEAVY_ARTILLERY), TraitAssignmentReason.INTERNAL);
            check(traits.hasActiveTrait(PoliceTraits.HEAVY_ARTILLERY), "the shooter holds Heavy Artillery");
            round.victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.cool();
            round.shoot();
            check(!round.victim.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                    "the Guardian Angel's shield took the first strike");
            check(round.game.isPlayerDead(round.victim.getUuid()), "Heavy Artillery's repeat kills in classic mode");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
        } finally {
            round.victim.removeStatusEffect(GuardianAngelEffects.guardianShield());
            round.restore();
        }
        context.complete();
    }

    /**
     * A Niko burst round is a full revolver shot on the part the server's own pick strikes (the round is fired as the
     * server fires it: its pick along the shooter's real look, then the round), each round on its own; its
     * punishment waits for a death: an innocent shooter with a certain backfire is untouched by a wound, and dies of
     * the backfire after a round that kills. With health mode off the backfire comes first and spares the victim.
     * Niko 连射的一发是落在服务端自身选靶所击中部位上的完整一枪左轮（这一发按服务端的方式打出：沿射手真实视线选靶，再结算这一
     * 发），每发各自结算；其惩罚等待死亡：走火必然发生的好人射手不会因伤势受罚，而在打死目标的一发之后死于走火。血量模式关闭时
     * 走火先发生并放过受害者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aNikoRoundIsAFullShotPunishedOnlyForADeath(TestContext context) {
        Round round = new Round(context, "niko", WatheItems.REVOLVER);
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));

            AtomicReference<Runnable> pending = new AtomicReference<>();
            nikoRound(round, CHEST_UP, pending);
            checkPool(round.body, "one Niko round at the chest behind a vest", VEST_SHOT);
            check(pending.get() == null && GameFunctions.isPlayerPlayingAndAlive(round.shooter),
                    "a wound neither backfires nor leaves a punishment pending");
            nikoRound(round, CHEST_UP, pending);
            int chest = round.body.health(BodyPart.CHEST);
            check(chest < 61 && chest > 0 && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "the second round is a full shot of its own: chest " + chest);

            round.victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            round.body.restoreAll();
            nikoRound(round, HEAD_UP, pending);
            check(round.game.isPlayerDead(round.victim.getUuid()), "a round at the bare head kills");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
            check(round.game.isPlayerDead(round.shooter.getUuid()), "the death backfires on the innocent shooter");

            round.revive(round.victim);
            round.revive(round.shooter);
            round.mode.setEnabled(false);
            nikoRound(round, HEAD_UP, pending);
            check(round.game.isPlayerDead(round.shooter.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "health mode off: the backfire comes first and spares the victim");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The deferred backfire never asks Wathe to kill a dead shooter: an innocent's revolver shot and Niko round, each
     * killing the victim on the pool with a certain backfire, while the victim's death takes the shooter along (as a
     * kill hook of that death could). The shooter dies once, of the linked death, and is never asked to die of the
     * backfire.
     * 推迟的走火绝不要求 Wathe 击杀已死的射手：好人的左轮一枪与 Niko 一发各自在血量池上打死受害者、走火必然发生，而受害者的死亡
     * 把射手一并带走（正如该死亡的某个击杀钩子可能做的）。射手只死一次，死于连带死亡，从不被要求死于走火。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aShooterTheDeathTookIsNotAskedToBackfire(TestContext context) {
        Round round = new Round(context, "taken_along", WatheItems.REVOLVER);
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.game.setBackfireChance(1.0F);
            recordPoolAtKill();

            aim(round.shooter, round.feet, HEAD_UP);
            takeAlongWhen = round.victim;
            takeAlong = round.shooter;
            round.shootQueuing();
            checkTakenAlong(round, "a revolver shot");

            round.revive(round.victim);
            round.revive(round.shooter);
            ASKED.clear();
            takeAlongWhen = round.victim;
            takeAlong = round.shooter;
            nikoRound(round, HEAD_UP, new AtomicReference<>());
            checkTakenAlong(round, "a Niko round");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Both died, the shooter of the linked death, and Wathe was never asked to kill the shooter with the backfire.
     * 两人都已死亡，射手死于连带死亡，且 Wathe 从未被要求以走火击杀射手。
     */
    private static void checkTakenAlong(Round round, String what) {
        UUID shooter = round.shooter.getUuid();
        check(round.game.isPlayerDead(round.victim.getUuid()) && round.game.isPlayerDead(shooter),
                what + ": the victim died, and the shooter with it");
        check(ASKED.stream().anyMatch(asked -> asked.victim().equals(shooter) && asked.reason() == TAKEN_ALONG),
                what + ": the shooter died of the linked death: " + ASKED);
        check(ASKED.stream().noneMatch(asked -> asked.victim().equals(shooter)
                        && asked.reason() == GameConstants.DeathReasons.GUN_BACKFIRE),
                what + ": a dead shooter is not asked to die of the backfire: " + ASKED);
    }

    /**
     * The Knight's derringer at a good player: a wound costs no sanity and leaves the derringer spent; a kill costs
     * the whole bar and does not refill it.
     * 骑士用德林加射击好人：伤势不扣理智，德林加保持已用；击杀扣掉整条理智，且不回填。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKnightsWrongDerringerShotCostsOnlyForADeath(TestContext context) {
        Round round = new Round(context, "knight", WatheItems.DERRINGER);
        try {
            round.begin(true, SparkDlcRoles.knight(), WatheRoles.CIVILIAN);
            round.join(round.victim);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(round.shooter);
            mood.setMood(1.0F);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            checkPool(round.body, "the Knight's derringer at the chest behind a vest", VEST_SHOT);
            near(mood.getMood(), 1.0F, "a wound costs the Knight no sanity");
            check(round.spent(), "the derringer stays spent");

            aim(round.shooter, round.feet, HEAD_UP);
            round.reload();
            round.cool();
            round.shoot();
            check(round.game.isPlayerDead(round.victim.getUuid()), "the head shot kills");
            near(mood.getMood(), 1.0F - KnightRules.WRONG_KILL_MOOD_COST, "a good kill costs the Knight's sanity");
            check(round.spent(), "a good kill does not refill the Knight's derringer");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Dominator's forced shot, aimed by the server, is a revolver shot on the pool like a hand shot: a wound pays
     * the Dominator nothing, a kill pays the forced-shot reward.
     * 由服务端瞄准的支配者强制开枪与亲手开枪一样，是血量池上的一枪左轮：伤势不给支配者任何报酬，击杀则支付强制开枪奖励。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aForcedShotPaysTheDominatorOnlyForADeath(TestContext context) {
        Round round = new Round(context, "forced", WatheItems.REVOLVER);
        ServerPlayerEntity dominator = newPlayer(context, "forced_dominator");
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.game.addRole(dominator, WatheRoles.KILLER);
            round.join(round.victim);
            PlayerShopComponent purse = PlayerShopComponent.KEY.get(dominator);
            int before = purse.getBalance();
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            // Turned to the bare head this tick: the pick reads the previous tick's look (the chest), and so must the
            // part. / 本刻转向裸露的头部：选靶读取上一刻的视线（胸部），部位也必须如此。
            round.shooter.setPitch(pitchAt(HEAD_UP));
            DominatorForcedShotAim.Shot aimed = DominatorForcedShotAim.resolve(round.shooter);
            check(aimed.victim() == round.victim && aimed.targetId() == round.victim.getId(),
                    "the server's forced aim finds the victim: " + aimed);
            DominatorForcedShotService.fireNow(round.shooter, dominator);
            checkPool(round.body, "a forced shot along the picked look, at the chest behind a vest", VEST_SHOT);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "the turn to the head did not count");
            check(purse.getBalance() == before, "a wound pays the Dominator nothing: " + purse.getBalance());

            aim(round.shooter, round.feet, HEAD_UP);
            DominatorForcedShotService.fireNow(round.shooter, dominator);
            check(round.game.isPlayerDead(round.victim.getUuid()), "the forced head shot kills");
            round.checkBody(round.victim, GameConstants.DeathReasons.GUN);
            check(purse.getBalance() == before + DominatorRules.FORCED_SHOT_KILL_REWARD,
                    "a kill pays the Dominator: " + purse.getBalance());
        } finally {
            round.game.getRoles().remove(dominator.getUuid());
            round.game.getGameProfiles().remove(dominator.getUuid());
            round.restore();
        }
        context.complete();
    }

    /**
     * The Jester's fake death needs a lethal pool: an innocent's revolver shot that only wounds a Jester starts no
     * fake death.
     * 小丑的假死需要致死的血量池：好人的左轮只造成伤势时，小丑不会进入假死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWoundedJesterDoesNotFakeHerDeath(TestContext context) {
        Round round = new Round(context, "jester", WatheItems.REVOLVER);
        try {
            round.begin(true, WatheRoles.CIVILIAN, Noellesroles.JESTER);
            round.join(round.victim);
            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            round.shoot();
            checkPool(round.body, "an innocent's shot at a Jester's vest", VEST_SHOT);
            JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(round.victim);
            check(jester.spectatorTicks <= 0 && !jester.isTransitioning() && !jester.inPsychoMode
                            && !round.victim.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(round.victim),
                    "a wound starts no fake death");
        } finally {
            JesterPlayerComponent.KEY.get(round.victim).reset();
            round.restore();
        }
        context.complete();
    }

    /**
     * NoellesRoles' Demon Hunter pistol on the pool: a frenzied target takes 10 on the part the look strikes (the
     * bullet still comes back); two psycho layers are both spent by one shot, NoellesRoles' by hand and the pool's
     * psycho shield, and the body stays whole; a bare head dies of the pistol; a target neither frenzied nor a Jester
     * takes nothing. With health mode off the pistol kills a frenzied target outright.
     * 血量池上的 NoellesRoles 猎魔枪：疯魔目标在视线击中的部位承受 10 点（子弹仍会返还）；两层疯魔护甲被一枪全部消耗——
     * NoellesRoles 亲手削一层、血量池的疯魔护甲护盾吃一层——身体完好；裸露的头部死于猎魔枪；既不疯魔也不是小丑的目标什么都不
     * 承受。血量模式关闭时猎魔枪直接击杀疯魔目标。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDemonHunterPistolHitsAFrenziedTargetForTen(TestContext context) {
        Round round = new Round(context, "demon_hunter", ModItems.DEMON_HUNTER_PISTOL);
        try {
            round.begin(true, Noellesroles.DEMON_HUNTER, WatheRoles.CIVILIAN);
            round.join(round.victim);
            round.shooter.getMainHandStack().set(ModItems.BULLETS, 2);
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(round.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 0;

            round.victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            aim(round.shooter, round.feet, CHEST_UP);
            round.shootPistol();
            checkPool(round.body, "a pistol shot at a frenzied chest behind a vest", VEST_PISTOL_SHOT);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "a wound kills nobody");
            check(round.shooter.getMainHandStack().getOrDefault(ModItems.BULLETS, 0) == 2,
                    "a hit on a frenzied target gives its bullet back");

            round.victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            round.body.restoreAll();
            psycho.armour = 2;
            aim(round.shooter, round.feet, HEAD_UP);
            round.shootPistol();
            check(psycho.getArmour() == 0, "one shot spends both psycho layers: " + psycho.getArmour());
            checkPool(round.body, "the psycho shield took the hit whole", WHOLE);

            round.shootPistol();
            check(round.game.isPlayerDead(round.victim.getUuid()), "the bare head dies of the pistol");
            round.checkBody(round.victim, Noellesroles.DEATH_REASON_DEMON_HUNTER);

            round.revive(round.victim);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            round.cool();
            round.shootPistol();
            checkPool(round.body, "a target neither frenzied nor a Jester takes nothing", WHOLE);
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "and lives");

            psycho.psychoTicks = 200;
            round.mode.setEnabled(false);
            round.shooter.getMainHandStack().set(ModItems.BULLETS, 2);
            round.cool();
            recordPoolAtKill();
            round.shootPistol();
            check(round.game.isPlayerDead(round.victim.getUuid()), "health mode off: the pistol kills outright");
            // The death restores the pool; the pool at the kill shows the shot never touched it.
            // 死亡会恢复血量池；击杀时的血量池表明这一枪从未动过它。
            Integer pool = POOL_AT_KILL.get(round.victim.getUuid());
            check(pool != null && pool == WHOLE_TOTAL, "health mode off: the kill found the pool whole: " + pool);
        } finally {
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(round.victim);
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            round.restore();
        }
        context.complete();
    }

    /**
     * One Niko burst round of the shooter aiming at the victim's point {@code up} high, fired as the server fires it
     * (its own pick along that look, then the round; the burst's scheduling and trait gates are left out).
     * 射手瞄准受害者 {@code up} 高处打出的一发 Niko 补射，按服务端的方式打出（沿该视线自行选靶，再结算这一发；连射的排程与
     * 词条门槛不在其中）。
     */
    private static void nikoRound(Round round, double up, AtomicReference<Runnable> pending) {
        pending.set(null);
        aim(round.shooter, round.feet, up);
        try {
            Method fire = VigilanteVeteranTraitService.class.getDeclaredMethod("fireNikoRound",
                    ServerPlayerEntity.class, AtomicReference.class);
            fire.setAccessible(true);
            fire.invoke(null, round.shooter, pending);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot fire a Niko round: " + failure);
        }
    }

    // ---- Harness (see KnifeBladeGameTest) / 测试支架（见 KnifeBladeGameTest） ----

    /**
     * A faked running round around a fresh shooter, who holds {@code gun} in the selected hotbar slot, and a fresh
     * victim. {@link #restore} puts back the round status, roles, profiles, deaths, traits and game modes of both
     * players, the psycho counter, the health-mode switch, the round clock, the PvP switch, the backfire chance, the
     * innocent-shot punishment and the bodies, cancels every task a shot queued and takes the victim out of the world.
     * 围绕一名新建射手（其选中的快捷栏格中持有 {@code gun}）与一名新建受害者伪造的进行中对局。{@link #restore} 会恢复对局状态、
     * 两名玩家的身份、档案、死亡记录、词条与游戏模式、狂暴计数、血量模式开关、对局时钟、PvP 开关、走火概率、误伤惩罚与尸体，
     * 取消一枪排入的所有任务，并把受害者移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity shooter;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final Vec3d feet;
        final Item gun;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private final float backfireBefore;
        private final GameWorldComponent.ShootInnocentPunishment punishmentBefore;
        private final List<Scheduler.ScheduledTask> queued = new ArrayList<>();
        private boolean joined;

        Round(TestContext context, String name, Item gun) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            backfireBefore = game.getBackfireChance();
            punishmentBefore = game.getShootInnocentPunishment();
            this.gun = gun;
            shooter = newPlayer(context, name + "_shooter");
            victim = newPlayer(context, name + "_victim");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            shooter.getInventory().selectedSlot = 0;
            shooter.getInventory().setStack(0, new ItemStack(gun));
            aim(shooter, feet, CHEST_UP);
            // See BodyDamageGameTest.Round. / 见 BodyDamageGameTest.Round。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode, Role shooterRole, Role victimRole) {
            mode.setEnabled(healthMode);
            game.addRole(shooter, shooterRole);
            game.addRole(victim, victimRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(shooter)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
        }

        /** Puts {@code player} into the world, where the receivers find it by id. / 把玩家放入世界，使接收器能按 id 找到它。 */
        void join(ServerPlayerEntity player) {
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player,
                    "the victim is in the world");
            joined = true;
        }

        /**
         * Puts {@code stack}, a stack of {@link #gun}, in the shooter's hand in place of the plain one.
         * 把 {@code stack}（{@link #gun} 的一个物品堆）放到射手手中，替换原先的普通物品堆。
         */
        void hold(ItemStack stack) {
            check(stack.isOf(gun), "the held stack is a stack of the round's gun");
            shooter.getInventory().setStack(0, stack);
        }

        /** The shooter's Wathe gun packet at the victim. / 射手对受害者发出的 Wathe 枪械数据包。 */
        void shoot() {
            new GunShootPayload.Receiver().receive(new GunShootPayload(victim.getId()), new Sender(shooter));
        }

        /** The shooter's Wathe gun packet at nobody (target id -1). / 射手对空发出的 Wathe 枪械数据包（目标 id 为 -1）。 */
        void miss() {
            new GunShootPayload.Receiver().receive(new GunShootPayload(-1), new Sender(shooter));
        }

        /** {@link #shoot}, returning the tasks it queued on Wathe's {@code Scheduler}. / 返回其排入的任务。 */
        List<Scheduler.ScheduledTask> shootQueuing() {
            List<Scheduler.ScheduledTask> before = List.copyOf(tasks());
            shoot();
            List<Scheduler.ScheduledTask> added = new ArrayList<>(tasks());
            added.removeAll(before);
            queued.addAll(added);
            return added;
        }

        /** The shooter's Demon Hunter pistol packet at the victim. / 射手对受害者发出的猎魔枪数据包。 */
        void shootPistol() {
            new DemonHunterShootC2SPacket.Receiver().receive(new DemonHunterShootC2SPacket(victim.getId()),
                    new Sender(shooter));
        }

        /** Takes the gun off its cooldown. / 让枪结束冷却。 */
        void cool() {
            shooter.getItemCooldownManager().remove(gun);
        }

        boolean spent() {
            return Boolean.TRUE.equals(shooter.getMainHandStack().get(WatheDataComponentTypes.USED));
        }

        void reload() {
            shooter.getMainHandStack().set(WatheDataComponentTypes.USED, false);
        }

        boolean holdsGun() {
            return shooter.getMainHandStack().isOf(gun);
        }

        /** Brings a dead player back into the round, whole and in place. / 让死亡的玩家回到对局，状态完整并回到原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            if (player.isSpectator()) {
                player.changeGameMode(GameMode.SURVIVAL);
            }
            if (player == victim) {
                player.setPosition(feet);
                player.setYaw(VICTIM_YAW);
                player.setHeadYaw(VICTIM_YAW);
                player.bodyYaw = VICTIM_YAW;
                player.setPitch(0.0F);
            } else if (!player.getMainHandStack().isOf(gun)) {
                player.getInventory().setStack(0, new ItemStack(gun));
            }
            BodyHealthComponent.KEY.get(player).restoreAll();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void checkBody(ServerPlayerEntity dead, Identifier reason) {
            List<PlayerBodyEntity> bodies = bodiesOf(dead);
            check(bodies.size() == 1, "the death leaves one body: " + bodies.size());
            check(reason.equals(bodies.get(0).getDeathReason()),
                    "the body's death reason: " + bodies.get(0).getDeathReason());
        }

        void restore() {
            stopPoolAtKill();
            queued.forEach(Scheduler.ScheduledTask::cancel);
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(shooter, victim)) {
                TraitPlayerComponent.KEY.get(player).clearActiveTraits(TraitRemovalReason.INTERNAL);
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                if (player.isSpectator()) {
                    player.changeGameMode(GameMode.SURVIVAL);
                }
            }
            if (joined) {
                victim.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            game.setBackfireChance(backfireBefore);
            game.setShootInnocentPunishment(punishmentBefore);
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /**
     * Starts recording {@link #POOL_AT_KILL} and {@link #ASKED} from a {@code KillPlayer.BEFORE} listener ahead of every
     * other, and the take-along from a {@code KillPlayer.AFTER} listener, both registered once; {@link Round#restore}
     * stops it. / 通过排在所有其他监听器之前的 {@code KillPlayer.BEFORE} 监听器开始记录 {@link #POOL_AT_KILL} 与
     * {@link #ASKED}，并通过 {@code KillPlayer.AFTER} 监听器执行连带击杀，两者都只注册一次；{@link Round#restore} 停止记录。
     */
    private static synchronized void recordPoolAtKill() {
        if (!poolListening) {
            poolListening = true;
            KillPlayer.BEFORE.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
            KillPlayer.BEFORE.register(FIRST, (victim, killer, reason) -> {
                if (poolRecording) {
                    POOL_AT_KILL.put(victim.getUuid(), BodyHealthComponent.KEY.get(victim).totalHealth());
                    ASKED.add(new Asked(victim.getUuid(), reason));
                }
                return null;
            });
            KillPlayer.AFTER.register((victim, killer, reason) -> {
                if (poolRecording && takeAlongWhen != null && victim == takeAlongWhen && takeAlong != null) {
                    ServerPlayerEntity along = takeAlong;
                    takeAlong = null;
                    takeAlongWhen = null;
                    GameFunctions.killPlayer(along, true, null, TAKEN_ALONG);
                }
            });
        }
        poolRecording = true;
        POOL_AT_KILL.clear();
        ASKED.clear();
    }

    private static synchronized void stopPoolAtKill() {
        poolRecording = false;
        POOL_AT_KILL.clear();
        ASKED.clear();
        takeAlong = null;
        takeAlongWhen = null;
    }

    @SuppressWarnings("unchecked")
    private static List<Scheduler.ScheduledTask> tasks() {
        try {
            Field tasks = Scheduler.class.getDeclaredField("TASKS");
            tasks.setAccessible(true);
            return (List<Scheduler.ScheduledTask>) tasks.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's scheduler: " + failure);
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
            return ServerPlayNetworking.getSender(player);
        }
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-gun-body-shot-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何东西；其父类使它成为玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    /**
     * Stands the player in the middle of the test structure, facing west, far enough in that the shooter in front of
     * it stands inside the structure too (a server ray, the forced shot's, meets the blocks around it).
     * 让玩家站在测试结构中部、面朝西，位置足够靠里，使其前方的射手同样位于结构之内（服务端射线——强制开枪的射线——会碰到结构
     * 周围的方块）。
     */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    /** See {@code KnifeBladeGameTest#aim}. / 见 {@code KnifeBladeGameTest#aim}。 */
    private static void aim(ServerPlayerEntity shooter, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - SHOT_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        shooter.setPosition(eyes.x, eyes.y - shooter.getStandingEyeHeight(), eyes.z);
        shooter.setYaw(SHOOTER_YAW);
        shooter.setHeadYaw(SHOOTER_YAW);
        // A positive pitch looks down. The previous rotation too (a living entity's yaw at a tick delta is its head
        // yaw): a server ray cast with tick delta 0, the forced shot's, reads it. / 正的俯仰角向下看。上一刻的朝向也一并
        // 设置（生物在某个 tick 插值处的偏航角是其头部偏航角）：以 tick 插值 0 投射的服务端射线（强制开枪）读取它。
        float pitch = pitchAt(targetUp);
        shooter.setPitch(pitch);
        shooter.prevYaw = SHOOTER_YAW;
        shooter.prevHeadYaw = SHOOTER_YAW;
        shooter.prevPitch = pitch;
        check(shooter.getEyePos().distanceTo(eyes) < 1.0e-6, "the shooter's eyes are where the test put them");
    }

    /** The pitch of {@link #aim} at a point {@code targetUp} high. / {@link #aim} 瞄准 {@code targetUp} 高处时的俯仰角。 */
    private static float pitchAt(double targetUp) {
        return (float) Math.toDegrees(Math.atan2(28 * PX - targetUp, SHOT_DISTANCE));
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            actual[part.ordinal()] = body.health(part);
        }
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) < 1.0e-3F, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
