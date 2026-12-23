package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.BanditRevolverItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorPistolService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditAmmo;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditAttachment;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverRules;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverShotService;
import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverState;
import dev.caecorthus.sparkdlc.role.killer.hunter.DoubleBarrelShotgunItem;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterShotgunAim;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterShotgunAimClaims;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialKillerConstants;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolShotService;
import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The client-aimed and server-ray guns on the body-health pool (health mode, owner 2026-11-30): the Bandit's
 * revolver, the Serial Killer's pistols, the Savior's pistol and the Hunter's double-barrel shotgun. Where the pool
 * covers the target, a shot deals the owner's damage to the part it strikes, through the armour over it, and the
 * weapon's own kill call runs only if that leaves the pool lethal, with the same killer and the very death-reason
 * object; extra settlements are shield layers pierced; a friendly-fire punishment follows only a real death. With
 * health mode off every gun is what it was.
 *
 * <p>Each shot goes through the weapon's real server entry (the payload handler, or the item's {@code use}), so every
 * gate and hook on that path is part of the test. The harness is {@code BlastBodyDamageGameTest}'s: real server
 * players that never join, a faked running round, one server task per test, everything global put back in the
 * {@code finally}. A wound is checked against a twin player hit by the pool's plain entry with the same amount on
 * the same part, behind the same fresh armour: the test proves the wiring, {@code BodyArmorGameTest} the arithmetic.
 * A punishment scheduled for later is found in Wathe's scheduler by what its task captured, and cancelled.</p>
 *
 * 作用于部位血量池的客户端瞄准枪械与服务端射线枪械（血量模式，所有者 2026-11-30）：强盗改装左轮、连环杀手手枪、救世主手枪与
 * 猎人双管猎枪。血量池覆盖目标时，一枪按所有者的数值对其击中的部位造成伤害，经过该部位的护甲，武器自己的击杀调用只在血量池
 * 因此致死时执行，凶手与死因对象本身都不变；额外的结算变为被击穿的护盾层数；误伤惩罚只跟随真正的死亡。血量模式关闭时每把枪
 * 都与以往相同。
 *
 * <p>每一枪都经过武器真实的服务端入口（数据包处理器，或物品的 {@code use}），因此该路径上的每道门槛与钩子都在测试之内。测试支架
 * 沿用 {@code BlastBodyDamageGameTest}：从未加入的真实服务端玩家、伪造的进行中对局、每个测试一个服务器任务，并在 {@code finally}
 * 中把所有全局状态恢复原状。伤势与一名“孪生”玩家对比：后者在同样全新的护甲后，经血量池的普通入口在同一部位承受同样的数值；
 * 测试由此证明接线，算术由 {@code BodyArmorGameTest} 证明。延后执行的惩罚按其任务捕获的内容在 Wathe 的调度器中找到并取消。</p>
 */
