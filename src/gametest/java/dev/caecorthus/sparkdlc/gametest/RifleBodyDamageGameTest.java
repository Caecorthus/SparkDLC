package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.entity.SphinxHaoFistEntity;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Item;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Rules;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Cooldowns;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4FireService;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Item;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.net.M1903A4FireC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardRules;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleFireService;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleState;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.net.FireUsecRifleC2SPacket;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoPlayerComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.gun.SphinxHaoGunRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;
import org.agmas.noellesroles.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * The server-ray guns on the body-health pool (health mode): the M1903A4 ({@code ammo_3006}, 15), the M16A4 (10 a
 * round, each round of a burst its own hit), the AXMC (.338 FMJ 20 piercing two layers, AP 25 piercing five, landed
 * inside its {@code UsecShieldPierce} scope) and the Sphinx Hao hand gun (8.5). Each is fired through its real entry
 * (the M1903A4's fire receiver, the M16A4's use and burst tick, the AXMC's fire receiver, the hand gun's use), at a
 * real victim in the world, in a faked running round: the part the ray strikes takes the gun's damage through the armour over it, a
 * lethal hit kills through the gun's own kill call with the same killer and the very death-reason object, a shield
 * takes a whole round, the AXMC pierces exactly its budget (FMJ two layers, AP five, one more on a Heavy Artillery
 * shot, the damage unchanged) and is stopped by the Democracy Shield (priced as an FMJ round) and the Otherworld
 * shield, a wound triggers neither the AXMC's innocent-shot punishment nor the Sphinx Hao's kill effects or its
 * "missed" line, and with health mode off every gun kills outright as before.
 *
 * <p>The harness is that of {@code ShieldHitGameTest}: real server players that never join (the victim is put into
 * the world, where the guns' targeting looks for it), one server task per test, and a {@code finally} that puts every
 * global back, the AXMC punishment's gun-pickup ban and sanity included. A Raven Form crow in the line of fire (its
 * owner killed outright, the pool untouched) is not staged here. The AXMC's punishment waits four ticks in Wathe's
 * scheduler; the test runs the tasks a shot scheduled at once instead of waiting, so that it stays one server
 * task.</p>
 *
 * 部位血量池上的服务端射线枪械（血量模式）：M1903A4（{@code ammo_3006}，15）、M16A4（每发 10，点射中每一发都是独立的一击）、
 * AXMC（.338 FMJ 20 击穿两层，AP 25 击穿五层，在其 {@code UsecShieldPierce} 作用域内落下）以及狮身豪“手”枪（8.5）。每一把都
 * 经由其真实入口开火（M1903A4 的开火接收器、M16A4 的使用与点射刻、AXMC 的开火接收器、手枪的使用），在伪造的进行中对局里射向世界中的
 * 真实受害者：
 * 射线击中的部位经其上的护甲承受该枪的伤害；致死的一击经由该枪自己的击杀调用击杀，凶手相同、死因就是那个对象本身；护盾整个接下
 * 一发；AXMC 恰好击穿其预算（FMJ 两层，AP 五层，重炮手射击再多一层，伤害不变），并被民主盾牌（按 FMJ 子弹定价）与里世界护盾
 * 挡下；造成伤势既不触发 AXMC 的误伤惩罚，也不触发狮身豪的击杀效果或其“打空”提示；血量模式关闭时每把枪都像以往一样直接击杀。
 *
 * <p>测试支架沿用 {@code ShieldHitGameTest}：从未加入的真实服务端玩家（受害者被放入世界，枪械的瞄准逻辑在那里找它）、每个
 * 测试一个服务器任务，并在 {@code finally} 中把所有全局状态恢复原状，包括 AXMC 惩罚造成的禁止拾枪与理智清零。弹道上的化鸦乌鸦
 * （其主人被直接击杀，血量池不受影响）不在此处布置。AXMC 的惩罚在 Wathe 的调度器里等待四刻；测试不等待，而是立即执行一发射击
 * 所安排的任务，使其仍是一个服务器任务。</p>
 */