public final class GunBodyDamageGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** Heights above the victim's soles at which a look passes the chest and the head. / 视线穿过胸部与头部时距受害者脚底的高度。 */
    private static final double CHEST_UP = 20 * PX;
    private static final double HEAD_UP = 28 * PX;
    /** A height at which a look passes a leg. / 视线穿过腿部的高度。 */
    private static final double LEG_UP = 6 * PX;
    /** The victim faces south (+Z), towards its shooter. / 受害者面朝南（+Z），朝向射手。 */
    private static final float SOUTH = 0.0F;
    /** A shooter south of the victim looks north (-Z). / 位于受害者南侧的射手朝北（-Z）看。 */
    private static final float NORTH = 180.0F;
    private static final float STAMINA = 200.0F;
    private static final BlockPos VICTIM_BLOCK = new BlockPos(1, 2, 1);
    /** Where a twin waits: far above the test, on no ray. / 孪生玩家等待的位置：远在测试上方，不在任何射线上。 */
    private static final BlockPos ALOFT = new BlockPos(1, 40, 1);
    private static final Identifier FIRST = Identifier.of("sparkdlc_gametest", "gun_body_damage_first");
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;
    private static boolean punishListening;
    /** The target whose shooter the test listener gives a custom punishment, or null. / 测试监听器为其射手给出自定义惩罚的目标，或 null。 */
    private static @Nullable ServerPlayerEntity customFor;
    /** The custom punishment the test listener handed out last. / 测试监听器最近一次给出的自定义惩罚。 */
    private static ShouldPunishGunShooter.PunishResult lastCustom;
    private static boolean beforeListening;
    /**
     * The player whose every kill the test's {@code KillPlayer.BEFORE} listener cancels (a stand-in death-saver), or
     * null. / 测试的 {@code KillPlayer.BEFORE} 监听器取消其每一次击杀的玩家（替代的免死机制），或 null。
     */
    private static @Nullable ServerPlayerEntity spareFor;
    /**
     * When {@link #takeAlongWhen} dies, the recording listener kills this player too, as a kill hook of that death
     * could; both null when unused. / {@link #takeAlongWhen} 死亡时，记录监听器也击杀此玩家，正如该死亡的某个击杀钩子可能做的；
     * 不使用时两者均为 null。
     */
    private static @Nullable ServerPlayerEntity takeAlong;
    private static @Nullable ServerPlayerEntity takeAlongWhen;
    private static final Identifier TAKEN_ALONG = Identifier.of("sparkdlc_gametest", "taken_along");
    /** Every kill Wathe was asked to make while a round is open, before its guards. / 对局打开期间 Wathe 被要求执行的每次击杀，在其守卫之前。 */
    private static final List<Kill> ASKED = new ArrayList<>();
    /**
     * Each victim's pool total when Wathe was last asked to kill it, recorded by the same listener: a death restores
     * the pool, so only the pool at the kill shows whether a kill with health mode off left it alone.
     * 同一监听器记录的、Wathe 最近一次被要求击杀各受害者时其血量池的总和：死亡会恢复血量池，因此只有击杀时的血量池才能表明
     * 血量模式关闭时的击杀是否没有动它。
     */
    private static final Map<UUID, Integer> POOL_ASKED = new HashMap<>();

    /** One committed death, as Wathe reported it. / Wathe 报告的一次已落定的死亡。 */
    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- The numbers / 数值 ----

    /**
     * The owner's damage sheet: PS12 9, PS12B 11 (a chamber that reads as no known round counts as a PS12), the
     * serial pistols 6, the Savior's pistol 100 piercing 9 layers, a buckshot pellet 2 and a slug 9; the Bandit's long
     * barrel and PS12B round are one pierced layer each.
     * 所有者伤害表：PS12 9、PS12B 11（无法识别的弹巢内容按 PS12 计）、连环手枪 6、救世主手枪 100 并击穿 9 层、霰弹每颗弹丸 2、独头弹
     * 9；强盗的长枪管与 PS12B 各多击穿一层。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNumbersAreTheOwners(TestContext context) {
        check(BanditRevolverRules.shotDamage(BanditAmmo.PS12) == 9.0F
                && BanditRevolverRules.shotDamage(BanditAmmo.PS12B) == 11.0F
                && BanditRevolverRules.shotDamage(null) == 9.0F, "the Bandit's rounds");
        check(BanditRevolverRules.shieldLayersPierced(null, BanditAmmo.PS12) == 0
                && BanditRevolverRules.shieldLayersPierced(BanditAttachment.LONG_BARREL, BanditAmmo.PS12) == 1
                && BanditRevolverRules.shieldLayersPierced(BanditAttachment.SHORT_BARREL, BanditAmmo.PS12B) == 1
                && BanditRevolverRules.shieldLayersPierced(BanditAttachment.LONG_BARREL, BanditAmmo.PS12B) == 2
                && BanditRevolverRules.shieldLayersPierced(null, null) == 0, "the Bandit's extra attacks as layers");
        check(SerialKillerConstants.PISTOL_SHOT_DAMAGE == 6.0F, "the serial pistols");
        check(SaviorRules.PISTOL_SHOT_DAMAGE == 100.0F && SaviorRules.SHIELD_LAYERS_PIERCED == 9
                        && SaviorRules.SHIELD_LAYERS_PIERCED == SaviorRules.KILL_SETTLEMENTS - 1,
                "the Savior's pistol");
        check(HunterRules.BUCKSHOT_PELLET_DAMAGE == 2.0F && HunterRules.SLUG_SHOT_DAMAGE == 9.0F, "the shotgun");
        context.complete();
    }

    // ---- The Bandit's revolver / 强盗改装左轮 ----

    /**
     * A PS12 at a chest behind a vest wounds exactly as 9 through that vest does, kills nobody and still spends the
     * round and writes the cooldown; a PS12 at an unarmoured head kills by the revolver's own kill: the Bandit as
     * killer, {@code wathe:gun_shot} as the very constant.
     * 打在防弹衣后胸部的一发 PS12 造成的伤势与经该防弹衣的 9 点完全相同，不杀死任何人，照样消耗子弹并写入冷却；打在无护甲头部的
     * 一发 PS12 以左轮自己的击杀致死：凶手为强盗，死因就是 {@code wathe:gun_shot} 常量本身。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBanditShotWoundsThroughArmourAndKillsAtTheHead(TestContext context) {
        Round round = new Round(context, "bandit_part");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", Noellesroles.BANDIT, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            ServerPlayerEntity twin = round.enlist("twin", WatheRoles.CIVILIAN, ALOFT.up(4));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            ItemStack vest = wearVest(victim);
            ItemStack twinVest = wearVest(twin);

            ItemStack gun = bandit(shooter, null, BanditAmmo.PS12, BanditAmmo.PS12);
            aim(shooter, round.feet, 3.0, CHEST_UP);
            BanditRevolverShotService.handle(shooter, victim.getId());
            BodyDamageService.damageThroughArmor(twin, EnumSet.of(BodyPart.CHEST), BanditRevolverRules.PS12_SHOT_DAMAGE,
                    twin.getDamageSources().playerAttack(shooter), shooter, GameConstants.DeathReasons.GUN);
            checkPool(body, "a PS12 at a chest behind a vest", values(BodyHealthComponent.KEY.get(twin)));
            check(body.health(BodyPart.CHEST) > 0 && body.health(BodyPart.CHEST) < 85, "the chest took the shot: "
                    + Arrays.toString(values(body)));
            check(vest.getDamage() == twinVest.getDamage() && vest.getDamage() > 0, "the vest wore "
                    + vest.getDamage() + ", the twin's " + twinVest.getDamage());
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "a wound killed");
            check(BanditRevolverItem.state(gun).rounds().size() == 1, "the shot spent its round");
            check(shooter.getItemCooldownManager().isCoolingDown(gun.getItem()), "the shot wrote the cooldown");

            shooter.getItemCooldownManager().remove(gun.getItem());
            aim(shooter, round.feet, 3.0, HEAD_UP);
            BanditRevolverShotService.handle(shooter, victim.getId());
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The long barrel and a PS12B are shield layers the one hit breaks through, not more kills: a plain PS12 is
     * absorbed whole by the Guardian Angel's shield; a PS12 through the long barrel pierces one of two psycho layers
     * and the second absorbs it; a PS12B through the long barrel pierces both and lands.
     * 长枪管与 PS12B 是这一击击穿的护盾层，而不是更多次击杀：一发普通 PS12 被守护天使护盾整个吸收；长枪管射出的 PS12 击穿两层
     * 疯魔护甲中的一层，第二层把它吸收；长枪管射出的 PS12B 击穿两层并落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBanditsExtraAttacksPierceShieldLayers(TestContext context) {
        Round round = new Round(context, "bandit_pierce");
        ServerPlayerEntity victim = null;
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", Noellesroles.BANDIT, ALOFT);
            victim = round.victim("victim");
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            aim(shooter, round.feet, 3.0, CHEST_UP);

            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            ItemStack gun = bandit(shooter, null, BanditAmmo.PS12);
            BanditRevolverShotService.handle(shooter, victim.getId());
            check(!victim.hasStatusEffect(GuardianAngelEffects.guardianShield()) && body.totalHealth() == BodyHealthRules.TOTAL_MAX
                    && round.kills().isEmpty(), "the Guardian Angel's shield took the PS12 whole");

            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 2;
            shooter.getItemCooldownManager().remove(gun.getItem());
            bandit(shooter, BanditAttachment.LONG_BARREL, BanditAmmo.PS12);
            BanditRevolverShotService.handle(shooter, victim.getId());
            check(psycho.getArmour() == 0 && body.totalHealth() == BodyHealthRules.TOTAL_MAX && round.kills().isEmpty(),
                    "the long barrel pierced one psycho layer and the second absorbed: armour " + psycho.getArmour()
                            + ", pool " + body.totalHealth());

            psycho.armour = 2;
            shooter.getItemCooldownManager().remove(gun.getItem());
            bandit(shooter, BanditAttachment.LONG_BARREL, BanditAmmo.PS12B);
            BanditRevolverShotService.handle(shooter, victim.getId());
            check(psycho.getArmour() == 0, "a PS12B through the long barrel spent both layers: " + psycho.getArmour());
            // 11 on an unarmoured chest is lethal. / 无护甲胸部上的 11 点是致死的。
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
        } finally {
            if (victim != null) {
                PlayerPsychoComponent.KEY.get(victim).psychoTicks = 0;
                PlayerPsychoComponent.KEY.get(victim).armour = 0;
            }
            round.restore();
        }
        context.complete();
    }

    /**
     * A custom gun punishment follows only a real death where the pool applies: a wound and an absorbed shot
     * schedule nothing, the lethal one schedules it once. With health mode off it is scheduled at the attempt, as
     * before, even for a shot a shield stops, and one shot is one kill.
     * 血量池适用时，自定义枪击惩罚只跟随真正的死亡：伤势与被吸收的一枪不安排任何惩罚，致死的一枪安排一次。血量模式关闭时它与
     * 以往一样在尝试时就被安排，哪怕这一枪被护盾挡下，且一枪就是一次击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBanditsCustomPunishmentFollowsOnlyADeath(TestContext context) {
        Round round = new Round(context, "bandit_punish");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", Noellesroles.BANDIT, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            customFor = victim;
            wearVest(victim);
            ItemStack gun = bandit(shooter, null, BanditAmmo.PS12);
            aim(shooter, round.feet, 3.0, CHEST_UP);
            check(customPunishments(() -> BanditRevolverShotService.handle(shooter, victim.getId())) == 0
                    && body.totalHealth() < BodyHealthRules.TOTAL_MAX && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a wound scheduled the custom punishment");

            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            shooter.getItemCooldownManager().remove(gun.getItem());
            bandit(shooter, null, BanditAmmo.PS12);
            check(customPunishments(() -> BanditRevolverShotService.handle(shooter, victim.getId())) == 0
                    && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                    "an absorbed shot scheduled the custom punishment");

            shooter.getItemCooldownManager().remove(gun.getItem());
            bandit(shooter, null, BanditAmmo.PS12);
            aim(shooter, round.feet, 3.0, HEAD_UP);
            check(customPunishments(() -> BanditRevolverShotService.handle(shooter, victim.getId())) == 1,
                    "the lethal shot scheduled the custom punishment once");
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);

            // Health mode off: at the attempt, as before, and one shot one kill. / 血量模式关闭：与以往一样在尝试时，一枪一杀。
            // Without the vest, which still stops a gun kill with health mode off. / 脱下防弹衣：血量模式关闭时它仍会挡下枪杀。
            round.revive(victim);
            round.mode.setEnabled(false);
            victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            shooter.getItemCooldownManager().remove(gun.getItem());
            bandit(shooter, null, BanditAmmo.PS12);
            aim(shooter, round.feet, 3.0, CHEST_UP);
            check(customPunishments(() -> BanditRevolverShotService.handle(shooter, victim.getId())) == 1
                    && GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(),
                    "with health mode off a shot the shield stopped still schedules the punishment");
            shooter.getItemCooldownManager().remove(gun.getItem());
            bandit(shooter, null, BanditAmmo.PS12);
            check(customPunishments(() -> BanditRevolverShotService.handle(shooter, victim.getId())) == 1,
                    "with health mode off the punishment is scheduled at the attempt");
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX, "with health mode off the pool was touched: " + body.totalHealth());
        } finally {
            customFor = null;
            round.restore();
        }
        context.complete();
    }

    // ---- The serial pistols / 连环手枪 ----

    /**
     * A serial pistol deals 6 to the part it strikes: 60 off an unarmoured chest, a wound with no punishment; at the
     * head it kills with the pistol's own kill, and only then is the custom punishment scheduled. With health mode off
     * one shot at the chest kills outright and leaves the pool alone.
     * 连环手枪对其击中的部位造成 6 点：无护甲的胸部减 60，是伤势且没有惩罚；打在头部时以手枪自己的击杀致死，只有此时才安排自定义
     * 惩罚。血量模式关闭时，一枪打胸部即直接击杀，血量池不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSerialPistolShotIsSixOnThePartItStrikes(TestContext context) {
        Round round = new Round(context, "serial");
        ServerPlayerEntity shooter = null;
        try {
            shooter = round.enlist("shooter", Noellesroles.SERIAL_KILLER, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            round.begin(true);
            ServerPlayerEntity gunner = shooter;
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            PlayerPsychoComponent.KEY.get(shooter).psychoTicks = 200;
            Item pistol = SparkDlcItems.serialPistol();
            shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(pistol));
            customFor = victim;

            aim(shooter, round.feet, 3.0, CHEST_UP);
            check(customPunishments(() -> SerialPistolShotService.handle(gunner, victim.getId(), Hand.MAIN_HAND)) == 0,
                    "a wound scheduled the custom punishment");
            checkPool(body, "a serial pistol at the chest", 35, 25, 70, 60, 60, 65, 65, 20, 20);
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty()
                    && shooter.getItemCooldownManager().isCoolingDown(pistol), "a wound killed, or wrote no cooldown");

            shooter.getItemCooldownManager().remove(pistol);
            aim(shooter, round.feet, 3.0, HEAD_UP);
            check(customPunishments(() -> SerialPistolShotService.handle(gunner, victim.getId(), Hand.MAIN_HAND)) == 1,
                    "the lethal shot scheduled the custom punishment once");
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);

            round.revive(victim);
            round.mode.setEnabled(false);
            customFor = null;
            shooter.getItemCooldownManager().remove(pistol);
            aim(shooter, round.feet, 3.0, CHEST_UP);
            SerialPistolShotService.handle(shooter, victim.getId(), Hand.MAIN_HAND);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX, "with health mode off the pool was touched: " + body.totalHealth());
        } finally {
            customFor = null;
            if (shooter != null) {
                PlayerPsychoComponent.KEY.get(shooter).psychoTicks = 0;
            }
            round.restore();
        }
        context.complete();
    }

    // ---- The Savior's pistol / 救世主手枪 ----

    /**
     * The Savior's pistol is 100 on the part it strikes, more than the whole pool: through a vest it kills, by
     * one ordinary kill with the pistol's own reason; it pierces the Guardian Angel's shield and passes
     * psycho armour unspent; the Democracy Shield stops it whole and then the custom punishment is not scheduled,
     * while a lethal shot schedules it once.
     * 救世主手枪对其击中的部位造成 100 点，超过整个血量池：隔着防弹衣也会致死，以手枪自己的死因经一次普通
     * 击杀致死；它击穿守护天使护盾，不消耗地穿过疯魔护甲；民主盾牌把它整个挡下，此时不安排自定义惩罚，而致死的一枪安排一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSaviorsPistolPiercesAndKillsThroughArmour(TestContext context) {
        Round round = new Round(context, "savior");
        ServerPlayerEntity victim = null;
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.KILLER, ALOFT);
            victim = round.victim("victim");
            round.begin(true);
            ServerPlayerEntity target = victim;
            ItemStack vest = wearVest(victim);
            shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.saviorPistol()));
            aim(shooter, round.feet, 3.0, CHEST_UP);
            saviorShot(shooter, victim);
            check(vest.getDamage() > 0, "the vest wore under the shot");
            round.checkKilled(victim, shooter, SaviorRules.PISTOL_DEATH_REASON);

            round.revive(victim);
            victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 2;
            saviorShot(shooter, victim);
            check(!victim.hasStatusEffect(GuardianAngelEffects.guardianShield()),
                    "the Savior pierced the Guardian Angel's shield");
            check(psycho.getArmour() == 2, "the Savior passed the psycho armour unspent: " + psycho.getArmour());
            round.checkKilled(victim, shooter, SaviorRules.PISTOL_DEATH_REASON);
            psycho.psychoTicks = 0;
            psycho.armour = 0;

            round.revive(victim);
            customFor = victim;
            raiseShield(victim);
            check(customPunishments(() -> saviorShot(shooter, target)) == 0, "a blocked shot scheduled a punishment");
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty()
                    && BodyHealthComponent.KEY.get(victim).totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "the Democracy Shield stopped the Savior's pistol whole");
            lowerShield(victim);
            check(customPunishments(() -> saviorShot(shooter, target)) == 1,
                    "the lethal shot scheduled the custom punishment once");
            round.checkKilled(victim, shooter, SaviorRules.PISTOL_DEATH_REASON);
        } finally {
            customFor = null;
            if (victim != null) {
                PlayerPsychoComponent.KEY.get(victim).psychoTicks = 0;
                PlayerPsychoComponent.KEY.get(victim).armour = 0;
                lowerShield(victim);
            }
            round.restore();
        }
        context.complete();
    }

    /**
     * Shooting a good player with the Savior's pistol where the pool applies: the shot lands first, and only the good
     * victim's death brings the backfire (the shooter dies after the victim, of {@code wathe:gun_backfire}) or the
     * scheduled shot-innocent punishment; a shot a Democracy Shield absorbs or a kill a death-saver takes back brings
     * neither, and a shooter the victim's death already took is not killed again. With health mode off the backfire
     * comes before the shot and the target survives, as before.
     * 血量池适用时用救世主手枪射击好人：这一枪先落下，只有好人受害者的死亡才会带来走火（射手在受害者之后以
     * {@code wathe:gun_backfire} 死亡）或延后执行的误杀惩罚；被民主护盾吸收的一枪或被免死机制取消的击杀两者都不会带来，
     * 已被受害者之死带走的射手也不会再被击杀一次。血量模式关闭时，走火先于这一枪发生，目标存活，与以往相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSaviorsInnocentPunishmentFollowsTheDeath(TestContext context) {
        Round round = new Round(context, "savior_innocent");
        float backfireBefore = round.game.getBackfireChance();
        GameWorldComponent.ShootInnocentPunishment policyBefore = round.game.getShootInnocentPunishment();
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.CIVILIAN, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            round.begin(true);
            Item pistol = SparkDlcItems.saviorPistol();
            shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(pistol));
            aim(shooter, round.feet, 3.0, CHEST_UP);

            round.game.setBackfireChance(1.0F);
            saviorShot(shooter, victim);
            List<Kill> kills = round.kills();
            check(kills.size() == 2 && kills.get(0).victim() == victim
                    && kills.get(0).reason() == SaviorRules.PISTOL_DEATH_REASON && kills.get(1).victim() == shooter
                    && kills.get(1).reason() == GameConstants.DeathReasons.GUN_BACKFIRE,
                    "the victim died first, then the shooter of the backfire: " + kills);
            KILLS.clear();

            round.revive(victim);
            round.revive(shooter);
            aim(shooter, round.feet, 3.0, CHEST_UP);
            shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(pistol));
            shooter.getItemCooldownManager().remove(pistol);
            round.game.setBackfireChance(0.0F);
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            int scheduled = scheduledCapturing(() -> saviorShot(shooter, victim),
                    captured -> contains(captured, shooter)
                            && contains(captured, GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER));
            check(scheduled == 1, "the death of a good victim scheduled the punishment once: " + scheduled);
            round.checkKilled(victim, shooter, SaviorRules.PISTOL_DEATH_REASON);

            // No death, no cost: a Democracy Shield absorbs the shot, then a death-saver takes the kill back; neither
            // a certain backfire nor the scheduled punishment follows.
            // 没有死亡就没有代价：民主护盾吸收这一枪，随后免死机制取消击杀；必定发生的走火与延后执行的惩罚都不会随之而来。
            listenBeforeKills();
            round.revive(victim);
            ServerPlayerEntity target = victim;
            round.game.setBackfireChance(1.0F);
            raiseShield(victim);
            saviorShot(shooter, victim);
            lowerShield(victim);
            check(GameFunctions.isPlayerPlayingAndAlive(shooter) && GameFunctions.isPlayerPlayingAndAlive(victim)
                    && round.kills().isEmpty() && BodyHealthComponent.KEY.get(victim).totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "an absorbed shot brought no backfire: " + round.kills());
            spareFor = victim;
            saviorShot(shooter, victim);
            check(GameFunctions.isPlayerPlayingAndAlive(shooter) && GameFunctions.isPlayerPlayingAndAlive(victim)
                    && round.kills().isEmpty() && BodyHealthComponent.KEY.get(victim).totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "a kill taken back brought no backfire: " + round.kills());
            round.game.setBackfireChance(0.0F);
            scheduled = scheduledCapturing(() -> saviorShot(shooter, target),
                    captured -> contains(captured, shooter)
                            && contains(captured, GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER));
            check(scheduled == 0 && round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a kill taken back scheduled no punishment: " + scheduled);
            spareFor = null;

            // The target's death takes the shooter along (as a kill hook could): the backfire, rolled before the
            // shot, does not ask Wathe to kill him a second time.
            // 目标的死亡把射手一并带走（正如某个击杀钩子可能做的）：在这一枪之前判定的走火不会再次要求 Wathe 击杀射手。
            round.game.setBackfireChance(1.0F);
            takeAlongWhen = victim;
            takeAlong = shooter;
            ASKED.clear();
            saviorShot(shooter, victim);
            kills = round.kills();
            check(kills.size() == 2 && kills.get(0).victim() == victim && kills.get(1).victim() == shooter
                    && kills.get(1).reason() == TAKEN_ALONG, "the victim died, and the shooter with it: " + kills);
            check(ASKED.stream().noneMatch(kill -> kill.reason() == GameConstants.DeathReasons.GUN_BACKFIRE),
                    "a dead shooter is not asked to die of the backfire: " + ASKED);
            KILLS.clear();
            round.revive(victim);
            round.revive(shooter);
            aim(shooter, round.feet, 3.0, CHEST_UP);
            shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(pistol));

            // Health mode off: the backfire spares the target. / 血量模式关闭：走火让目标幸免。
            round.mode.setEnabled(false);
            shooter.getItemCooldownManager().remove(pistol);
            round.game.setBackfireChance(1.0F);
            saviorShot(shooter, victim);
            round.checkKilled(shooter, shooter, GameConstants.DeathReasons.GUN_BACKFIRE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim)
                    && BodyHealthComponent.KEY.get(victim).totalHealth() == BodyHealthRules.TOTAL_MAX,
                    "with health mode off the backfire spares the target");
        } finally {
            spareFor = null;
            takeAlong = null;
            takeAlongWhen = null;
            round.game.setBackfireChance(backfireBefore);
            round.game.setShootInnocentPunishment(policyBefore);
            round.restore();
        }
        context.complete();
    }

    // ---- The double-barrel shotgun / 双管猎枪 ----

    /**
     * Buckshot at point blank: every pellet strikes the chest, and all of them are one hit of 2 a pellet; behind a
     * vest that hit is exactly the twin's and only wounds (the rays / 3 kill count, which would kill, is not asked),
     * without a vest it kills by the shotgun's own kill. A Guardian Angel's shield takes the whole shot. With health
     * mode off the same shot kills outright by the kill count and leaves the pool alone.
     * 贴身的霰弹：每颗弹丸都击中胸部，全部弹丸是每颗 2 点的一击；隔着防弹衣，这一击与孪生玩家的完全相同，只造成伤势（不再套用本会
     * 致死的“射线数 ÷ 3”击杀人数），没有防弹衣时以猎枪自己的击杀致死。守护天使护盾接下整枪。血量模式关闭时，同一枪按击杀人数直接
     * 击杀，血量池不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void buckshotIsOneHitOfItsPellets(TestContext context) {
        Round round = new Round(context, "buckshot");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            ServerPlayerEntity twin = round.enlist("twin", WatheRoles.CIVILIAN, ALOFT.up(4));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            aim(shooter, round.feet, 2.0, CHEST_UP);
            float[] pellets = pelletsOn(shooter, victim, DoubleBarrelShotgunItem.spreadAims(shooter),
                    HunterRules.BUCKSHOT_PELLET_DAMAGE);
            check(Arrays.equals(pellets, amounts(0, 18, 0, 0, 0, 0, 0, 0, 0)), "point blank, all nine pellets on the chest: "
                    + Arrays.toString(pellets));

            ItemStack vest = wearVest(victim);
            ItemStack twinVest = wearVest(twin);
            fireShotgun(shooter, false);
            BodyDamageService.damageEachPartThroughArmor(twin, pellets, twin.getDamageSources().playerAttack(shooter),
                    shooter, GameConstants.DeathReasons.GUN, () -> {
                    });
            checkPool(body, "nine pellets on a chest behind a vest", values(BodyHealthComponent.KEY.get(twin)));
            check(vest.getDamage() == twinVest.getDamage() && vest.getDamage() > 0, "the vest wore " + vest.getDamage()
                    + ", the twin's " + twinVest.getDamage());
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "a wound killed");

            body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            fireShotgun(shooter, false);
            check(!victim.hasStatusEffect(GuardianAngelEffects.guardianShield()) && body.totalHealth() == BodyHealthRules.TOTAL_MAX
                    && round.kills().isEmpty(), "the Guardian Angel's shield took the whole shot");

            victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
            fireShotgun(shooter, false);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);

            // Health mode off, no vest (it still stops a gun kill there). The death restores the pool, so the pool is
            // read when the kill is asked for. / 血量模式关闭，不穿防弹衣（那里它仍会挡下枪杀）。死亡会恢复血量池，因此在击杀
            // 被请求时读取血量池。
            round.revive(victim);
            round.mode.setEnabled(false);
            listenBeforeKills();
            POOL_ASKED.clear();
            fireShotgun(shooter, false);
            round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
            Integer pool = POOL_ASKED.get(victim.getUuid());
            check(pool != null && pool == BodyHealthRules.TOTAL_MAX, "with health mode off the kill found the pool touched: " + pool);
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClaimedPlayerCountsOncePerPellet(TestContext context) {
        Round round = new Round(context, "buckshot_claim");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            round.begin(true);
            aim(shooter, round.feet, 2.0, CHEST_UP);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            int before = body.health(BodyPart.CHEST);
            int id = victim.getId();
            List<List<Integer>> rays = new ArrayList<>();
            rays.add(List.of(id, id));
            rays.add(List.of(id));
            while (rays.size() < HunterShotgunAim.RAY_COUNT) {
                rays.add(List.of());
            }
            HunterShotgunAimClaims.submit(shooter, rays);
            fireShotgun(shooter, false);
            int damage = before - body.health(BodyPart.CHEST);
            check(damage == 40, "two distinct pellets should deal 40 chest damage, got " + damage);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A pellet goes on through a body: of two players in line, the one in front dies of the pellets at point blank and
     * the one behind takes the pellets that reach it as its own hit, exactly the twin's, and lives.
     * 弹丸会穿过身体继续前进：排成一列的两名玩家中，前面的人死于贴身的弹丸，后面的人把到达自己的弹丸作为自己的一击承受，与孪生
     * 玩家完全相同，并且存活。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void buckshotStrikesEveryPlayerItPassesThrough(TestContext context) {
        Round round = new Round(context, "buckshot_line");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity front = round.victim("front");
            ServerPlayerEntity back = round.enlist("back", WatheRoles.CIVILIAN, VICTIM_BLOCK.north());
            ServerPlayerEntity twin = round.enlist("twin", WatheRoles.CIVILIAN, ALOFT.up(4));
            round.begin(true);
            aim(shooter, round.feet, 2.0, CHEST_UP);
            List<DoubleBarrelShotgunItem.Aim> aims = DoubleBarrelShotgunItem.spreadAims(shooter);
            float[] onBack = pelletsOn(shooter, back, aims, HunterRules.BUCKSHOT_PELLET_DAMAGE);
            check(total(onBack) > 0.0F, "the test needs pellets on the one behind: " + Arrays.toString(onBack));
            fireShotgun(shooter, false);
            round.checkKilled(front, shooter, GameConstants.DeathReasons.GUN);
            BodyDamageService.damageEachPartThroughArmor(twin, onBack, twin.getDamageSources().playerAttack(shooter),
                    shooter, GameConstants.DeathReasons.GUN, () -> {
                    });
            BodyHealthComponent body = BodyHealthComponent.KEY.get(back);
            checkPool(body, "the pellets that went on to the one behind " + Arrays.toString(onBack),
                    values(BodyHealthComponent.KEY.get(twin)));
            check(body.totalHealth() < BodyHealthRules.TOTAL_MAX && GameFunctions.isPlayerPlayingAndAlive(back),
                    "the one behind was wounded: " + body.totalHealth());
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A slug is 9 on the part of its first victim it strikes: behind a vest exactly the twin's wound.
     * 独头弹对其第一名受害者的击中部位造成 9 点：隔着防弹衣，伤势与孪生玩家完全相同。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSlugIsNineOnThePartItStrikes(TestContext context) {
        Round round = new Round(context, "slug");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            ServerPlayerEntity twin = round.enlist("twin", WatheRoles.CIVILIAN, ALOFT.up(4));
            round.begin(true);
            aim(shooter, round.feet, 4.0, CHEST_UP);
            float[] slug = pelletsOn(shooter, victim, List.of(DoubleBarrelShotgunItem.slugAim(shooter)),
                    HunterRules.SLUG_SHOT_DAMAGE);
            check(Arrays.equals(slug, amounts(0, 9, 0, 0, 0, 0, 0, 0, 0)), "the slug on the chest: " + Arrays.toString(slug));
            ItemStack vest = wearVest(victim);
            ItemStack twinVest = wearVest(twin);
            fireShotgun(shooter, true);
            BodyDamageService.damageEachPartThroughArmor(twin, slug, twin.getDamageSources().playerAttack(shooter),
                    shooter, GameConstants.DeathReasons.GUN, () -> {
                    });
            checkPool(BodyHealthComponent.KEY.get(victim), "a slug on a chest behind a vest",
                    values(BodyHealthComponent.KEY.get(twin)));
            check(vest.getDamage() == twinVest.getDamage(), "the vest wore " + vest.getDamage());
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(), "a wound killed");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A Saint's double-barrel stays off the pool, as her revolver does (owner 2026-11-28: her gun never kills, every hit
     * roots and makes the victim glow): a slug at the leg, a wound on the pool, leaves the body whole, kills nobody,
     * and roots the victim and makes them glow through the shotgun's own kill call.
     * 圣徒的双管猎枪与她的左轮一样不进入血量池（所有者 2026-11-28：她的枪永不杀人，每次命中都让受害者被禁锢并发光）：射向腿部的
     * 独头弹（在血量池上是伤势）让身体保持完好、不杀死任何人，并经由猎枪自己的击杀调用禁锢受害者、使其发光。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSaintsShotgunRootsAndStaysOffThePool(TestContext context) {
        Round round = new Round(context, "saint_shotgun");
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", SparkDlcRoles.saint(), ALOFT);
            ServerPlayerEntity victim = round.victim("victim");
            round.begin(true);
            aim(shooter, round.feet, 4.0, LEG_UP);
            float[] slug = pelletsOn(shooter, victim, List.of(DoubleBarrelShotgunItem.slugAim(shooter)),
                    HunterRules.SLUG_SHOT_DAMAGE);
            check(slug[BodyPart.LEFT_LEG.ordinal()] + slug[BodyPart.RIGHT_LEG.ordinal()] == HunterRules.SLUG_SHOT_DAMAGE,
                    "the slug strikes a leg, a wound on the pool: " + Arrays.toString(slug));
            fireShotgun(shooter, true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(body.totalHealth() == BodyHealthRules.TOTAL_MAX, "a Saint's slug leaves the pool whole: " + body.totalHealth());
            check(GameFunctions.isPlayerPlayingAndAlive(victim) && round.kills().isEmpty(),
                    "a Saint's slug kills nobody: " + round.kills());
            check(HunterPlayerComponent.KEY.get(victim).isRooted(), "a Saint's slug roots the victim");
            check(victim.hasStatusEffect(StatusEffects.GLOWING), "a Saint's slug makes the victim glow");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Shots / 射击 ----

    /**
     * Mode parity (2026-12-03): a gun is ONE attack through {@code Attacks.strike} in both modes, its pierce declared
     * once and spent by the same arithmetic. With scripted layers that answer in both modes as a converted shield does
     * ({@link ScriptedLayers}), the Savior's pistol pierces nine and the tenth takes it whole, so twelve layers keep two
     * and nine let it kill; the Bandit's long barrel with a PS12B pierces two and the third takes it whole, so five keep
     * two and two let it kill. Classic mode spends exactly the layers the pool spends, and the attack the layers see
     * in classic mode is the gun's declared one (its pierce, its origin, its own death-reason object, its shooter), not
     * an implicit kill call (no origin, no pierce).
     * 模式互通（2026-12-03）：一把枪在两种模式下都是经 {@code Attacks.strike} 的<b>一次</b>攻击，穿透只声明一次，并以同一套算术
     * 花费。使用在两种模式下都像已转换护盾那样作答的脚本层（{@link ScriptedLayers}）：救世主手枪击穿九层、第十层把它整个接下，因此
     * 十二层剩两层，九层则让它致死；强盗的长枪管配 PS12B 击穿两层、第三层把它整个接下，因此五层剩两层，两层则让它致死。原模式花掉的层数
     * 与血量池完全相同，且原模式下这些层看到的攻击就是枪声明的那次（其穿透、来源位置、自己的死因对象与射手），而非隐式的击杀调用
     * （没有来源位置，也没有穿透）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSaviorAndTheBanditSpendTheSameLayersInBothModes(TestContext context) {
        Round round = new Round(context, "layer_parity");
        ServerPlayerEntity victim = null;
        try {
            ServerPlayerEntity shooter = round.enlist("shooter", WatheRoles.CIVILIAN, ALOFT);
            victim = round.enlist("victim", WatheRoles.KILLER, VICTIM_BLOCK);
            round.feet = victim.getPos();
            round.begin(false);
            for (boolean healthMode : new boolean[] {false, true}) {
                round.mode.setEnabled(healthMode);
                String where = healthMode ? " on the pool" : " in classic mode";

                shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.saviorPistol()));
                aim(shooter, round.feet, 3.0, CHEST_UP);
                ScriptedLayers.give(victim, SaviorRules.KILL_SETTLEMENTS + 2);
                saviorShot(shooter, victim);
                check(ScriptedLayers.left(victim) == 2 && GameFunctions.isPlayerPlayingAndAlive(victim)
                                && round.kills().isEmpty(),
                        "the Savior's pistol pierced nine of twelve layers and the tenth took it" + where + ": left "
                                + ScriptedLayers.left(victim));
                checkSeen(victim, SaviorRules.KILL_SETTLEMENTS, healthMode, SaviorRules.SHIELD_LAYERS_PIERCED,
                        SaviorRules.PISTOL_DEATH_REASON, shooter, "the Savior's pistol" + where);
                ScriptedLayers.give(victim, SaviorRules.SHIELD_LAYERS_PIERCED);
                saviorShot(shooter, victim);
                check(ScriptedLayers.left(victim) == 0, "the Savior's pistol pierced all nine" + where);
                round.checkKilled(victim, shooter, SaviorRules.PISTOL_DEATH_REASON);
                round.revive(victim);

                ItemStack gun = bandit(shooter, BanditAttachment.LONG_BARREL, BanditAmmo.PS12B);
                int pierce = BanditRevolverRules.shieldLayersPierced(BanditAttachment.LONG_BARREL, BanditAmmo.PS12B);
                check(pierce == 2, "a long barrel and a PS12B pierce two layers");
                aim(shooter, round.feet, 3.0, CHEST_UP);
                ScriptedLayers.give(victim, 5);
                BanditRevolverShotService.handle(shooter, victim.getId());
                check(ScriptedLayers.left(victim) == 2 && GameFunctions.isPlayerPlayingAndAlive(victim)
                                && round.kills().isEmpty(),
                        "the Bandit's shot pierced two of five layers and the third took it" + where + ": left "
                                + ScriptedLayers.left(victim));
                checkSeen(victim, pierce + 1, healthMode, pierce, GameConstants.DeathReasons.GUN, shooter,
                        "the Bandit's revolver" + where);
                shooter.getItemCooldownManager().remove(gun.getItem());
                bandit(shooter, BanditAttachment.LONG_BARREL, BanditAmmo.PS12B);
                ScriptedLayers.give(victim, pierce);
                BanditRevolverShotService.handle(shooter, victim.getId());
                check(ScriptedLayers.left(victim) == 0, "the Bandit's shot pierced both layers" + where);
                round.checkKilled(victim, shooter, GameConstants.DeathReasons.GUN);
                round.revive(victim);
                shooter.getItemCooldownManager().remove(gun.getItem());
            }
        } finally {
            if (victim != null) {
                ScriptedLayers.clear(victim);
            }
            round.restore();
        }
        context.complete();
    }

    /**
     * The scripted layers of {@code victim} answered {@code count} attacks, each the gun's declared one in the mode
     * under test: classic mode's kill call carries the declared pierce, origin, death-reason object and shooter.
     * {@code victim} 的脚本层作答了 {@code count} 次攻击，每次都是枪在所测模式下声明的那次：原模式的击杀调用带有声明的穿透、来源位置、
     * 死因对象与射手。
     */
    private static void checkSeen(ServerPlayerEntity victim, int count, boolean healthMode, int pierce,
                                  Identifier reason, ServerPlayerEntity shooter, String what) {
        List<ScriptedLayers.Seen> seen = ScriptedLayers.seen(victim);
        check(seen.size() == count, what + ": the layers answered " + seen.size() + " asks, not " + count);
        for (ScriptedLayers.Seen ask : seen) {
            check(ask.classic() == !healthMode && ask.pierce() == pierce && ask.origin() != null
                            && ask.reason() == reason && ask.killer() == shooter,
                    what + " is the gun's declared attack: " + ask);
        }
    }

    /**
     * Puts a Bandit's revolver in the shooter's main hand with {@code barrel} fitted and {@code rounds} chambered.
     * 把装有 {@code barrel}、已上膛 {@code rounds} 的强盗改装左轮放到射手主手。
     */
    private static ItemStack bandit(ServerPlayerEntity shooter, @Nullable BanditAttachment barrel, BanditAmmo... rounds) {
        ItemStack gun = shooter.getMainHandStack();
        if (!BanditRevolverItem.isRevolver(gun)) {
            gun = new ItemStack(SparkDlcItems.banditRevolver());
            shooter.setStackInHand(Hand.MAIN_HAND, gun);
        }
        List<Integer> codes = Arrays.stream(rounds).map(BanditAmmo::code).toList();
        BanditRevolverItem.write(gun, new BanditRevolverState(barrel == null ? 0 : barrel.code(), 0, 0, codes,
                List.of()));
        return gun;
    }

    /** The Savior's pistol packet of {@code shooter} at {@code target}, through its server handler. / 射手对目标的救世主手枪数据包，经其服务端处理器。 */
    private static void saviorShot(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        shooter.getItemCooldownManager().remove(SparkDlcItems.saviorPistol());
        try {
            Method shoot = SaviorPistolService.class.getDeclaredMethod("shoot", ServerPlayerEntity.class, int.class);
            shoot.setAccessible(true);
            shoot.invoke(null, shooter, target.getId());
        } catch (InvocationTargetException failure) {
            throw failure.getCause() instanceof RuntimeException runtime ? runtime
                    : new GameTestException("the Savior's pistol failed: " + failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot reach the Savior's pistol handler: " + failure);
        }
    }

    /**
     * One shot of a fresh double-barrel loaded with one buckshot shell or slug, through the item's server
     * {@code use}. / 一把新装一发霰弹或独头弹的双管猎枪，经物品的服务端 {@code use} 打出一枪。
     */
    private static void fireShotgun(ServerPlayerEntity shooter, boolean slug) {
        Item item = SparkDlcItems.doubleBarrelShotgun();
        shooter.getItemCooldownManager().remove(item);
        ItemStack shotgun = new ItemStack(item);
        shooter.setStackInHand(Hand.MAIN_HAND, shotgun);
        ItemStack shell = new ItemStack(slug ? SparkDlcItems.doubleBarrelSlug() : SparkDlcItems.doubleBarrelShell());
        check(DoubleBarrelShotgunItem.tryReload(shooter, shotgun, shell), "the shotgun took a shell");
        shotgun.getItem().use(shooter.getServerWorld(), shooter, Hand.MAIN_HAND);
        check(shooter.getItemCooldownManager().isCoolingDown(item), "the shotgun fired");
    }

    /**
     * What the shot of {@code aims} lands on {@code victim}, by the server's own pick and part query: {@code perRay} on
     * the part each ray that enters the victim's lag-compensated volumes strikes.
     * {@code aims} 这一枪落在 {@code victim} 身上的内容，按服务端自身的选取与部位查询：进入受害者延迟补偿体积的每条射线，在其击中的
     * 部位上各 {@code perRay}。
     */
    private static float[] pelletsOn(ServerPlayerEntity shooter, ServerPlayerEntity victim,
                                     List<DoubleBarrelShotgunItem.Aim> aims, float perRay) {
        float[] amounts = new float[BodyPart.values().length];
        for (DoubleBarrelShotgunItem.Aim aim : aims) {
            if (HitscanLagRules.entryDistanceSquared(aim.eye(), aim.end(),
                    PlayerHitboxHistory.hitVolumes(shooter, victim, 0.1)) >= 0.0) {
                amounts[BodyHitboxes.resolve(shooter, victim, aim.eye(), aim.end()).part().ordinal()] += perRay;
            }
        }
        return amounts;
    }

    // ---- Scheduled punishments / 延后执行的惩罚 ----

    /**
     * How many custom punishments of the test listener {@code shot} scheduled; they are cancelled. The listener
     * answers first, for the shooter of {@link #customFor} only.
     * {@code shot} 安排了多少次测试监听器的自定义惩罚；这些惩罚会被取消。该监听器最先作答，且只针对 {@link #customFor} 的射手。
     */
    private static int customPunishments(Runnable shot) {
        listenForPunishments();
        lastCustom = null;
        List<Scheduler.ScheduledTask> before = tasks();
        shot.run();
        ShouldPunishGunShooter.PunishResult custom = lastCustom;
        return custom == null ? 0 : cancelNew(before, captured -> contains(captured, custom));
    }

    /** How many tasks {@code action} scheduled whose action captured what {@code test} accepts; they are cancelled. / 动作安排的、其捕获内容被 test 接受的任务数；这些任务会被取消。 */
    private static int scheduledCapturing(Runnable action, Predicate<List<Object>> test) {
        List<Scheduler.ScheduledTask> before = tasks();
        action.run();
        return cancelNew(before, test);
    }

    private static int cancelNew(List<Scheduler.ScheduledTask> before, Predicate<List<Object>> test) {
        int count = 0;
        for (Scheduler.ScheduledTask task : tasks()) {
            if (before.stream().noneMatch(old -> old == task) && test.test(captured(task))) {
                task.cancel();
                count++;
            }
        }
        return count;
    }

    @SuppressWarnings("unchecked")
    private static List<Scheduler.ScheduledTask> tasks() {
        try {
            Field tasks = Scheduler.class.getDeclaredField("TASKS");
            tasks.setAccessible(true);
            return List.copyOf((List<Scheduler.ScheduledTask>) tasks.get(null));
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's scheduler: " + failure);
        }
    }

    /** The values the task's action captured (a lambda's fields). / 任务动作捕获的值（lambda 的字段）。 */
    private static List<Object> captured(Scheduler.ScheduledTask task) {
        try {
            Field actionField = Scheduler.ScheduledTask.class.getDeclaredField("action");
            actionField.setAccessible(true);
            Object action = actionField.get(task);
            List<Object> values = new ArrayList<>();
            for (Field field : action.getClass().getDeclaredFields()) {
                field.setAccessible(true);
                values.add(field.get(action));
            }
            return values;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return List.of();
        }
    }

    private static boolean contains(List<Object> values, Object wanted) {
        return values.stream().anyMatch(value -> value == wanted);
    }

    private static synchronized void listenForPunishments() {
        if (!punishListening) {
            punishListening = true;
            ShouldPunishGunShooter.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
            ShouldPunishGunShooter.EVENT.register(FIRST, (shooter, victim) -> {
                if (customFor != null && victim == customFor) {
                    lastCustom = ShouldPunishGunShooter.PunishResult.custom(() -> {
                    });
                    return lastCustom;
                }
                return null;
            });
        }
    }

    // ---- Players and the round / 玩家与对局 ----

    /** A fresh Bodyguard vest worn on the chest. / 穿在胸甲栏的一件全新防弹衣。 */
    private static ItemStack wearVest(ServerPlayerEntity player) {
        ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
        player.equipStack(EquipmentSlot.CHEST, vest);
        return vest;
    }

    /** The Democracy Shield in the main hand, raised long enough to block, with a full bar. / 主手的民主盾牌，举起足够久可格挡，体力满。 */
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

    /** See {@code ShieldHitGameTest#setUseTicks}. / 见 {@code ShieldHitGameTest#setUseTicks}。 */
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
     * Puts the shooter's eyes {@code distance} south of a victim standing at {@code feet}, two pixels off its axis,
     * looking north and pitched so that the look passes the body axis {@code targetUp} above the soles.
     * 把射手的眼睛放在站于 {@code feet} 处的受害者以南 {@code distance} 处、偏离其轴线两个像素，朝北看，并调整俯仰角，使视线在脚底
     * 以上 {@code targetUp} 处穿过身体轴线。
     */
    private static void aim(ServerPlayerEntity shooter, Vec3d feet, double distance, double targetUp) {
        double eyeUp = shooter.getStandingEyeHeight();
        Vec3d eyes = new Vec3d(feet.x + 2 * PX, feet.y + eyeUp, feet.z + distance);
        shooter.setPosition(eyes.x, eyes.y - eyeUp, eyes.z);
        shooter.setYaw(NORTH);
        shooter.setHeadYaw(NORTH);
        shooter.bodyYaw = NORTH;
        // A positive pitch looks down. / 俯仰角为正表示向下看。
        shooter.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, distance)));
        check(shooter.getEyePos().distanceTo(eyes) < 1.0e-6, "the shooter's eyes are where the test put them");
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

    /**
     * A faked running round (see {@code BlastBodyDamageGameTest.Round}); every player is in the world, since the guns
     * find their targets by entity id.
     * 伪造的进行中对局（见 {@code BlastBodyDamageGameTest.Round}）；每名玩家都在世界中，因为枪械按实体 id 查找目标。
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
        private final boolean pvpBefore;
        private final List<ServerPlayerEntity> members = new ArrayList<>();
        private final List<Role> roles = new ArrayList<>();
        private final List<ServerPlayerEntity> joined = new ArrayList<>();
        private final List<Vec3d> spots = new ArrayList<>();
        /** Where the first victim stands. / 第一名受害者站立的位置。 */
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
            pvpBefore = world.getServer().isPvpEnabled();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            startRecording();
        }

        /** The civilian victim, at the test's victim block. / 平民受害者，位于测试的受害者方块。 */
        ServerPlayerEntity victim(String who) {
            ServerPlayerEntity player = enlist(who, WatheRoles.CIVILIAN, VICTIM_BLOCK);
            feet = spots.get(joined.indexOf(player));
            return player;
        }

        /** A fresh player of the round, standing on {@code block} and in the world. / 本局的一名新玩家，站在 {@code block} 上并位于世界中。 */
        ServerPlayerEntity enlist(String who, Role role, BlockPos block) {
            ServerPlayerEntity player = newPlayer(context, name + "_" + who);
            spots.add(stand(context, player, block));
            check(world.spawnEntity(player) && world.getEntityById(player.getId()) == player, who + " is in the world");
            joined.add(player);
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
         * Exactly one death was committed since the last check: {@code victim}'s, by {@code killer}, with the very
         * {@code reason} object. / 自上次检查以来恰好落定了一次死亡：{@code victim} 的死亡，凶手为 {@code killer}，死因就是
         * {@code reason} 这个对象本身。
         */
        void checkKilled(ServerPlayerEntity victim, ServerPlayerEntity killer, Identifier reason) {
            check(KILLS.size() == 1, "one death is committed: " + KILLS);
            Kill kill = KILLS.get(0);
            check(kill.victim() == victim && kill.killer() == killer, "the death is " + kill);
            check(kill.reason() == reason, "the death reason is not the weapon's own object: " + kill.reason());
            check(!GameFunctions.isPlayerPlayingAndAlive(victim), "the victim is dead");
            KILLS.clear();
        }

        /** Brings a dead player back into the round, whole and where it stood. / 让死亡的玩家回到对局，状态完整并站回原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(spots.get(joined.indexOf(player)));
            BodyHealthComponent.KEY.get(player).restoreAll();
            KILLS.clear();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            Vec3d spot = spots.get(joined.indexOf(player));
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(spot, spot).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : joined) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                player.remove(Entity.RemovalReason.DISCARDED);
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
                    if (takeAlongWhen != null && victim == takeAlongWhen && takeAlong != null) {
                        ServerPlayerEntity along = takeAlong;
                        takeAlong = null;
                        takeAlongWhen = null;
                        GameFunctions.killPlayer(along, true, null, TAKEN_ALONG);
                    }
                }
            });
        }
        recording = true;
        KILLS.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        KILLS.clear();
        ASKED.clear();
        POOL_ASKED.clear();
    }

    /**
     * A {@code KillPlayer.BEFORE} listener ahead of every other, registered once: while a round is open it records
     * every kill Wathe is asked to make, and cancels each kill of {@link #spareFor}.
     * 排在所有其他监听器之前的 {@code KillPlayer.BEFORE} 监听器，只注册一次：对局打开期间记录 Wathe 被要求执行的每一次击杀，
     * 并取消 {@link #spareFor} 的每一次击杀。
     */
    private static synchronized void listenBeforeKills() {
        if (!beforeListening) {
            beforeListening = true;
            KillPlayer.BEFORE.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
            KillPlayer.BEFORE.register(FIRST, (victim, killer, reason) -> {
                if (!recording) {
                    return null;
                }
                ASKED.add(new Kill(victim, killer, reason));
                POOL_ASKED.put(victim.getUuid(), BodyHealthComponent.KEY.get(victim).totalHealth());
                return spareFor != null && victim == spareFor ? KillPlayer.KillResult.cancel() : null;
            });
        }
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-gun-body-" + name).getBytes(StandardCharsets.UTF_8));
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

    private static float[] amounts(float head, float chest, float abdomen, float leftArm, float rightArm,
                                   float leftLeg, float rightLeg, float leftFoot, float rightFoot) {
        return new float[] {head, chest, abdomen, leftArm, rightArm, leftLeg, rightLeg, leftFoot, rightFoot};
    }

    private static int[] values(BodyHealthComponent body) {
        int[] values = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            values[part.ordinal()] = body.health(part);
        }
        return values;
    }

    private static int total(int[] values) {
        return Arrays.stream(values).sum();
    }

    private static float total(float[] values) {
        float sum = 0.0F;
        for (float value : values) {
            sum += value;
        }
        return sum;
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