public final class RifleBodyDamageGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim the shooter's eyes are. / 射手的眼睛位于受害者前方的距离。 */
    private static final double SHOT_DISTANCE = 3.0;
    /** The victim faces west (-X), towards the shooter. / 受害者面朝西（-X），朝向射手。 */
    private static final float VICTIM_YAW = 90.0F;
    /** The shooter looks east (+X), level. / 射手水平朝东（+X）看。 */
    private static final float SHOOTER_YAW = -90.0F;
    /** A shooter looking away from the victim: west (-X) and downwards. / 背离受害者的射手朝向：朝西（-X）并朝下。 */
    private static final float AWAY_YAW = 90.0F;
    private static final float AWAY_PITCH = 30.0F;
    /** Heights above the victim's soles and sideways offsets at which a level shot meets a part. / 水平射击命中各部位时距受害者脚底的高度与侧向偏移。 */
    private static final double HEAD_UP = 28 * PX;
    private static final double CHEST_UP = 20 * PX;
    private static final double LEG_UP = 6 * PX;
    private static final double LEG_SIDE = 2 * PX;
    /** Stamina ticks the Democracy Shield holder starts with. / 民主盾牌持有者起始的体力刻数。 */
    private static final float STAMINA = 200.0F;
    /** The Sphinx Hao's "hit the ghost behind the enemy" line. / 狮身豪“击中了敌人身后的恶灵”的提示。 */
    private static final String MISS_KEY = "message.sparkdlc.sphinx_hao_hand_gun.miss";
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    /** One committed death, as Wathe reported it. / Wathe 报告的一次已落定的死亡。 */
    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    /** Where a level shot meets the victim. / 水平射击与受害者相遇之处。 */
    private record Aim(double up, double side) {
    }

    private static final Aim HEAD = new Aim(HEAD_UP, 0.0);
    private static final Aim CHEST = new Aim(CHEST_UP, 0.0);
    private static final Aim LEG = new Aim(LEG_UP, LEG_SIDE);

    // ---- M1903A4 ----

    /**
     * The M1903A4: a round at the leg takes 15 off that leg through nothing (it is left at zero and the rest
     * overflows), the victim lives and no kill runs; a round at the head kills, once, with the shooter as killer and
     * Wathe's gun reason object; the round and its cooldown are spent either way.
     * M1903A4：射向腿部的一发让该腿承受 15（腿归零，其余溢出），受害者存活，不执行击杀；射向头部的一发击杀一次，凶手为射手，
     * 死因为 Wathe 枪击死因对象本身；两种情况都会消耗子弹与冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theM1903A4WoundsWhereItStrikesAndKillsWithTheGunReason(TestContext context) {
        Round round = new Round(context, "m1903a4");
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            ItemStack rifle = holdM1903A4(shooter);

            BodyPart leg = round.aimAt(LEG);
            check(leg == BodyPart.LEFT_LEG || leg == BodyPart.RIGHT_LEG, "a low shot strikes a leg: " + leg);
            int[] expected = expected(victim, leg, M1903A4Rules.SHOT_DAMAGE);
            fireM1903A4(shooter, rifle);
            round.checkPool("an M1903A4 round in the leg", expected);
            check(round.body.health(leg) == 0 && GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(),
                    "the leg is gone, the victim lives and nobody was killed");
            check(shooter.getItemCooldownManager().isCoolingDown(rifle.getItem()), "the shot wrote its cooldown");

            round.body.restoreAll();
            check(round.aimAt(HEAD) == BodyPart.HEAD, "a shot at eye height strikes the head");
            fireM1903A4(shooter, rifle);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The M1903A4's two buttons (owner 2026-12-05): holding use only raises the rifle to its scope, through vanilla's
     * real item-use path, with an empty rifle and while its cooldown runs, and raising and lowering spend no round and
     * write no cooldown; the fire payload is the only thing that fires. It needs the rifle in the main hand (not the
     * off hand, not merely carried), a round and no running cooldown, from the hip as well; an accepted payload spends
     * exactly one round and writes the shot cooldown, and a second one during that cooldown spends nothing.
     * M1903A4 的两个按键（所有者 2026-12-05）：按住使用键只会把步枪举到瞄准镜前，走原版真实的物品使用路径，空枪与冷却期间同样
     * 可以举起，举起与放下既不耗弹也不写入冷却；只有开火数据包才会开火。它要求步枪在主手（不是副手，也不是仅仅带在身上）、
     * 已装弹且没有冷却在运行，腰射同样可以；被接受的数据包恰好消耗一发并写入开火冷却，冷却期间的第二个数据包不消耗任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theM1903A4RaisesForFreeAndOnlyItsFirePayloadFires(TestContext context) {
        Round round = new Round(context, "m1903a4_raise");
        try {
            round.begin(false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            round.aimAt(LEG);

            // An empty rifle raises, and a fire payload for it does nothing at all.
            // 空枪可以举起，针对它的开火数据包什么也不做。
            ItemStack empty = new ItemStack(SparkDlcItems.m1903a4());
            hold(shooter, empty);
            raiseM1903A4(shooter, empty, "an empty M1903A4");
            sendM1903A4Fire(shooter);
            check(!shooter.getItemCooldownManager().isCoolingDown(empty.getItem()) && round.kills().isEmpty()
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "an empty rifle fires nothing and stays cool");
            check(shooter.isUsingItem(), "a refused shot leaves the scope raised");
            shooter.stopUsingItem();
            check(!shooter.isUsingItem() && !shooter.getItemCooldownManager().isCoolingDown(empty.getItem()),
                    "lowering an empty rifle writes no cooldown");

            // A loaded rifle on its reload cooldown raises too; a fire payload during the cooldown spends nothing.
            // 处于装填冷却中的已装弹步枪同样可以举起；冷却期间的开火数据包不消耗任何东西。
            ItemStack rifle = holdM1903A4(shooter);
            check(shooter.getItemCooldownManager().isCoolingDown(rifle.getItem()),
                    "loading wrote the reload cooldown");
            raiseM1903A4(shooter, rifle, "an M1903A4 on its cooldown");
            sendM1903A4Fire(shooter);
            shooter.stopUsingItem();
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS && round.kills().isEmpty()
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "a payload during the cooldown spends nothing");

            // Raising and lowering a ready rifle spends no round and writes no cooldown.
            // 举起再放下一把可以开火的步枪，既不耗弹也不写入冷却。
            shooter.getItemCooldownManager().remove(rifle.getItem());
            raiseM1903A4(shooter, rifle, "a ready M1903A4");
            shooter.stopUsingItem();
            check(!shooter.isUsingItem() && M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS
                    && !shooter.getItemCooldownManager().isCoolingDown(rifle.getItem()) && round.kills().isEmpty()
                    && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "raising and lowering spends no round and writes no cooldown");

            // In the off hand the rifle neither raises nor fires. / 在副手时步枪既不能举起也不能开火。
            shooter.getInventory().setStack(0, ItemStack.EMPTY);
            shooter.setStackInHand(Hand.OFF_HAND, rifle);
            shooter.interactionManager.interactItem(shooter, shooter.getServerWorld(), rifle, Hand.OFF_HAND);
            check(!shooter.isUsingItem(), "an off-hand M1903A4 does not raise");
            sendM1903A4Fire(shooter);
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS
                    && !shooter.getItemCooldownManager().isCoolingDown(rifle.getItem()) && round.kills().isEmpty(),
                    "a payload with the rifle in the off hand spends nothing");

            // Merely carried (another hotbar slot), it does not fire either.
            // 仅仅带在身上（另一个快捷栏格）同样不能开火。
            shooter.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
            shooter.getInventory().setStack(5, rifle);
            sendM1903A4Fire(shooter);
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS
                    && !shooter.getItemCooldownManager().isCoolingDown(rifle.getItem()) && round.kills().isEmpty(),
                    "a payload with the rifle not held spends nothing");
            shooter.getInventory().setStack(5, ItemStack.EMPTY);

            // From the hip, in the main hand: exactly one round, the shot cooldown, the hit.
            // 主手腰射：恰好一发、开火冷却、命中。
            hold(shooter, rifle);
            check(!shooter.isUsingItem(), "the rifle is not raised");
            sendM1903A4Fire(shooter);
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS - 1, "one round is spent");
            check(M1903A4Cooldowns.remainingTicks(shooter) > M1903A4Rules.RELOAD_COOLDOWN_TICKS
                    && shooter.getItemCooldownManager().isCoolingDown(rifle.getItem()),
                    "the shot wrote its cooldown: " + M1903A4Cooldowns.remainingTicks(shooter));
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            round.revive(victim);

            // A second payload during the shot cooldown spends nothing.
            // 开火冷却期间的第二个数据包不消耗任何东西。
            sendM1903A4Fire(shooter);
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS - 1 && round.kills().isEmpty()
                    && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a second payload during the cooldown spends nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The shot's direction: a fire payload's aim is applied to the shooter's server rotation first (yaw wrapped, head
     * yaw too), so a shooter the server still sees looking away hits what its crosshair was on; a payload without
     * aim (NaN) fires along the server rotation as it is; and a refused payload does not turn the shooter.
     * 射击方向：开火数据包的朝向会先应用到射手的服务端朝向（偏航取模，头部偏航同样设置），因此服务端仍看到其望向别处的射手会命中
     * 准星所指之处；不带朝向（NaN）的数据包沿服务端当前朝向开火；被拒绝的数据包不会转动射手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theM1903A4FiresAlongItsPayloadsAimAndElseAlongTheServerRotation(TestContext context) {
        Round round = new Round(context, "m1903a4_aim");
        try {
            round.begin(false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            ItemStack rifle = holdM1903A4(shooter);
            M1903A4FireC2SPayload noAim = new M1903A4FireC2SPayload(Float.NaN, Float.NaN);
            check(!noAim.hasAim(), "a NaN payload carries no aim");
            round.aimAt(CHEST);

            // Looking away, a payload aimed at the victim during the cooldown is refused and turns nobody.
            // 望向别处时，冷却期间瞄准受害者的数据包被拒绝，也不会转动任何人。
            lookAway(shooter);
            M1903A4FireService.fire(shooter, new M1903A4FireC2SPayload(SHOOTER_YAW, 0.0F));
            near(shooter.getYaw(), AWAY_YAW, "a refused payload leaves the yaw");
            near(shooter.getPitch(), AWAY_PITCH, "a refused payload leaves the pitch");
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS, "the refused payload spent nothing");

            // Without aim the round leaves along the server rotation: away from the victim, a miss that is still spent.
            // 不带朝向时子弹沿服务端朝向射出：背离受害者，未命中，但仍然消耗。
            shooter.getItemCooldownManager().remove(rifle.getItem());
            M1903A4FireService.fire(shooter, noAim);
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS - 1,
                    "the round without aim is spent");
            near(shooter.getYaw(), AWAY_YAW, "a payload without aim leaves the yaw");
            near(shooter.getPitch(), AWAY_PITCH, "a payload without aim leaves the pitch");
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a round fired away from the victim hits nobody");

            // With aim, the same shooter hits the victim; the yaw arrives unwrapped and is wrapped.
            // 带朝向时，同一名射手命中受害者；偏航未取模地到达并被取模。
            shooter.getItemCooldownManager().remove(rifle.getItem());
            M1903A4FireService.fire(shooter, new M1903A4FireC2SPayload(SHOOTER_YAW + 720.0F, 0.0F));
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS - 2, "the aimed round is spent");
            near(shooter.getYaw(), SHOOTER_YAW, "the payload's yaw is the shooter's yaw");
            near(shooter.getHeadYaw(), SHOOTER_YAW, "the payload's yaw is the shooter's head yaw");
            near(shooter.getPitch(), 0.0F, "the payload's pitch is the shooter's pitch");
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            round.revive(victim);

            // Without aim and looking at the victim, the server rotation is the shot.
            // 不带朝向且望向受害者时，服务端朝向就是射击方向。
            round.aimAt(CHEST);
            shooter.getItemCooldownManager().remove(rifle.getItem());
            M1903A4FireService.fire(shooter, noAim);
            check(M1903A4Item.getLoadedRounds(rifle) == M1903A4Item.MAX_ROUNDS - 3, "the third round is spent");
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- M16A4 ----

    /**
     * The M16A4's burst is three hits of 10, one per round, each through the vest on the chest (reduced, the vest
     * worn a little more each time): the first two wound, the third kills with the gun reason. A burst into the
     * Guardian Angel's shield: the shield takes the first round whole, and the second round lands.
     * M16A4 的点射是三次 10 点的受击，每发一次，每次都经过胸部的防弹衣（被削弱，防弹衣每次多损耗一些）：前两发造成伤势，第三发以
     * 枪击死因击杀。射向守护天使护盾的点射：护盾整个接下第一发，第二发落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theM16A4BurstIsThreeHitsEachAskingTheShields(TestContext context) {
        Round round = new Round(context, "m16a4");
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            ItemStack rifle = holdM16A4(shooter);
            check(round.aimAt(CHEST) == BodyPart.CHEST, "a shot at chest height strikes the chest");

            int wear = 0;
            for (int shot = 1; shot <= 2; shot++) {
                float[] passThrough = BodyDamageService.armorPassThrough(victim, M16A4Rules.ROUND_DAMAGE);
                check(passThrough != null && passThrough[BodyPart.CHEST.ordinal()] < 1.0F, "the vest covers the chest");
                int[] expected = expected(victim, BodyPart.CHEST, M16A4Rules.ROUND_DAMAGE);
                check(!BodyDamageRules.isLethal(expected), "round " + shot + " leaves the chest standing: "
                        + Arrays.toString(expected));
                if (shot == 1) {
                    pullM16A4Trigger(shooter, rifle);
                } else {
                    nextM16A4Round(shooter, rifle);
                }
                round.checkPool("round " + shot + " of the burst, through the vest", expected);
                check(vest.getDamage() > wear && GameFunctions.isPlayerPlayingAndAlive(victim)
                        && round.kills().isEmpty(), "round " + shot + " wears the vest and the victim lives");
                wear = vest.getDamage();
            }
            check(BodyDamageRules.isLethal(expected(victim, BodyPart.CHEST, M16A4Rules.ROUND_DAMAGE)),
                    "the third round is lethal");
            nextM16A4Round(shooter, rifle);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            check(M16A4Item.getAmmo(rifle) == M16A4Rules.MAGAZINE_SIZE - 3 && M16A4Item.getBurst(rifle) == 0,
                    "the burst spent three rounds: " + M16A4Item.getAmmo(rifle));

            // The death took the worn vest; a fresh one keeps the next round a wound. / 死亡带走了穿着的防弹衣；换上新的一件，
            // 让下一发仍只是伤势。
            round.revive(victim);
            victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            pullM16A4Trigger(shooter, rifle);
            round.checkPool("the Guardian Angel's shield takes the first round whole", WHOLE);
            check(!victim.hasStatusEffect(GuardianAngelEffects.guardianShield()) && round.kills().isEmpty(),
                    "the shield is spent");
            int[] expected = expected(victim, BodyPart.CHEST, M16A4Rules.ROUND_DAMAGE);
            check(!BodyDamageRules.isLethal(expected), "the next round is a wound: " + Arrays.toString(expected));
            nextM16A4Round(shooter, rifle);
            round.checkPool("the next round lands", expected);
            check(round.body.health(BodyPart.CHEST) < 85, "the chest took it");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- AXMC ----

    /**
     * The AXMC between two innocents: an FMJ round in the leg wounds by 20 and costs the shooter nothing; FMJ goes
     * through two whiskey levels and lands, and is absorbed by the third; the Democracy Shield stops it whole for the
     * FMJ price and the Otherworld shield stops an AP round with one layer; none of these punishes the shooter. An AP
     * round in the head kills with the gun reason, and only then is the shooter punished (the rifle confiscated, the
     * shooter killed for shooting an innocent).
     * 两名好人之间的 AXMC：FMJ 射中腿部造成 20 点伤势，射手不付任何代价；FMJ 击穿两级威士忌后落下，第三级则把它吸收；民主盾牌以
     * FMJ 的价格整个挡下它，里世界护盾以一层挡下 AP；这些都不惩罚射手。AP 射中头部以枪击死因击杀，只有这时射手才受罚（步枪被没收，
     * 射手因误杀好人而死）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAxmcPiercesItsBudgetAndPunishesOnlyADeath(TestContext context) {
        Round round = new Round(context, "axmc");
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            ItemStack rifle = new ItemStack(SparkDlcItems.usecRifle());
            hold(shooter, rifle);

            BodyPart leg = round.aimAt(LEG);
            int[] expected = expected(victim, leg, UsecRules.FMJ_BODY_DAMAGE);
            List<Scheduler.ScheduledTask> before = fireAxmc(shooter, rifle, UsecAmmoType.FMJ);
            round.checkPool("an FMJ round in the leg", expected);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "the victim lives");
            round.checkNotPunished(rifle, before, "a wound");

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            expected = expected(victim, leg, UsecRules.FMJ_BODY_DAMAGE);
            before = fireAxmc(shooter, rifle, UsecAmmoType.FMJ);
            round.checkPool("FMJ through two whiskey levels", expected);
            check(!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD), "both whiskey levels are spent");
            round.checkNotPunished(rifle, before, "a wound through two layers");

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 2));
            before = fireAxmc(shooter, rifle, UsecAmmoType.FMJ);
            round.checkPool("the third whiskey level absorbs FMJ", WHOLE);
            check(!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD), "all three whiskey levels are spent");
            round.checkNotPunished(rifle, before, "an absorbed round");

            raiseShield(victim);
            before = fireAxmc(shooter, rifle, UsecAmmoType.FMJ);
            round.checkPool("the Democracy Shield stops FMJ whole", WHOLE);
            near(PlayerStaminaComponent.KEY.get(victim).getSprintingTicks(),
                    STAMINA - BodyguardRules.staminaCostTicks(BodyguardRules.SHIELD_AXMC_FMJ_POINTS),
                    "the Democracy Shield charges the FMJ price");
            lowerShield(victim);
            round.checkNotPunished(rifle, before, "a blocked round");

            SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(victim);
            specter.clear();
            check(specter.activate(2), "the Otherworld window opens");
            before = fireAxmc(shooter, rifle, UsecAmmoType.AP);
            round.checkPool("the Otherworld shield stops AP", WHOLE);
            check(specter.getShieldLayers() == 1, "with one layer: " + specter.getShieldLayers());
            specter.clear();
            round.checkNotPunished(rifle, before, "an Otherworld block");

            check(round.aimAt(HEAD) == BodyPart.HEAD, "a shot at eye height strikes the head");
            before = fireAxmc(shooter, rifle, UsecAmmoType.AP);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            runScheduledSince(before);
            check(!shooter.getInventory().contains(stack -> stack.isOf(SparkDlcItems.usecRifle())),
                    "a death confiscates the rifle");
            check(KILLS.size() == 1 && KILLS.get(0).victim() == shooter
                            && KILLS.get(0).reason() == GameConstants.DeathReasons.SHOT_INNOCENT,
                    "and kills the shooter for shooting an innocent: " + KILLS);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The AXMC's budget at its edges: AP goes through five whiskey levels and lands its 25, and a sixth level absorbs
     * it; a USEC holding Heavy Artillery within the trait's reach pierces one layer more with FMJ (through three
     * levels, landing the same 20, and a fourth level absorbs it). None of these punishes the shooter.
     * AXMC 预算的边界：AP 击穿五级威士忌并落下其 25 点，第六级则把它吸收；在词条范围内持有重炮手的 USEC 用 FMJ 多击穿一层
     * （击穿三级，落下同样的 20 点；第四级则把它吸收）。这些都不惩罚射手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAxmcPiercesFiveWithApAndOneMoreWithHeavyArtillery(TestContext context) {
        Round round = new Round(context, "axmc_budget");
        try {
            round.begin(true, SparkDlcRoles.usec(), WatheRoles.CIVILIAN);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            ItemStack rifle = new ItemStack(SparkDlcItems.usecRifle());
            hold(shooter, rifle);
            BodyPart leg = round.aimAt(LEG);
            check(!SparkTraitsApi.isHeavyArtilleryGunShot(shooter, victim), "no Heavy Artillery yet");

            whiskey(victim, UsecAmmoType.AP.shieldPierce());
            int[] expected = expected(victim, leg, UsecRules.AP_BODY_DAMAGE);
            check(!BodyDamageRules.isLethal(expected), "an AP round in the leg is a wound: " + Arrays.toString(expected));
            List<Scheduler.ScheduledTask> before = fireAxmc(shooter, rifle, UsecAmmoType.AP);
            round.checkPool("AP through five whiskey levels", expected);
            check(!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD) && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "all five whiskey levels are spent and the victim lives");
            round.checkNotPunished(rifle, before, "a wound through five layers");

            round.body.restoreAll();
            whiskey(victim, UsecAmmoType.AP.shieldPierce() + 1);
            before = fireAxmc(shooter, rifle, UsecAmmoType.AP);
            round.checkPool("the sixth whiskey level absorbs AP", WHOLE);
            check(!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD), "all six whiskey levels are spent");
            round.checkNotPunished(rifle, before, "an AP round absorbed by the sixth layer");

            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(shooter);
            traits.setActiveTraits(List.of(PoliceTraits.HEAVY_ARTILLERY), TraitAssignmentReason.INTERNAL);
            check(SparkTraitsApi.isHeavyArtilleryGunShot(shooter, victim),
                    "the USEC's shot within reach is a Heavy Artillery shot");
            int heavy = UsecAmmoType.FMJ.shieldPierce() + UsecRules.HEAVY_ARTILLERY_SHIELD_PIERCE_BONUS;
            whiskey(victim, heavy);
            expected = expected(victim, leg, UsecRules.FMJ_BODY_DAMAGE);
            before = fireAxmc(shooter, rifle, UsecAmmoType.FMJ);
            round.checkPool("Heavy Artillery FMJ through three whiskey levels, still 20", expected);
            check(!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD) && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "all three whiskey levels are spent and the victim lives");
            round.checkNotPunished(rifle, before, "a Heavy Artillery wound through three layers");

            round.body.restoreAll();
            whiskey(victim, heavy + 1);
            before = fireAxmc(shooter, rifle, UsecAmmoType.FMJ);
            round.checkPool("the fourth whiskey level absorbs Heavy Artillery FMJ", WHOLE);
            check(!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD), "all four whiskey levels are spent");
            round.checkNotPunished(rifle, before, "a Heavy Artillery round absorbed by the fourth layer");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Gives {@code victim} exactly {@code levels} whiskey shield levels. / 给 {@code victim} 恰好 {@code levels} 级威士忌护盾。 */
    private static void whiskey(ServerPlayerEntity victim, int levels) {
        victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, levels - 1));
    }

    // ---- The Saint / 圣徒 ----

    /**
     * The Saint's gun never kills and every hit of it roots the victim and makes them glow (owner 2026-11-28), with
     * any gun: a Saint's M1903A4, M16A4 and AXMC round at the leg (a wound on the pool) stays off the pool, as her
     * revolver does: the body is left whole, nobody dies, and the victim is rooted and glows.
     * 圣徒的枪永不杀人，每次命中都让受害者被禁锢并发光（所有者 2026-11-28），与枪械无关：圣徒射向腿部的 M1903A4、M16A4 与
     * AXMC 一发（在血量池上会是伤势）与她的左轮一样不进入血量池：身体保持完好，无人死亡，受害者被禁锢并发光。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSaintsRifleRoundRootsAndStaysOffThePool(TestContext context) {
        Round round = new Round(context, "saint");
        try {
            round.begin(true, SparkDlcRoles.saint(), WatheRoles.CIVILIAN);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            BodyPart leg = round.aimAt(LEG);
            check(!BodyDamageRules.isLethal(expected(victim, leg, UsecRules.FMJ_BODY_DAMAGE)),
                    "a round at the leg would only wound on the pool");

            fireM1903A4(shooter, holdM1903A4(shooter));
            checkSaintsHit(round, "the M1903A4");

            pullM16A4Trigger(shooter, holdM16A4(shooter));
            checkSaintsHit(round, "the M16A4");
            shooter.clearActiveItem();

            ItemStack axmc = new ItemStack(SparkDlcItems.usecRifle());
            hold(shooter, axmc);
            List<Scheduler.ScheduledTask> before = fireAxmc(shooter, axmc, UsecAmmoType.FMJ);
            checkSaintsHit(round, "the AXMC");
            runScheduledSince(before);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A Saint's round left the pool whole and killed nobody, and rooted the victim and made them glow; then clears
     * both for the next round. / 圣徒的一发让血量池保持完好、没有杀死任何人，并禁锢受害者、使其发光；随后清除这两者，留给下一发。
     */
    private static void checkSaintsHit(Round round, String gun) {
        ServerPlayerEntity victim = round.victim;
        round.checkPool("a Saint's round from " + gun + " leaves the pool whole", WHOLE);
        check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(),
                "a Saint's round from " + gun + " kills nobody: " + round.kills());
        HunterPlayerComponent hunter = HunterPlayerComponent.KEY.get(victim);
        check(hunter.isRooted(), "a Saint's round from " + gun + " roots the victim");
        check(victim.hasStatusEffect(StatusEffects.GLOWING), "a Saint's round from " + gun + " makes the victim glow");
        hunter.reset();
        victim.removeStatusEffect(StatusEffects.GLOWING);
    }

    // ---- Sphinx Hao ----

    /**
     * The Sphinx Hao hand gun: a fist in the leg wounds by 8.5 and gives the NO_KILL effects without the "missed"
     * line; a fist the Guardian Angel's shield absorbs is a NO_KILL with the line; a fist in the chest kills with the
     * fist's own reason object and gives the KILL effects.
     * 狮身豪“手”枪：拳头打中腿部造成 8.5 的伤势，给予未击杀效果但没有“打空”提示；被守护天使护盾吸收的拳头算未击杀并带提示；
     * 打中胸部的拳头以拳头自己的死因对象击杀，给予击杀效果。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSphinxHaoFistWoundsWithoutTheMissedLine(TestContext context) {
        Round round = new Round(context, "sphinx");
        try {
            round.begin(true, SparkDlcRoles.sphinxHao(), WatheRoles.CIVILIAN);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            SphinxHaoPlayerComponent hao = SphinxHaoPlayerComponent.KEY.get(shooter);
            ItemStack gun = new ItemStack(SparkDlcItems.sphinxHaoHandGun());
            hold(shooter, gun);

            BodyPart leg = round.aimAt(LEG);
            int[] expected = expected(victim, leg, SphinxHaoGunRules.FIST_DAMAGE);
            int haoBefore = hao.hao();
            fireFist(round, gun);
            round.checkPool("a fist in the leg", expected);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "the victim lives");
            StatusEffectInstance speed = shooter.getStatusEffect(StatusEffects.SPEED);
            check(hao.hao() == haoBefore + SphinxHaoRules.MISS_HAO && speed != null
                            && speed.getAmplifier() == SphinxHaoRules.MISS_SPEED_AMPLIFIER
                            && !shooter.hasStatusEffect(StatusEffects.GLOWING),
                    "a wound gives the NO_KILL effects: hao " + hao.hao() + ", speed " + speed);
            check(!round.shooterHeard(MISS_KEY), "a visible wound is no miss");

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            haoBefore = hao.hao();
            fireFist(round, gun);
            round.checkPool("the Guardian Angel's shield takes the fist", WHOLE);
            check(hao.hao() == haoBefore + SphinxHaoRules.MISS_HAO && round.shooterHeard(MISS_KEY),
                    "an absorbed fist is a NO_KILL, line included");

            check(round.aimAt(CHEST) == BodyPart.CHEST, "a shot at chest height strikes the chest");
            haoBefore = hao.hao();
            fireFist(round, gun);
            round.checkKilled(victim, shooter, SparkDlcDeathReasons.SPHINX_HAO_FIST);
            speed = shooter.getStatusEffect(StatusEffects.SPEED);
            check(hao.hao() == haoBefore && shooter.hasStatusEffect(StatusEffects.GLOWING) && speed != null
                            && speed.getAmplifier() == SphinxHaoRules.KILL_SPEED_AMPLIFIER && !round.shooterHeard(MISS_KEY),
                    "a kill gives the KILL effects: hao " + hao.hao() + ", speed " + speed);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Health mode off / 血量模式关闭 ----

    /**
     * With health mode off every one of the four guns kills a leg shot outright, through its own kill call, with the
     * pool untouched, and the AXMC punishes its innocent shot as before.
     * 血量模式关闭时，四把枪中的每一把都直接击杀射向腿部的一发，经由其自己的击杀调用，血量池不受影响；AXMC 一如既往地惩罚误伤
     * 好人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffEveryRifleKillsOutright(TestContext context) {
        Round round = new Round(context, "off");
        try {
            round.begin(false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            ServerPlayerEntity shooter = round.shooter;
            ServerPlayerEntity victim = round.victim;
            check(!BodyDamageService.applies(victim), "health mode is off");
            round.aimAt(LEG);

            ItemStack sniper = holdM1903A4(shooter);
            fireM1903A4(shooter, sniper);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            round.checkPool("the M1903A4 kill leaves the pool alone", WHOLE);
            round.revive(victim);

            ItemStack m16a4 = holdM16A4(shooter);
            pullM16A4Trigger(shooter, m16a4);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            round.checkPool("the M16A4 kill leaves the pool alone", WHOLE);
            shooter.clearActiveItem();
            round.revive(victim);

            ItemStack axmc = new ItemStack(SparkDlcItems.usecRifle());
            hold(shooter, axmc);
            List<Scheduler.ScheduledTask> before = fireAxmc(shooter, axmc, UsecAmmoType.FMJ);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            round.checkPool("the AXMC kill leaves the pool alone", WHOLE);
            runScheduledSince(before);
            check(KILLS.size() == 1 && KILLS.get(0).victim() == shooter
                    && KILLS.get(0).reason() == GameConstants.DeathReasons.SHOT_INNOCENT, "the shooter is punished");
            KILLS.clear();
            round.revive(shooter);
            round.revive(victim);

            round.game.addRole(shooter, SparkDlcRoles.sphinxHao());
            ItemStack gun = new ItemStack(SparkDlcItems.sphinxHaoHandGun());
            hold(shooter, gun);
            fireFist(round, gun);
            round.checkKilled(victim, shooter, SparkDlcDeathReasons.SPHINX_HAO_FIST);
            round.checkPool("the fist's kill leaves the pool alone", WHOLE);
            check(shooter.hasStatusEffect(StatusEffects.GLOWING), "the fist's kill gives the KILL effects");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The guns / 枪械 ----

    /** The M1903A4 in the shooter's main hand, all five rounds loaded. / 射手主手中装满五发的 M1903A4。 */
    private static ItemStack holdM1903A4(ServerPlayerEntity shooter) {
        ItemStack rifle = new ItemStack(SparkDlcItems.m1903a4());
        hold(shooter, rifle);
        for (int round = 0; round < M1903A4Item.MAX_ROUNDS; round++) {
            check(M1903A4Item.tryReload(shooter, rifle, new ItemStack(SparkDlcItems.ammo3006())), "a round loads");
        }
        return rifle;
    }

    /**
     * Fires the M1903A4 through its fire receiver, with the shooter's own aim, once the reload or shot cooldown is
     * cleared. / 清除装填或开火冷却后，以射手自己的朝向经由开火接收器让 M1903A4 开火。
     */
    private static void fireM1903A4(ServerPlayerEntity shooter, ItemStack rifle) {
        shooter.getItemCooldownManager().remove(rifle.getItem());
        int loaded = M1903A4Item.getLoadedRounds(rifle);
        sendM1903A4Fire(shooter);
        check(M1903A4Item.getLoadedRounds(rifle) == loaded - 1, "the M1903A4 fired");
    }

    /**
     * One M1903A4 fire payload with the shooter's own aim, as its client sends on the attack key; whether it fires is
     * the receiver's decision. / 一个带射手自身朝向的 M1903A4 开火数据包，即其客户端在攻击键上发送的内容；是否开火由接收器决定。
     */
    private static void sendM1903A4Fire(ServerPlayerEntity shooter) {
        M1903A4FireService.fire(shooter, new M1903A4FireC2SPayload(shooter.getYaw(), shooter.getPitch()));
    }

    /**
     * Raises the main-hand M1903A4 through vanilla's item-use path (where the cooldown check the rifle is exempt from
     * lives) and checks that it is up. / 经由原版物品使用路径（步枪被豁免的冷却检查就在其中）举起主手的 M1903A4，并检查它已举起。
     */
    private static void raiseM1903A4(ServerPlayerEntity shooter, ItemStack rifle, String what) {
        ActionResult result = shooter.interactionManager.interactItem(shooter, shooter.getServerWorld(), rifle,
                Hand.MAIN_HAND);
        check(result.isAccepted() && shooter.isUsingItem() && shooter.getActiveItem() == rifle,
                what + " raises to its scope: " + result);
    }

    /** Turns the shooter west and downwards, away from the victim. / 让射手转向西并朝下，背离受害者。 */
    private static void lookAway(ServerPlayerEntity shooter) {
        shooter.setYaw(AWAY_YAW);
        shooter.setHeadYaw(AWAY_YAW);
        shooter.setPitch(AWAY_PITCH);
    }

    /** The M16A4 in the shooter's main hand, with a full magazine. / 射手主手中弹匣满的 M16A4。 */
    private static ItemStack holdM16A4(ServerPlayerEntity shooter) {
        ItemStack rifle = new ItemStack(SparkDlcItems.m16a4());
        M16A4Item.setAmmo(rifle, M16A4Rules.MAGAZINE_SIZE);
        M16A4Item.setBurst(rifle, 0);
        hold(shooter, rifle);
        return rifle;
    }

    /** A trigger pull: the burst opens and its first round leaves at once. / 一次扣扳机：点射开始，第一发立即出膛。 */
    private static void pullM16A4Trigger(ServerPlayerEntity shooter, ItemStack rifle) {
        roundDueNow(shooter);
        int ammo = M16A4Item.getAmmo(rifle);
        rifle.getItem().use(shooter.getServerWorld(), shooter, Hand.MAIN_HAND);
        check(M16A4Item.getAmmo(rifle) == ammo - 1, "the trigger pull fired a round");
    }

    /**
     * The next round of the burst, through the use tick that fires it, its deadline brought forward to now so that
     * the test needs no second server tick. / 点射的下一发，经由让它出膛的使用刻；其截止时刻提前到此刻，使测试无需第二个服务器刻。
     */
    private static void nextM16A4Round(ServerPlayerEntity shooter, ItemStack rifle) {
        roundDueNow(shooter);
        int ammo = M16A4Item.getAmmo(rifle);
        rifle.getItem().usageTick(shooter.getServerWorld(), shooter, rifle, 0);
        check(M16A4Item.getAmmo(rifle) == ammo - 1, "the burst fired its next round");
    }

    private static void roundDueNow(ServerPlayerEntity shooter) {
        try {
            Method set = Class.forName("dev.caecorthus.sparkdlc.item.m16a4.M16A4Service")
                    .getDeclaredMethod("setNextRoundAt", ServerPlayerEntity.class, double.class);
            set.setAccessible(true);
            set.invoke(null, shooter, 0.0D);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot make the next M16A4 round due: " + failure);
        }
    }

    /**
     * One AXMC shot through the fire receiver: a single round in the chamber and none in a magazine (so the bolt
     * schedules no sound), the bolt cooldown cleared, the shooter's own aim. Returns Wathe's scheduled tasks as they
     * were before the shot. / 经由开火接收器的一发 AXMC：膛内一发、无弹匣（因此拉栓不会安排声音），清除拉栓冷却，使用射手
     * 自己的瞄准。返回开枪之前 Wathe 已安排的任务。
     */
    private static List<Scheduler.ScheduledTask> fireAxmc(ServerPlayerEntity shooter, ItemStack rifle,
                                                          UsecAmmoType ammo) {
        List<Scheduler.ScheduledTask> before = scheduled();
        UsecRifleState.write(rifle, new UsecRifleState(ammo, null, false));
        shooter.getItemCooldownManager().remove(rifle.getItem());
        UsecRifleFireService.fire(shooter, new FireUsecRifleC2SPacket(shooter.getYaw(), shooter.getPitch()));
        check(UsecRifleState.read(rifle).chamber() == null, "the AXMC fired");
        return before;
    }

    /** Loads one fist from the inventory and fires it. / 从背包装填一发拳头并开火。 */
    private static void fireFist(Round round, ItemStack gun) {
        ServerPlayerEntity shooter = round.shooter;
        shooter.clearStatusEffects();
        round.heard.clear();
        shooter.getInventory().setStack(1, new ItemStack(SparkDlcItems.sphinxHaoFistAmmo()));
        gun.getItem().use(shooter.getServerWorld(), shooter, Hand.MAIN_HAND);
        check(shooter.getInventory().getStack(1).isEmpty(), "the fist is loaded");
        gun.getItem().use(shooter.getServerWorld(), shooter, Hand.MAIN_HAND);
        check(shooter.getItemCooldownManager().isCoolingDown(gun.getItem()), "the hand gun fired");
    }

    private static void hold(ServerPlayerEntity shooter, ItemStack stack) {
        if (shooter.isUsingItem()) {
            shooter.clearActiveItem();
        }
        shooter.getInventory().selectedSlot = 0;
        shooter.getInventory().setStack(0, stack);
    }

    /**
     * The pool after a hit of {@code amount} on {@code part} through what {@code victim} wears, by the pure rules,
     * from the pool and the armour as they are now.
     * 按纯规则，从此刻的血量池与护甲出发，经 {@code victim} 所穿护甲对 {@code part} 造成 {@code amount} 之后的血量池。
     */
    private static int[] expected(ServerPlayerEntity victim, BodyPart part, float amount) {
        int[] health = BodyHealthComponent.KEY.get(victim).snapshot();
        float[] passThrough = BodyDamageService.armorPassThrough(victim, amount);
        if (passThrough == null) {
            BodyDamageRules.apply(health, EnumSet.of(part), BodyDamageRules.fromVanilla(amount));
        } else {
            BodyDamageRules.apply(health, EnumSet.of(part), BodyDamageRules.fromVanilla(amount), passThrough);
        }
        return health;
    }

    // ---- The Democracy Shield (see ShieldHitGameTest) / 民主盾牌（见 ShieldHitGameTest） ----

    private static void raiseShield(ServerPlayerEntity player) {
        if (player.isUsingItem()) {
            player.clearActiveItem();
        }
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, new ItemStack(SparkDlcItems.democracyShield()));
        player.setCurrentHand(Hand.MAIN_HAND);
        setUseTicks(player, 10);
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        stamina.setMaxSprintTime((int) STAMINA);
        stamina.setSprintingTicks(STAMINA);
        stamina.setExhausted(false);
    }

    private static void lowerShield(ServerPlayerEntity player) {
        player.clearActiveItem();
        player.getInventory().setStack(0, ItemStack.EMPTY);
        PlayerStaminaComponent.KEY.get(player).reset();
    }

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
     * Wathe's private set of players barred from picking up a gun, which has no remove method.
     * Wathe 私有的禁止拾枪玩家集合，它没有移除方法。
     */
    @SuppressWarnings("unchecked")
    private static HashSet<UUID> preventGunPickup(GameWorldComponent game) {
        try {
            Field field = GameWorldComponent.class.getDeclaredField("preventGunPickup");
            field.setAccessible(true);
            return (HashSet<UUID>) field.get(game);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's gun-pickup bans: " + failure);
        }
    }

    // ---- Wathe's scheduler / Wathe 的调度器 ----

    @SuppressWarnings("unchecked")
    private static List<Scheduler.ScheduledTask> scheduled() {
        try {
            Field tasks = Scheduler.class.getDeclaredField("TASKS");
            tasks.setAccessible(true);
            return new ArrayList<>((List<Scheduler.ScheduledTask>) tasks.get(null));
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's scheduled tasks: " + failure);
        }
    }

    /**
     * Runs now, and takes out of Wathe's scheduler, every task scheduled since {@code before}, each as its ticks
     * would have run it. / 立即执行自 {@code before} 以来安排的每个任务，并把它们移出 Wathe 的调度器，每个都按其刻数本应的方式执行。
     */
    @SuppressWarnings("unchecked")
    private static void runScheduledSince(List<Scheduler.ScheduledTask> before) {
        List<Scheduler.ScheduledTask> live;
        try {
            Field tasks = Scheduler.class.getDeclaredField("TASKS");
            tasks.setAccessible(true);
            live = (List<Scheduler.ScheduledTask>) tasks.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's scheduled tasks: " + failure);
        }
        for (Scheduler.ScheduledTask task : new ArrayList<>(live)) {
            if (before.stream().anyMatch(old -> old == task)) {
                continue;
            }
            live.remove(task);
            for (int tick = 0; tick < 1000 && !task.tick(); tick++) {
                // Counts the task's ticks down until it runs. / 倒数任务的刻数直到它执行。
            }
        }
    }

    // ---- Harness (see ShieldHitGameTest) / 测试支架（见 ShieldHitGameTest） ----

    /**
     * A faked running round around a fresh shooter and a fresh victim, who is put into the world where the guns
     * look for targets. {@link #restore} puts back the round status, the roles, profiles and deaths of both players,
     * the psycho counter, the health-mode switch, the innocent-shot punishment, the round clock, the PvP switch, the
     * bodies and the fists, the gun-pickup bans, sanity and traits of both players, and takes the victim out of the
     * world again.
     * 围绕一名新建射手与一名新建受害者伪造的进行中对局，受害者被放入世界，枪械在那里寻找目标。{@link #restore} 会恢复对局状态、
     * 两名玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、误杀惩罚设置、对局时钟、PvP 开关、尸体与拳头，以及两名玩家的
     * 禁止拾枪、理智与词条，并把受害者重新移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity shooter;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final Vec3d feet;
        /** The chat and action-bar lines the shooter was sent. / 射手收到的聊天与动作栏文本。 */
        final List<String> heard = new ArrayList<>();
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final GameWorldComponent.ShootInnocentPunishment punishmentBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        /** The pickup bans and sanity the AXMC punishment overwrites. / AXMC 惩罚会覆盖的禁止拾枪与理智。 */
        private final boolean shooterBannedBefore;
        private final boolean victimBannedBefore;
        private final float shooterMoodBefore;
        private final float victimMoodBefore;
        private boolean joined;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            punishmentBefore = game.getShootInnocentPunishment();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            shooter = newPlayer(context, name + "_shooter", heard);
            victim = newPlayer(context, name + "_victim", null);
            shooterBannedBefore = preventGunPickup(game).contains(shooter.getUuid());
            victimBannedBefore = preventGunPickup(game).contains(victim.getUuid());
            shooterMoodBefore = PlayerMoodComponent.KEY.get(shooter).getMood();
            victimMoodBefore = PlayerMoodComponent.KEY.get(victim).getMood();
            // Inside the 8-block empty structure, whose barrier walls would stop the shot: the shooter stands three
            // blocks west of the victim, both inside. / 位于 8 格的空结构之内，其屏障墙会挡下射击：射手站在受害者以西三格，二者都在
            // 结构内。
            feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(5, 2, 4)));
            standVictim();
            body = BodyHealthComponent.KEY.get(victim);
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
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
            check(world.spawnEntity(victim) && world.getEntityById(victim.getId()) == victim,
                    "the victim is in the world");
            joined = true;
            check(world.getPlayers().contains(victim), "the guns' targeting sees the victim among the world's players");
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(shooter)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
            startRecording();
        }

        /**
         * Puts the shooter's eyes {@link #SHOT_DISTANCE} west of the victim at {@code aim}, looking level east, and
         * returns the part that look strikes on the victim's current pose.
         * 把射手的眼睛放在受害者以西 {@link #SHOT_DISTANCE} 处的 {@code aim} 位置，水平朝东看，并返回该视线在受害者当前姿态上击中的
         * 部位。
         */
        BodyPart aimAt(Aim aim) {
            Vec3d eyes = new Vec3d(feet.x - SHOT_DISTANCE, feet.y + aim.up(), feet.z + aim.side());
            shooter.setPosition(eyes.x, eyes.y - shooter.getStandingEyeHeight(), eyes.z);
            shooter.setYaw(SHOOTER_YAW);
            shooter.setHeadYaw(SHOOTER_YAW);
            shooter.setPitch(0.0F);
            check(shooter.getEyePos().distanceTo(eyes) < 1.0e-6, "the shooter's eyes are where the test put them");
            Vec3d end = eyes.add(shooter.getRotationVec(1.0F).multiply(2.0 * SHOT_DISTANCE));
            BlockHitResult block = world.raycast(new RaycastContext(eyes, end, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, shooter));
            check(block.getType() == HitResult.Type.MISS || block.getPos().x > victim.getX() + 0.5,
                    "nothing blocks the shot: " + block.getBlockPos() + " " + world.getBlockState(block.getBlockPos()));
            check(RoundParticipants.ROLE_HOLDER.test(victim, game)
                    && SparkFactionApi.canAffectPlayer(shooter, victim, GameConstants.DeathReasons.GUN, game),
                    "the victim may be shot: role holder " + RoundParticipants.ROLE_HOLDER.test(victim, game));
            return BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), eyes, end).part();
        }

        void standVictim() {
            victim.setPosition(feet);
            victim.setYaw(VICTIM_YAW);
            victim.setHeadYaw(VICTIM_YAW);
            victim.bodyYaw = VICTIM_YAW;
            victim.setPitch(0.0F);
        }

        List<Kill> kills() {
            return List.copyOf(KILLS);
        }

        /**
         * Exactly one death was committed since the last check: {@code dead}'s, by {@code killer}, with the very
         * {@code reason} object. / 自上次检查以来恰好落定了一次死亡：{@code dead} 的死亡，凶手为 {@code killer}，死因就是
         * {@code reason} 这个对象本身。
         */
        void checkKilled(ServerPlayerEntity dead, ServerPlayerEntity killer, Identifier reason) {
            check(KILLS.size() == 1, "one death is committed: " + KILLS);
            Kill kill = KILLS.get(0);
            check(kill.victim() == dead && kill.killer() == killer, "the death is " + kill);
            check(kill.reason() == reason, "the death reason is not the gun's own object: " + kill.reason());
            check(!GameFunctions.isPlayerPlayingAndAlive(dead), "the victim is dead");
            KILLS.clear();
        }

        /**
         * Runs whatever the shot scheduled (the tasks not in {@code before}) and checks that the shooter was not punished: still alive, still carrying
         * the rifle. / 执行这一枪安排的一切（不在 {@code before} 中的任务），并检查射手没有受罚：仍然存活，仍携带步枪。
         */
        void checkNotPunished(ItemStack rifle, List<Scheduler.ScheduledTask> before, String what) {
            runScheduledSince(before);
            check(GameFunctions.isPlayerPlayingAndAlive(shooter) && shooter.getInventory().getStack(0) == rifle
                    && KILLS.isEmpty(), what + " does not punish the shooter: " + KILLS);
        }

        boolean shooterHeard(String key) {
            return heard.contains(key);
        }

        void checkPool(String what, int... expected) {
            int[] actual = body.snapshot();
            check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                    + Arrays.toString(actual));
        }

        /** Brings a dead player back into the round, whole. / 让死亡的玩家回到对局，状态完整。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            if (player == victim) {
                standVictim();
            }
            BodyHealthComponent.KEY.get(player).restoreAll();
            KILLS.clear();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            if (shooter.isUsingItem()) {
                shooter.clearActiveItem();
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            if (!shooterBannedBefore) {
                preventGunPickup(game).remove(shooter.getUuid());
            }
            if (!victimBannedBefore) {
                preventGunPickup(game).remove(victim.getUuid());
            }
            PlayerMoodComponent.KEY.get(shooter).setMood(shooterMoodBefore);
            PlayerMoodComponent.KEY.get(victim).setMood(victimMoodBefore);
            for (ServerPlayerEntity player : List.of(shooter, victim)) {
                TraitPlayerComponent.KEY.get(player).clearActiveTraits(TraitRemovalReason.INTERNAL);
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
            }
            world.getEntitiesByClass(SphinxHaoFistEntity.class, new Box(feet, feet).expand(32.0), fist -> true)
                    .forEach(Entity::discard);
            if (joined) {
                victim.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            game.setShootInnocentPunishment(punishmentBefore);
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /**
     * Records every death Wathe commits while a {@link Round} is open. The listener is registered once and stays;
     * it does nothing outside a round of this class.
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

    /**
     * A new server player, connected through a handler that sends nothing; with {@code heard} it also keeps the
     * translation key of every chat or action-bar line it is sent. See {@code BodyDamageGameTest#newPlayer}.
     * 一名新的服务端玩家，经由不发送任何数据的处理器连接；给出 {@code heard} 时还会记下发给它的每条聊天或动作栏文本的翻译键。
     * 见 {@code BodyDamageGameTest#newPlayer}。
     */
    private static ServerPlayerEntity newPlayer(TestContext context, String name, @Nullable List<String> heard) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-rifle-body-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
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

    private static void near(float actual, float expected, String what) {
        check(Math.abs(actual - expected) < 1.0e-3F, what + ": expected " + expected + " but was " + actual);
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
