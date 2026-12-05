package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStanceComponent;
import dev.caecorthus.sparkdlc.item.ninja.NinjaKnifeBlade;
import dev.caecorthus.sparkdlc.item.ninja.NinjaKnifeItem;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish.SwordfishStabService;
import dev.caecorthus.sparkdlc.role.civilian.knight.CrossSwordStabService;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaKnifeLoadoutService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaKnifeRules;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaKnifeService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenLoadoutService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenMarkPlayerComponent;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.AllowPlayerPunching;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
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
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The four blades wired into the blade mechanic after the Wathe knife (owner, 2026-11-30): the Kunai, the Vendetta
 * knife, the Cross Sword and the Swordfish, each through its own real server path (the Kunai's {@code use}, the
 * Vendetta's, the Cross Sword's and the Swordfish's stab handlers), with health mode on and off. Checked for each:
 * the part struck, the damage through armour, a lethal blow that kills with the weapon's own death reason, a wound
 * that costs nothing and punishes nobody, a shield that absorbs the whole blow and costs what a kill costs, and that
 * with health mode off the weapon kills outright as before. None of these weapons pierces a shield. Since the owner's
 * rule of 2026-12-03 also: a stance of the Swordfish, the Vendetta knife or the Cross Sword takes three stabs and,
 * since a kill with these three costs no cooldown, costs none itself; the always-ready Kunai has no such limit.
 *
 * <p>The harness is that of {@code KnifeBladeGameTest}: real server players that never join, a faked running round,
 * one server task per test and a {@code finally} that puts every global back; the victim is put into the world for
 * the server's own targeting, and the attacker's stance is ticked by calling the component's {@code serverTick()}.
 * The Cross Sword's stab handler and the duel's start are package-private and reached by reflection.</p>
 *
 * 继 Wathe 小刀之后接入刀刃机制的四把刀（所有者，2026-11-30）：苦无、复仇刀、十字剑与剑鱼，各自经由其真实的服务端路径（苦无的
 * {@code use}，复仇刀、十字剑与剑鱼的刺击处理器），血量模式开启与关闭两种情况。逐一检验：击中的部位、经过护甲的伤害、以武器
 * 自身死因击杀的致命一击、不付出任何代价也不惩罚任何人的伤势、整个吸收这一击并付出击杀代价的护盾，以及血量模式关闭时武器照旧
 * 直接击杀。这些武器都不穿透护盾。依所有者 2026-12-03 的规则还检验：剑鱼、复仇刀或十字剑的一次架势只能刺三刀，且由于用这三把刀
 * 击杀不付冷却，架势本身也不付；随时可刺的苦无没有这一限制。
 *
 * <p>测试支架沿用 {@code KnifeBladeGameTest}：从未加入的真实服务端玩家、伪造的进行中对局、每个测试一个服务器任务，并在
 * {@code finally} 中恢复所有全局状态；受害者在测试期间被放入世界以供服务端自身选靶，攻击者的架势通过调用组件的
 * {@code serverTick()} 推进。十字剑的刺击处理器与决斗的开始是包内可见的，通过反射调用。</p>
 */
public final class BladeWeaponsGameTest implements FabricGameTest {
    private static final double PX = 1.875 / 32.0;
    private static final double STRIKE_DISTANCE = 2.0;
    private static final float VICTIM_YAW = 90.0F;
    private static final float STRIKER_YAW = -90.0F;
    private static final double CHEST_UP = 20 * PX;
    private static final double HEAD_UP = 28 * PX;
    private static final double LEG_UP = 6 * PX;
    private static final int WHOLE = BodyHealthRules.TOTAL_MAX;

    /**
     * The four profiles: registered, the owner's numbers, the death-reason constants themselves, who is always ready
     * (the Kunai only) and each windup; the Vendetta knife names its own wielder (Wathe records her dead).
     * 四个配置：已登记、所有者的数值、死因常量本身、谁随时可刺（只有苦无）以及各自的前摇；复仇刀自行说明持用者（Wathe 把她记为死亡）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFourBladesAreRegisteredWithTheOwnersNumbers(TestContext context) {
        BladeProfile kunai = NinjaKnifeBlade.PROFILE;
        BladeProfile vendetta = VendettaKnifeService.PROFILE;
        BladeProfile cross = CrossSwordStabService.PROFILE;
        BladeProfile fish = SwordfishStabService.PROFILE;
        check(BladeProfiles.of(new ItemStack(SparkDlcItems.ninjaKnife())) == kunai
                        && BladeProfiles.of(new ItemStack(SparkDlcItems.vendettaKnife())) == vendetta
                        && BladeProfiles.of(new ItemStack(SparkDlcItems.crossSword())) == cross
                        && BladeProfiles.of(new ItemStack(SparkDlcItems.swordfish())) == fish,
                "each blade's stack finds its own profile");
        check(MeleeAttackDamage.of(new ItemStack(SparkDlcItems.ninjaKnife())) == 0.2F
                        && kunai.stabDamage() == 10.0F && kunai.reach() == NinjaKnifeItem.MAX_RANGE
                        && BodyDamageRules.fromVanilla(kunai.stabDamage()) == 100,
                "the Kunai: 0.2 / 10, reach 4");
        check(MeleeAttackDamage.of(new ItemStack(SparkDlcItems.vendettaKnife())) == 0.1F
                        && vendetta.stabDamage() == 7.0F && vendetta.reach() == 3.0,
                "the Vendetta knife: 0.1 / 7");
        check(MeleeAttackDamage.of(new ItemStack(SparkDlcItems.crossSword())) == 0.5F
                        && cross.stabDamage() == 12.0F && cross.reach() == 3.0,
                "the Cross Sword: 0.5 / 12");
        check(MeleeAttackDamage.of(new ItemStack(SparkDlcItems.swordfish())) == 0.1F
                        && fish.stabDamage() == 7.0F && fish.reach() == 3.0,
                "the Swordfish: 0.1 / 7");
        check(kunai.deathReason() == SparkDlcDeathReasons.NINJA_KNIFE_KILL
                        && vendetta.deathReason() == GameConstants.DeathReasons.KNIFE
                        && cross.deathReason() == GameConstants.DeathReasons.KNIFE
                        && fish.deathReason() == SparkDlcDeathReasons.SWORDFISH_STAB,
                "each blade kills with the very death-reason object it always did");
        check(kunai.alwaysReady(null) && !vendetta.alwaysReady(null) && !cross.alwaysReady(null)
                        && !fish.alwaysReady(null),
                "only the Kunai stabs without a stance");
        check(kunai.windupTicks(null, ItemStack.EMPTY) <= 0
                        && vendetta.windupTicks(null, ItemStack.EMPTY) == VendettaKnifeRules.MINIMUM_HOLD_TICKS
                        && vendetta.windupTicks(null, ItemStack.EMPTY) == 10
                        && cross.windupTicks(null, ItemStack.EMPTY) == 11
                        && fish.windupTicks(null, ItemStack.EMPTY) == 11,
                "windups: the Kunai none, the Vendetta knife her own 10, the Cross Sword and the Swordfish 11");
        check(!kunai.sharpensInstantly(null) && !vendetta.sharpensInstantly(null) && !cross.sharpensInstantly(null)
                        && !fish.sharpensInstantly(null),
                "nobody sharpens these four at once");
        context.complete();
    }

    // ---- The Kunai / 苦无 ----

    /**
     * The Kunai with health mode off is today's: the use key kills outright with {@code sparkdlc:ninja_knife_kill}
     * and pays the 30 s cooldown. With it on, the use key stabs at once (no stance) for 100 body points on the part
     * the look strikes: a leg is emptied and the rest overflows, the blow costs nothing; a second stab in the same
     * server tick is dropped; a stab at the head kills with the Kunai's reason and pays the cooldown.
     * 血量模式关闭时的苦无与现在相同：使用键直接以 {@code sparkdlc:ninja_knife_kill} 击杀并付出 30 秒冷却。开启时，使用键立刻刺出
     * （没有架势），对视线击中的部位造成 100 点部位伤害：一条腿被打空、其余溢出，这一击不付出任何代价；同一服务端刻内的第二刺
     * 被丢弃；刺中头部则以苦无的死因击杀并付出冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKunaiStabsAtOnceAndPaysItsCooldownOnlyForAKill(TestContext context) {
        Round round = new Round(context, "kunai", SparkDlcItems::ninjaKnife);
        try {
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.join();
            aim(round.attacker, round.feet, LEG_UP);
            round.use(Hand.MAIN_HAND);
            check(round.dead(round.victim), "with health mode off one Kunai stab is one kill");
            round.checkBody(round.victim, SparkDlcDeathReasons.NINJA_KNIFE_KILL);
            check(round.cooling(), "with health mode off the Kunai pays its cooldown");
        } finally {
            round.restore();
        }

        Round on = new Round(context, "kunai_on", SparkDlcItems::ninjaKnife);
        try {
            on.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            on.join();
            aim(on.attacker, on.feet, LEG_UP);
            on.use(Hand.MAIN_HAND);
            check(on.body.totalHealth() == WHOLE - 100 && on.legEmptied() && on.body.health(BodyPart.CHEST) > 0,
                    "a Kunai stab at a leg takes 100 points and empties the leg: " + Arrays.toString(values(on.body)));
            check(!on.dead(on.victim) && !on.cooling() && !on.stance.isActive(),
                    "a wound kills nobody, starts no cooldown and raises no stance");
            on.use(Hand.MAIN_HAND);
            check(on.body.totalHealth() == WHOLE - 100, "a second stab in the same server tick is dropped");

            on.stance.serverTick();
            aim(on.attacker, on.feet, HEAD_UP);
            on.use(Hand.MAIN_HAND);
            check(on.dead(on.victim), "a Kunai stab at the head kills");
            on.checkBody(on.victim, SparkDlcDeathReasons.NINJA_KNIFE_KILL);
            check(on.cooling(), "the lethal stab pays the 30 s cooldown");
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * The Kunai through armour, from the off hand, absorbed by a shield, and its plain click. Behind a whole vest 10
     * vanilla points keep 1 − (20 − 10 / 4.25) / 25 ≈ 0.294 of the chest's 100: 29 points, the vest wearing 10. The
     * off hand stabs as it always could. Psycho armour takes a lethal stab whole: nobody dies, the pool is whole,
     * the cooldown is paid. A plain click with the Kunai is 2 points; one that empties the chest kills with the
     * Kunai's reason and pays the cooldown.
     * 苦无经过护甲、从副手刺出、被护盾吸收，以及它的普通左键。隔着完好的防弹衣，10 点原版伤害保留胸部 100 点中的
     * 1 − (20 − 10 / 4.25) / 25 ≈ 0.294：29 点，防弹衣损耗 10。副手一如既往地可以刺出。狂暴护甲整个吸收致命一刺：无人死亡、血量池
     * 完好、付出冷却。手持苦无的普通左键为 2 点；打空胸部的一击以苦无的死因击杀并付出冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKunaiThroughArmourFromTheOffHandAgainstAShieldAndItsClick(TestContext context) {
        Round armour = new Round(context, "kunai_vest", SparkDlcItems::ninjaKnife);
        try {
            armour.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            armour.join();
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            armour.victim.equipStack(EquipmentSlot.CHEST, vest);
            aim(armour.attacker, armour.feet, CHEST_UP);
            armour.use(Hand.MAIN_HAND);
            int chest = armour.body.health(BodyPart.CHEST);
            check(chest >= 85 - 30 && chest <= 85 - 28 && armour.body.totalHealth() == WHOLE - (85 - chest),
                    "a Kunai stab at the chest behind a vest takes about 29 points: " + Arrays.toString(values(armour.body)));
            check(vest.getDamage() == 10, "the vest lost one durability per vanilla point: " + vest.getDamage());
            check(!armour.cooling() && !armour.dead(armour.victim), "a stab the vest softened costs nothing");
        } finally {
            armour.restore();
        }

        Round offHand = new Round(context, "kunai_offhand", () -> net.minecraft.item.Items.AIR);
        try {
            offHand.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            offHand.join();
            offHand.attacker.equipStack(EquipmentSlot.OFFHAND, new ItemStack(SparkDlcItems.ninjaKnife()));
            aim(offHand.attacker, offHand.feet, LEG_UP);
            offHand.use(Hand.OFF_HAND);
            check(offHand.body.totalHealth() == WHOLE - 100 && offHand.legEmptied() && !offHand.dead(offHand.victim),
                    "an off-hand Kunai stabs as before: " + Arrays.toString(values(offHand.body)));
        } finally {
            offHand.restore();
        }

        Round shield = new Round(context, "kunai_psycho", SparkDlcItems::ninjaKnife);
        try {
            shield.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            shield.join();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(shield.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            aim(shield.attacker, shield.feet, HEAD_UP);
            shield.use(Hand.MAIN_HAND);
            check(psycho.getArmour() == 0, "the psycho armour took the stab: " + psycho.getArmour());
            check(!shield.dead(shield.victim) && shield.body.totalHealth() == WHOLE,
                    "an absorbed stab kills nobody and leaves the pool whole");
            check(shield.cooling(), "an absorbed stab pays the cooldown");
        } finally {
            shield.restore();
        }

        Round click = new Round(context, "kunai_click", SparkDlcItems::ninjaKnife);
        try {
            click.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            click.world.getServer().setPvpEnabled(true);
            endJoinProtection(click.victim);
            aim(click.attacker, click.feet, CHEST_UP);
            click.attacker.attack(click.victim);
            checkPool(click.body, "a plain Kunai click at the chest", 35, 83, 70, 60, 60, 65, 65, 20, 20);
            check(!click.cooling(), "a click the victim survived starts no cooldown");
            click.body.setHealth(BodyPart.CHEST, 1);
            click.victim.timeUntilRegen = 0;
            click.attacker.attack(click.victim);
            check(click.dead(click.victim), "a click that empties the chest kills");
            click.checkBody(click.victim, SparkDlcDeathReasons.NINJA_KNIFE_KILL);
            check(click.cooling(), "a lethal click pays the Kunai's cooldown");
        } finally {
            click.restore();
        }
        context.complete();
    }

    // ---- The Swordfish / 剑鱼 ----

    /**
     * The Swordfish with health mode off is today's: a qualified release stabs, kills outright with
     * {@code sparkdlc:swordfish_stab}, consumes the fish, and a civilian who kills a civilian dies of it. With it on,
     * nothing stabs outside the stance; from it a stab at the chest takes 70 points, costs no fish and punishes
     * nobody; the lethal one consumes the fish, kills with the fish's reason, ends the stance, and only then is the
     * civilian attacker punished.
     * 血量模式关闭时的剑鱼与现在相同：合格的松手即刺出，以 {@code sparkdlc:swordfish_stab} 直接击杀，消耗剑鱼，平民杀平民则自己
     * 死亡。开启时，架势之外什么都刺不出；架势中刺向胸部的一刺造成 70 点伤害，不消耗剑鱼，也不惩罚任何人；致命的一刺消耗剑鱼、
     * 以剑鱼的死因击杀、结束架势，平民攻击者此时才受罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSwordfishIsSpentAndPunishesOnlyOnADeath(TestContext context) {
        Round off = new Round(context, "fish_off", SparkDlcItems::swordfish);
        try {
            off.begin(false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            off.join();
            check(!punchAllowed(off.attacker, off.victim) && !punchAllowed(off.attacker, off.attacker),
                    "with health mode off the fish punches nobody and has no shove, as before");
            aim(off.attacker, off.feet, CHEST_UP);
            off.release(11);
            SwordfishStabService.use(off.attacker, off.victim.getId());
            check(off.dead(off.victim), "with health mode off one Swordfish stab is one kill");
            off.checkBody(off.victim, SparkDlcDeathReasons.SWORDFISH_STAB);
            check(off.attacker.getMainHandStack().isEmpty(), "the fish is consumed");
            check(off.dead(off.attacker), "a civilian who killed a civilian dies of it");
        } finally {
            off.restore();
        }

        Round on = new Round(context, "fish_on", SparkDlcItems::swordfish);
        try {
            on.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            on.join();
            aim(on.attacker, on.feet, CHEST_UP);
            // A qualified server release that today's flow would accept, then no stance: the stance alone stands for
            // the release. / 一次按现有流程会被接受的合格服务端松手，随后没有架势：只有架势能代表松手。
            on.release(11);
            check(on.stance.isActive(), "a complete charge raises the stance at the release");
            BladeStance.end(on.attacker);
            SwordfishStabService.use(on.attacker, on.victim.getId());
            checkPool(on.body, "a Swordfish stab outside the stance", 35, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!on.attacker.getMainHandStack().isEmpty(), "a refused stab consumes nothing");
            on.stance.serverTick();

            on.sharpen(11);
            SwordfishStabService.use(on.attacker, on.victim.getId());
            checkPool(on.body, "a Swordfish stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!on.attacker.getMainHandStack().isEmpty() && on.stance.isActive(),
                    "a wound keeps the fish and the stance");
            check(!on.dead(on.attacker) && !on.dead(on.victim), "a wound punishes nobody");

            on.stance.serverTick();
            SwordfishStabService.use(on.attacker, on.victim.getId());
            check(on.dead(on.victim), "the second stab at the chest kills");
            on.checkBody(on.victim, SparkDlcDeathReasons.SWORDFISH_STAB);
            check(on.attacker.getMainHandStack().isEmpty(), "the lethal stab consumes the fish");
            check(!on.stance.isActive(), "the lethal stab ends the stance");
            check(on.dead(on.attacker), "the civilian who killed a civilian dies of it");
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * The Swordfish in the off hand (owner, 2026-12-01, the blade rule takes the off hand): with no blade in the main
     * hand the off-hand fish charges, raises the stance, stabs 70 from it with an off-hand swing, and is consumed by
     * the lethal stab, which ends the stance. With the fish in both hands the off-hand one is not even raised (the main
     * hand wins); with health mode off the off-hand fish is refused, as before.
     * 副手的剑鱼（所有者，2026-12-01，刀规则接入副手）：主手没有刀时，副手的剑鱼蓄力、举起架势、从架势中刺出 70 点并挥动副手，
     * 致命的一刺消耗剑鱼并结束架势。双手都持剑鱼时副手的那条根本举不起来（主手优先）；血量模式关闭时副手的剑鱼与以往一样被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSwordfishSharpensAndStabsFromTheOffHand(TestContext context) {
        Round on = new Round(context, "fish_off_hand", SparkDlcItems::swordfish);
        try {
            on.begin(false, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            on.join();
            aim(on.attacker, on.feet, CHEST_UP);
            ItemStack fish = on.attacker.getMainHandStack();
            on.attacker.getInventory().setStack(0, ItemStack.EMPTY);
            on.attacker.setStackInHand(Hand.OFF_HAND, fish);
            on.use(Hand.OFF_HAND);
            check(!on.attacker.isUsingItem(), "with health mode off the off-hand fish is refused, as before");

            on.mode.setEnabled(true);
            on.use(Hand.OFF_HAND);
            check(on.attacker.isUsingItem() && on.attacker.getActiveHand() == Hand.OFF_HAND,
                    "with health mode on the off-hand fish is raised");
            setUseTicks(on.attacker, 11);
            on.stance.serverTick();
            check(on.stance.isActive() && on.stance.ticksLeft() == BladeRules.STANCE_TICKS,
                    "the off-hand charge raises the stance");

            SwordfishStabService.use(on.attacker, on.victim.getId());
            checkPool(on.body, "an off-hand Swordfish stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(on.attacker.getOffHandStack() == fish && !fish.isEmpty() && on.stance.isActive(),
                    "a wound keeps the off-hand fish and the stance");
            check(on.attacker.preferredHand == Hand.OFF_HAND, "the off-hand stab swings the off hand");

            on.stance.serverTick();
            SwordfishStabService.use(on.attacker, on.victim.getId());
            check(on.dead(on.victim), "the second off-hand stab at the chest kills");
            on.checkBody(on.victim, SparkDlcDeathReasons.SWORDFISH_STAB);
            check(on.attacker.getOffHandStack().isEmpty(), "the lethal stab consumes the off-hand fish");
            check(!on.stance.isActive(), "the lethal stab ends the stance");
            check(!on.dead(on.attacker), "a civilian who killed a killer is not punished");

            // A fish in each hand: the main hand wins. / 双手各一条剑鱼：主手优先。
            on.attacker.getInventory().setStack(0, new ItemStack(SparkDlcItems.swordfish()));
            on.attacker.setStackInHand(Hand.OFF_HAND, new ItemStack(SparkDlcItems.swordfish()));
            on.stance.serverTick();
            on.use(Hand.OFF_HAND);
            check(!on.attacker.isUsingItem(), "with a fish in each hand the off-hand one is not raised");
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * The Swordfish through a vest (19 of the chest's 70, the vest wearing 7), absorbed by psycho armour (the fish is
     * spent, nobody dies, nobody is punished), and its plain click: 1 point, and a lethal civilian click on a
     * civilian consumes the fish and punishes like a stab.
     * 剑鱼隔着防弹衣（胸部 70 点中承受 19，防弹衣损耗 7）、被狂暴护甲吸收（剑鱼被消耗，无人死亡，无人受罚），以及它的普通左键：
     * 1 点；平民对平民的致命左键消耗剑鱼并像刺击一样受罚。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSwordfishThroughArmourAgainstAShieldAndItsClick(TestContext context) {
        Round armour = new Round(context, "fish_vest", SparkDlcItems::swordfish);
        try {
            armour.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            armour.join();
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            armour.victim.equipStack(EquipmentSlot.CHEST, vest);
            aim(armour.attacker, armour.feet, CHEST_UP);
            armour.sharpen(11);
            SwordfishStabService.use(armour.attacker, armour.victim.getId());
            checkPool(armour.body, "a Swordfish stab at the chest behind a vest", 35, 66, 70, 60, 60, 65, 65, 20, 20);
            check(vest.getDamage() == 7, "the vest lost " + vest.getDamage());
            check(!armour.attacker.getMainHandStack().isEmpty(), "a softened wound keeps the fish");
        } finally {
            armour.restore();
        }

        Round shield = new Round(context, "fish_psycho", SparkDlcItems::swordfish);
        try {
            shield.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            shield.join();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(shield.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            aim(shield.attacker, shield.feet, HEAD_UP);
            shield.sharpen(11);
            SwordfishStabService.use(shield.attacker, shield.victim.getId());
            check(psycho.getArmour() == 0, "the psycho armour took the stab: " + psycho.getArmour());
            check(!shield.dead(shield.victim) && shield.body.totalHealth() == WHOLE,
                    "an absorbed stab kills nobody and leaves the pool whole");
            check(shield.attacker.getMainHandStack().isEmpty(), "an absorbed stab costs the fish like a kill");
            check(!shield.dead(shield.attacker), "nobody died, so nobody is punished");
        } finally {
            shield.restore();
        }

        Round click = new Round(context, "fish_click", SparkDlcItems::swordfish);
        try {
            click.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            click.world.getServer().setPvpEnabled(true);
            endJoinProtection(click.victim);
            aim(click.attacker, click.feet, CHEST_UP);
            // Wathe's per-tick self-call grants the knife's shove; the fish pokes without it.
            // Wathe 每刻的自询问决定小刀的推击；剑鱼的戳击不带它。
            check(punchAllowed(click.attacker, click.victim) && !punchAllowed(click.attacker, click.attacker),
                    "the fish may poke a covered player but gets no knife shove");
            click.attacker.attack(click.victim);
            checkPool(click.body, "a plain Swordfish click at the chest", 35, 84, 70, 60, 60, 65, 65, 20, 20);
            check(!click.attacker.getMainHandStack().isEmpty() && !click.dead(click.attacker),
                    "a click the victim survived costs nothing and punishes nobody");
            click.body.setHealth(BodyPart.CHEST, 1);
            click.victim.timeUntilRegen = 0;
            click.attacker.attack(click.victim);
            check(click.dead(click.victim), "a click that empties the chest kills");
            click.checkBody(click.victim, SparkDlcDeathReasons.SWORDFISH_STAB);
            check(click.attacker.getMainHandStack().isEmpty(), "a lethal click consumes the fish");
            check(click.dead(click.attacker), "a civilian whose click killed a civilian dies of it");
        } finally {
            click.restore();
        }
        context.complete();
    }

    // ---- The Cross Sword / 十字剑 ----

    /**
     * The Cross Sword between the two duelists of a duel (owner 2026-12-02: it works only there). With health mode
     * off a qualified release stabs the duel target dead with Wathe's KNIFE reason. With it on, only from the stance:
     * 120 body points on a leg (emptied, the rest overflowing) are a wound; at the head the stab kills with the KNIFE
     * constant; behind a vest the chest takes about 38 of 120 and the vest wears 12; and a shield absorbs a lethal
     * stab whole. The duel reads no seat: the duel target stabs the Knight with a sword of its own, in both modes.
     * A duel blow never cools the sword.
     * 决斗双方之间的十字剑（所有者 2026-12-02：它只在那里有效）。血量模式关闭时，合格的松手以 Wathe 的 KNIFE 死因把决斗目标刺死。
     * 开启时只能从架势刺出：刺在腿上的 120 点部位伤害（腿被打空、其余溢出）只是伤势；刺中头部以 KNIFE 常量击杀；隔着防弹衣胸部
     * 承受 120 点中约 38 点，防弹衣损耗 12；护盾整个吸收致命一刺。决斗不读取席位：两种模式下，决斗目标都可以用自己的十字剑刺向
     * 骑士。决斗一击永不让十字剑冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCrossSwordInADuelNeverCoolsDown(TestContext context) {
        Round off = new Round(context, "cross_off", SparkDlcItems::crossSword);
        try {
            off.begin(false, SparkDlcRoles.knight(), WatheRoles.KILLER);
            off.join();
            off.duel(off.victim.getUuid());
            aim(off.attacker, off.feet, LEG_UP);
            off.release(11);
            crossSwordStab(off.attacker, off.victim);
            check(off.dead(off.victim), "with health mode off one Cross Sword stab is one kill");
            off.checkBody(off.victim, GameConstants.DeathReasons.KNIFE);
            check(!off.cooling(), "a duel blow never cools the sword");
        } finally {
            off.restore();
        }

        Round on = new Round(context, "cross_on", SparkDlcItems::crossSword);
        try {
            on.begin(true, SparkDlcRoles.knight(), WatheRoles.KILLER);
            on.join();
            on.duel(on.victim.getUuid());
            aim(on.attacker, on.feet, LEG_UP);
            // A qualified server release that today's flow would accept, then no stance.
            // 一次按现有流程会被接受的合格服务端松手，随后没有架势。
            on.release(11);
            check(on.stance.isActive(), "a complete charge raises the stance at the release");
            BladeStance.end(on.attacker);
            crossSwordStab(on.attacker, on.victim);
            check(on.body.totalHealth() == WHOLE, "a stab outside the stance does nothing");
            on.stance.serverTick();

            on.sharpen(11);
            crossSwordStab(on.attacker, on.victim);
            check(on.body.totalHealth() == WHOLE - 120 && on.legEmptied() && !on.dead(on.victim)
                            && on.stance.isActive(),
                    "a stab at a leg takes 120 points and is a wound: " + Arrays.toString(values(on.body)));
            on.stance.serverTick();
            aim(on.attacker, on.feet, HEAD_UP);
            crossSwordStab(on.attacker, on.victim);
            check(on.dead(on.victim), "a stab at the head kills the duel target");
            on.checkBody(on.victim, GameConstants.DeathReasons.KNIFE);
            check(!on.stance.isActive() && !on.cooling(), "the lethal stab ends the stance; a duel blow never cools");
        } finally {
            on.restore();
        }

        Round armour = new Round(context, "cross_vest", SparkDlcItems::crossSword);
        try {
            armour.begin(true, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            armour.join();
            armour.duel(armour.victim.getUuid());
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            armour.victim.equipStack(EquipmentSlot.CHEST, vest);
            aim(armour.attacker, armour.feet, CHEST_UP);
            armour.sharpen(11);
            crossSwordStab(armour.attacker, armour.victim);
            int chest = armour.body.health(BodyPart.CHEST);
            check(chest >= 85 - 39 && chest <= 85 - 37 && armour.body.totalHealth() == WHOLE - (85 - chest),
                    "a stab at the chest behind a vest takes about 38 points: " + Arrays.toString(values(armour.body)));
            check(vest.getDamage() == 12, "the vest lost " + vest.getDamage());
        } finally {
            armour.restore();
        }

        Round shield = new Round(context, "cross_psycho", SparkDlcItems::crossSword);
        try {
            shield.begin(true, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            shield.join();
            shield.duel(shield.victim.getUuid());
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(shield.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            aim(shield.attacker, shield.feet, HEAD_UP);
            shield.sharpen(11);
            crossSwordStab(shield.attacker, shield.victim);
            check(psycho.getArmour() == 0 && !shield.dead(shield.victim) && shield.body.totalHealth() == WHOLE,
                    "the psycho armour took the stab whole");
            check(!shield.stance.isActive() && !shield.cooling(),
                    "an absorbed duel stab ends the stance like a kill and still does not cool the sword");
        } finally {
            shield.restore();
        }

        // The duel reads no seat: the attacker is the duel's target here and the victim its Knight.
        // 决斗不读取席位：这里攻击者是决斗的目标，受害者是决斗的骑士。
        Round target = new Round(context, "cross_target_off", SparkDlcItems::crossSword);
        try {
            target.begin(false, WatheRoles.KILLER, SparkDlcRoles.knight());
            target.join();
            target.duel(target.victim.getUuid(), target.attacker.getUuid());
            aim(target.attacker, target.feet, LEG_UP);
            target.release(11);
            crossSwordStab(target.attacker, target.victim);
            check(target.dead(target.victim), "the duel target's own sword stabs the Knight");
            target.checkBody(target.victim, GameConstants.DeathReasons.KNIFE);
            check(!target.cooling(), "that is a duel blow: no cooldown");
        } finally {
            target.restore();
        }

        Round targetOn = new Round(context, "cross_target_on", SparkDlcItems::crossSword);
        try {
            targetOn.begin(true, WatheRoles.KILLER, SparkDlcRoles.knight());
            targetOn.join();
            targetOn.duel(targetOn.victim.getUuid(), targetOn.attacker.getUuid());
            aim(targetOn.attacker, targetOn.feet, LEG_UP);
            targetOn.sharpen(11);
            crossSwordStab(targetOn.attacker, targetOn.victim);
            check(targetOn.body.totalHealth() == WHOLE - 120 && targetOn.legEmptied() && !targetOn.dead(targetOn.victim),
                    "in health mode the duel target's stab at the Knight's leg is a 120-point wound: "
                            + Arrays.toString(values(targetOn.body)));
            targetOn.stance.serverTick();
            aim(targetOn.attacker, targetOn.feet, HEAD_UP);
            crossSwordStab(targetOn.attacker, targetOn.victim);
            check(targetOn.dead(targetOn.victim), "in health mode the duel target's stab at the head kills the Knight");
            targetOn.checkBody(targetOn.victim, GameConstants.DeathReasons.KNIFE);
            check(!targetOn.cooling(), "that is a duel blow: no cooldown");
        } finally {
            targetOn.restore();
        }
        context.complete();
    }

    /**
     * Outside a duel blow the Cross Sword stabs nobody (owner 2026-12-02, "只在双方决斗有效"), whatever the holder's
     * role: the gate reads the duel, never a role and never a seat of it (owner 2026-12-01). With no duel running a
     * civilian, a Knight and a killer alike deal no damage and get no cooldown, with health mode off (a qualified
     * release) and on (the stance may be raised, and its stab finds nobody). During a duel a duelist cannot hurt a
     * third player and a third player cannot hurt a duelist, whichever seat that duelist has. The gates that stay
     * inside the duel: a cooling sword, and a holder who is not alive.
     * 不构成决斗一击时，十字剑刺不中任何人（所有者 2026-12-02，“只在双方决斗有效”），与持有者的职业无关：门槛读取的是决斗，从不
     * 读取职业，也不读取决斗中的席位（所有者 2026-12-01）。没有决斗时，平民、骑士与杀手一样造成不了伤害，也不会进入冷却——血量
     * 模式关闭（合格的松手）与开启（可以举起架势，但这一刺找不到任何人）皆然。决斗进行中，决斗者伤不了第三人，第三人也伤不了决斗者，
     * 无论那名决斗者坐在哪个席位。决斗之内保留下来的门槛：冷却中的剑，以及不再存活的持有者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCrossSwordStabsOnlyTheOtherDuelist(TestContext context) {
        List<Role> holders = List.of(WatheRoles.CIVILIAN, SparkDlcRoles.knight(), WatheRoles.KILLER);
        for (int index = 0; index < holders.size(); index++) {
            Role holder = holders.get(index);
            Role other = holder == WatheRoles.KILLER ? WatheRoles.CIVILIAN : WatheRoles.KILLER;
            Round off = new Round(context, "cross_none_off_" + index, SparkDlcItems::crossSword);
            try {
                off.begin(false, holder, other);
                off.join();
                aim(off.attacker, off.feet, HEAD_UP);
                off.release(11);
                crossSwordStab(off.attacker, off.victim);
                check(!off.dead(off.victim) && !off.cooling(),
                        "outside a duel the stab of " + holder.identifier() + " kills nobody and costs nothing");
            } finally {
                off.restore();
            }

            Round on = new Round(context, "cross_none_on_" + index, SparkDlcItems::crossSword);
            try {
                on.begin(true, holder, other);
                on.join();
                aim(on.attacker, on.feet, HEAD_UP);
                // The stance may be raised outside a duel; its stab is a pure miss.
                // 决斗之外可以举起架势；它的刺击是一次纯粹的挥空。
                on.sharpen(11);
                crossSwordStab(on.attacker, on.victim);
                check(on.body.totalHealth() == WHOLE && !on.dead(on.victim) && !on.cooling() && on.stance.isActive(),
                        "outside a duel the stance stab of " + holder.identifier() + " deals no damage and spends"
                                + " nothing: " + Arrays.toString(values(on.body)));
            } finally {
                on.restore();
            }
        }

        // A duel runs, and one of the two players is not in it. / 决斗进行中，而两名玩家之一不在其中。
        UUID somebody = UUID.nameUUIDFromBytes("sparkdlc-gametest-somebody-else".getBytes(StandardCharsets.UTF_8));
        for (boolean healthMode : new boolean[]{false, true}) {
            for (int seat = 0; seat < 4; seat++) {
                // 0, 1: the holder is a duelist (Knight seat, target seat) and the victim a third player.
                // 2, 3: the holder is a third player and the victim a duelist (Knight seat, target seat).
                // 0、1：持有者是决斗者（骑士席、目标席），受害者是第三人。2、3：持有者是第三人，受害者是决斗者（骑士席、目标席）。
                Round third = new Round(context, "cross_third_" + (healthMode ? "on_" : "off_") + seat,
                        SparkDlcItems::crossSword);
                try {
                    third.begin(healthMode, seat == 0 ? SparkDlcRoles.knight() : WatheRoles.CIVILIAN,
                            seat == 2 ? SparkDlcRoles.knight() : WatheRoles.KILLER);
                    third.join();
                    UUID duelist = seat < 2 ? third.attacker.getUuid() : third.victim.getUuid();
                    if (seat % 2 == 0) {
                        third.duel(duelist, somebody);
                    } else {
                        third.duel(somebody, duelist);
                    }
                    String who = seat < 2 ? "a duelist's stab at a third player" : "a third player's stab at a duelist";
                    check(!CrossSwordStabService.isDuelBlow(third.attacker, third.victim), who + " is no duel blow");
                    aim(third.attacker, third.feet, HEAD_UP);
                    if (healthMode) {
                        third.sharpen(11);
                    } else {
                        third.release(11);
                    }
                    crossSwordStab(third.attacker, third.victim);
                    check(!third.dead(third.victim) && (!healthMode || third.body.totalHealth() == WHOLE)
                                    && !third.cooling(),
                            who + " (seat case " + seat + ", health mode " + healthMode + ") deals no damage: "
                                    + Arrays.toString(values(third.body)));
                } finally {
                    third.restore();
                }
            }
        }

        // The gates that stay inside the duel: a cooling sword, and a holder who is not alive.
        // 决斗之内保留下来的门槛：冷却中的剑，以及不再存活的持有者。
        Round gates = new Round(context, "cross_gates", SparkDlcItems::crossSword);
        try {
            gates.begin(false, SparkDlcRoles.knight(), WatheRoles.KILLER);
            gates.join();
            gates.duel(gates.victim.getUuid());
            aim(gates.attacker, gates.feet, LEG_UP);
            gates.release(11);
            gates.attacker.getItemCooldownManager().set(SparkDlcItems.crossSword(), 200);
            crossSwordStab(gates.attacker, gates.victim);
            check(!gates.dead(gates.victim), "a cooling sword stabs nobody");

            gates.attacker.getItemCooldownManager().remove(SparkDlcItems.crossSword());
            gates.release(11);
            ((GameWorldComponentAccessor) gates.game).sparkdlc$getDeadPlayers().add(gates.attacker.getUuid());
            crossSwordStab(gates.attacker, gates.victim);
            check(!gates.dead(gates.victim), "a holder who is not alive stabs nobody");
        } finally {
            gates.restore();
        }
        context.complete();
    }

    /**
     * The Cross Sword's plain click. With health mode off it is the knife's shove for every holder, as it always
     * was: Wathe lets it punch anybody, the hit shows and knocks back, and it harms and costs nothing. With health
     * mode on the click is a 0.5 hit (5 points) on the pool, so it lands only as a duel blow (owner 2026-12-02):
     * refused for a civilian and a killer outside a duel, for a duelist at a third player and for a third player at
     * a duelist; let through between the two duelists in either direction, where a lethal click kills with the KNIFE
     * constant and still does not cool the sword. Wathe's per-tick self-call keeps the knife's shove either way.
     * 十字剑的普通左键。血量模式关闭时，它对每名持有者都是一直以来的小刀推击：Wathe 允许它攻击任何人，这一击有受击表现并击退，
     * 但不造成伤害，也不付出任何代价。血量模式开启时左键是落在血量池上的一次 0.5 受击（5 点），因此只作为决斗一击落下（所有者
     * 2026-12-02）：决斗之外的平民与杀手、决斗者打向第三人、第三人打向决斗者都会被拒绝；决斗双方之间无论方向都放行，致命的左键以
     * KNIFE 常量击杀，且仍不会让十字剑冷却。无论哪种情况，Wathe 每刻的自询问都保留小刀的推击。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCrossSwordClickLandsOnlyAsADuelBlow(TestContext context) {
        UUID somebody = UUID.nameUUIDFromBytes("sparkdlc-gametest-somebody-else".getBytes(StandardCharsets.UTF_8));
        List<Role> holders = List.of(WatheRoles.CIVILIAN, WatheRoles.KILLER);
        for (int index = 0; index < holders.size(); index++) {
            Role holder = holders.get(index);
            Role other = holder == WatheRoles.KILLER ? WatheRoles.CIVILIAN : WatheRoles.KILLER;
            Round off = new Round(context, "cross_click_off_" + index, SparkDlcItems::crossSword);
            try {
                off.begin(false, holder, other);
                off.world.getServer().setPvpEnabled(true);
                endJoinProtection(off.victim);
                aim(off.attacker, off.feet, CHEST_UP);
                check(punchAllowed(off.attacker, off.victim) && punchAllowed(off.attacker, off.attacker),
                        "with health mode off the sword punches anybody and keeps the knife's shove, as before");
                float health = off.victim.getHealth();
                off.attacker.attack(off.victim);
                check(off.victim.hurtTime > 0, "with health mode off the click of " + holder.identifier()
                        + " lands as the knife's shove");
                check(off.victim.getHealth() == health && !off.dead(off.victim) && !off.cooling(),
                        "the shove deals no damage, kills nobody and costs nothing");
            } finally {
                off.restore();
            }

            Round on = new Round(context, "cross_click_on_" + index, SparkDlcItems::crossSword);
            try {
                on.begin(true, holder, other);
                on.world.getServer().setPvpEnabled(true);
                endJoinProtection(on.victim);
                aim(on.attacker, on.feet, CHEST_UP);
                check(punchAllowed(on.attacker, on.attacker), "the holder keeps the knife's shove");
                check(!punchAllowed(on.attacker, on.victim),
                        "outside a duel the click of " + holder.identifier() + " at a player the pool covers is refused");
                on.body.setHealth(BodyPart.CHEST, 1);
                on.attacker.attack(on.victim);
                check(on.body.health(BodyPart.CHEST) == 1 && on.victim.hurtTime == 0 && !on.dead(on.victim)
                                && !on.cooling(),
                        "outside a duel the click deals no damage, kills nobody and costs nothing");

                // A duelist at a third player, from either seat. / 决斗者打向第三人，两个席位皆然。
                on.duel(on.attacker.getUuid(), somebody);
                check(!punchAllowed(on.attacker, on.victim), "a duelist's click at a third player is refused");
                on.attacker.attack(on.victim);
                on.duel(somebody, on.attacker.getUuid());
                check(!punchAllowed(on.attacker, on.victim), "a duel target's click at a third player is refused");
                on.attacker.attack(on.victim);
                // A third player at a duelist, in either seat. / 第三人打向决斗者，两个席位皆然。
                on.duel(on.victim.getUuid(), somebody);
                check(!punchAllowed(on.attacker, on.victim), "a third player's click at the duel's Knight is refused");
                on.attacker.attack(on.victim);
                on.duel(somebody, on.victim.getUuid());
                check(!punchAllowed(on.attacker, on.victim), "a third player's click at the duel's target is refused");
                on.attacker.attack(on.victim);
                check(on.body.health(BodyPart.CHEST) == 1 && on.victim.hurtTime == 0 && !on.dead(on.victim)
                                && !on.cooling(),
                        "a click that is no duel blow deals no damage while a duel runs");
            } finally {
                on.restore();
            }
        }

        // The duel blow, in either direction: the attacker has the Knight's seat first, then the target's.
        // 决斗一击，方向不限：攻击者先坐骑士席，再坐目标席。
        for (boolean knightSeat : new boolean[]{true, false}) {
            Round duel = new Round(context, "cross_click_duel_" + (knightSeat ? "knight" : "target"),
                    SparkDlcItems::crossSword);
            try {
                duel.begin(true, knightSeat ? SparkDlcRoles.knight() : WatheRoles.KILLER,
                        knightSeat ? WatheRoles.KILLER : SparkDlcRoles.knight());
                duel.world.getServer().setPvpEnabled(true);
                endJoinProtection(duel.victim);
                aim(duel.attacker, duel.feet, CHEST_UP);
                if (knightSeat) {
                    duel.duel(duel.attacker.getUuid(), duel.victim.getUuid());
                } else {
                    duel.duel(duel.victim.getUuid(), duel.attacker.getUuid());
                }
                check(punchAllowed(duel.attacker, duel.victim), "a duelist may click the other duelist");
                duel.attacker.attack(duel.victim);
                checkPool(duel.body, "a plain Cross Sword click at the other duelist's chest", 35, 80, 70, 60, 60, 65, 65, 20, 20);
                check(!duel.dead(duel.victim) && !duel.cooling(), "the click is a wound and costs nothing");

                duel.body.setHealth(BodyPart.CHEST, 1);
                duel.victim.timeUntilRegen = 0;
                duel.attacker.attack(duel.victim);
                check(duel.dead(duel.victim), "a duel click that empties the chest kills the other duelist");
                duel.checkBody(duel.victim, GameConstants.DeathReasons.KNIFE);
                check(!duel.cooling(), "a lethal duel click does not cool the sword");
            } finally {
                duel.restore();
            }
        }
        context.complete();
    }

    // ---- The Vendetta knife / 复仇刀 ----

    /**
     * The Vendetta knife. Its holder is a promoted Wraith whom Wathe records dead, so the default wielder rule would
     * never let her raise a stance; the knife's own rule does. With health mode off a qualified release kills the
     * bound killer outright and spends the knife. With it on, nothing stabs outside the stance; a 10-tick hold raises
     * it; a stab at the chest takes 70 points and leaves the once-per-round knife unspent; the lethal one kills with
     * the KNIFE constant and spends it.
     * 复仇刀。持有者是被 Wathe 记为死亡的晋升冤魂，因此默认的持用规则永远不会让她举起架势；刀自身的规则允许。血量模式关闭时，
     * 合格的松手直接杀死绑定杀手并用掉刀。开启时，架势之外什么都刺不出；按住 10 刻即举起架势；刺向胸部的一刺造成 70 点伤害，
     * 每局一次的刀不被用掉；致命的一刺以 KNIFE 常量击杀并用掉它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVendettaKnifeIsSpentOnlyByABlowThatCostsAKill(TestContext context) {
        Round off = new Round(context, "vendetta_off", SparkDlcItems::vendettaKnife);
        try {
            off.begin(false, SparkDlcRoles.vendetta(), WatheRoles.KILLER);
            off.join();
            off.vendetta();
            aim(off.attacker, off.feet, CHEST_UP);
            off.release(10);
            VendettaKnifeService.use(off.attacker, off.victim.getId());
            check(off.dead(off.victim), "with health mode off one Vendetta stab kills the bound killer");
            off.checkBody(off.victim, GameConstants.DeathReasons.KNIFE);
            // The knife is spent there by VendettaTerminalService on KillPlayer.AFTER, which walks the server's player
            // list; these players never join it, so that is not checked here.
            // 此时刀由 VendettaTerminalService 在 KillPlayer.AFTER 中用掉，它遍历服务器的玩家列表；这些玩家从不加入该列表，
            // 因此这里不检验这一点。
        } finally {
            off.restore();
        }

        Round on = new Round(context, "vendetta_on", SparkDlcItems::vendettaKnife);
        try {
            on.begin(true, SparkDlcRoles.vendetta(), WatheRoles.KILLER);
            on.join();
            on.vendetta();
            VendettaPlayerComponent bond = VendettaPlayerComponent.KEY.get(on.attacker);
            check(!BladeStance.maySharpen(on.attacker)
                            && BladeStance.maySharpen(on.attacker, VendettaKnifeService.PROFILE),
                    "Wathe records the Vendetta dead; the knife's own rule lets her wield it");
            aim(on.attacker, on.feet, CHEST_UP);
            // A qualified server release that today's flow would accept, then no stance.
            // 一次按现有流程会被接受的合格服务端松手，随后没有架势。
            on.release(10);
            check(on.stance.isActive(), "a complete charge raises the stance at the release");
            BladeStance.end(on.attacker);
            VendettaKnifeService.use(on.attacker, on.victim.getId());
            check(on.body.totalHealth() == WHOLE && bond.isKnifeAvailable(), "a stab outside the stance does nothing");
            on.stance.serverTick();

            on.use(Hand.MAIN_HAND);
            setUseTicks(on.attacker, 9);
            on.stance.serverTick();
            check(!on.stance.isActive(), "nine ticks raise nothing");
            setUseTicks(on.attacker, 10);
            on.stance.serverTick();
            check(on.stance.isActive(), "her own 10 ticks raise the stance");

            VendettaKnifeService.use(on.attacker, on.victim.getId());
            checkPool(on.body, "a Vendetta stance stab at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(bond.isKnifeAvailable() && !on.dead(on.victim) && on.stance.isActive(),
                    "a wound is free: the knife and the stance remain");
            on.stance.serverTick();
            VendettaKnifeService.use(on.attacker, on.victim.getId());
            check(on.dead(on.victim), "the second stab kills the bound killer");
            on.checkBody(on.victim, GameConstants.DeathReasons.KNIFE);
            check(!bond.isKnifeAvailable(), "the lethal stab spends the knife");
        } finally {
            on.restore();
        }

        Round shield = new Round(context, "vendetta_psycho", SparkDlcItems::vendettaKnife);
        try {
            shield.begin(true, SparkDlcRoles.vendetta(), WatheRoles.KILLER);
            shield.join();
            shield.vendetta();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(shield.victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            aim(shield.attacker, shield.feet, HEAD_UP);
            shield.sharpen(10);
            VendettaKnifeService.use(shield.attacker, shield.victim.getId());
            check(psycho.getArmour() == 0 && !shield.dead(shield.victim) && shield.body.totalHealth() == WHOLE,
                    "the psycho armour took the stab whole");
            check(!VendettaPlayerComponent.KEY.get(shield.attacker).isKnifeAvailable(),
                    "an absorbed stab spends the knife like a kill (owner, 2026-11-30)");
        } finally {
            shield.restore();
        }
        context.complete();
    }

    /**
     * The Vendetta knife in a living holder's hand (owner 2026-12-01, an item is never bound to a role): a civilian
     * with no bond stabs any living player with it, once. With health mode off a qualified release kills and uses the
     * held knife up. With it on the holder sharpens it like the Vendetta does; a wound keeps the knife, the lethal
     * stab uses it up. The stray sweep leaves a living holder's knife alone and takes it once that holder is no
     * longer alive, and such a holder stabs nobody (the gate that stays).
     * 存活持有者手中的复仇刀（所有者 2026-12-01，物品永远不绑定角色）：没有绑定的平民可以用它刺向任意存活玩家，一次。血量模式
     * 关闭时，合格的松手击杀并用掉手中的刀。开启时，持有者与仇杀客一样磨刀；伤势不消耗刀，致命的一刺用掉它。残留清理不动存活
     * 持有者的刀，一旦该持有者不再存活便收走它，这样的持有者也刺不到任何人（保留下来的门槛）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVendettaKnifeWorksOnceForAnyLivingHolder(TestContext context) {
        Round off = new Round(context, "vendetta_any_off", SparkDlcItems::vendettaKnife);
        try {
            off.begin(false, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            off.join();
            check(!VendettaPlayerComponent.KEY.get(off.attacker).isActive()
                            && VendettaKnifeService.wieldsKnife(off.attacker),
                    "a living holder without a bond wields the knife");
            VendettaKnifeLoadoutService.reconcile(off.attacker);
            check(off.attacker.getMainHandStack().isOf(SparkDlcItems.vendettaKnife()),
                    "the stray sweep leaves a living holder's knife alone");
            aim(off.attacker, off.feet, CHEST_UP);
            off.release(10);
            VendettaKnifeService.use(off.attacker, off.victim.getId());
            check(off.dead(off.victim), "with health mode off one stab of a holder without a bond is one kill");
            off.checkBody(off.victim, GameConstants.DeathReasons.KNIFE);
            check(off.attacker.getMainHandStack().isEmpty(), "the kill uses the held knife up");
        } finally {
            off.restore();
        }

        Round on = new Round(context, "vendetta_any_on", SparkDlcItems::vendettaKnife);
        try {
            on.begin(true, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            on.join();
            aim(on.attacker, on.feet, CHEST_UP);
            on.sharpen(10);
            VendettaKnifeService.use(on.attacker, on.victim.getId());
            checkPool(on.body, "a stance stab of a holder without a bond at the chest", 35, 15, 70, 60, 60, 65, 65, 20, 20);
            check(!on.attacker.getMainHandStack().isEmpty() && !on.dead(on.victim) && on.stance.isActive(),
                    "a wound is free: the knife and the stance remain");
            on.stance.serverTick();
            VendettaKnifeService.use(on.attacker, on.victim.getId());
            check(on.dead(on.victim), "the second stab kills");
            on.checkBody(on.victim, GameConstants.DeathReasons.KNIFE);
            check(on.attacker.getMainHandStack().isEmpty(), "the lethal stab uses the held knife up");
        } finally {
            on.restore();
        }

        Round dead = new Round(context, "vendetta_any_dead", SparkDlcItems::vendettaKnife);
        try {
            dead.begin(false, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            dead.join();
            aim(dead.attacker, dead.feet, CHEST_UP);
            dead.release(10);
            ((GameWorldComponentAccessor) dead.game).sparkdlc$getDeadPlayers().add(dead.attacker.getUuid());
            VendettaKnifeService.use(dead.attacker, dead.victim.getId());
            check(!dead.dead(dead.victim), "a holder who is neither alive nor a Vendetta stabs nobody");
            VendettaKnifeLoadoutService.reconcile(dead.attacker);
            check(dead.attacker.getMainHandStack().isEmpty(), "the stray sweep takes the knife of such a holder");
        } finally {
            dead.restore();
        }
        context.complete();
    }

    // ---- Three stabs per stance (owner, 2026-12-03) / 一次架势三刺（所有者，2026-12-03） ----

    /**
     * The Swordfish's stance takes three stabs (owner, 2026-12-03, "一次举刀最多只能刺 3 次"): three stance stabs at a
     * leg in successive server ticks land 70 points each on a victim who survives them (the first empties the leg, the
     * rest overflows over the body); the stance is still up after the third and ends at the next server tick, long
     * before its 200 ticks; a fourth stab in a later tick deals nothing. A kill with the fish costs no cooldown, so
     * neither does its stance: the fish is not cooling down, neither the wounds nor the refused stab consumed it, and
     * it is sharpened again at once into a new stance whose first stab lands.
     * 剑鱼的架势只能刺三刀（所有者，2026-12-03，“一次举刀最多只能刺 3 次”）：在连续服务端刻内刺向腿部的三次架势刺击各造成 70 点
     * 伤害，受害者全部承受住（第一刺打空那条腿，其余溢出到全身）；第三刺之后架势仍在，并在下一个服务端刻结束，远早于其 200 刻；
     * 之后某一刻的第四刺不造成任何伤害。用剑鱼击杀不付冷却，因此它的架势同样不付：剑鱼没有进入冷却，伤势与被拒绝的那一刺都没有
     * 消耗它，并且可以立刻再次磨好，新架势的第一刺照常落下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSwordfishStanceTakesThreeStabsAndLeavesNoCooldown(TestContext context) {
        Round on = new Round(context, "fish_three", SparkDlcItems::swordfish);
        try {
            on.begin(true, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            on.join();
            ItemStack fish = on.attacker.getMainHandStack();
            aim(on.attacker, on.feet, LEG_UP);
            on.sharpen(11);
            threeStanceStabs(on, () -> SwordfishStabService.use(on.attacker, on.victim.getId()), 70, "Swordfish");
            check(on.attacker.getMainHandStack() == fish && fish.getCount() == 1,
                    "neither the wounds nor the refused fourth stab consumed the fish");
            check(!on.dead(on.attacker), "nobody died, so nobody is punished");

            on.sharpen(11);
            SwordfishStabService.use(on.attacker, on.victim.getId());
            check(on.body.totalHealth() == WHOLE - 4 * 70 && !on.dead(on.victim) && on.stance.isActive(),
                    "the new stance stabs again: " + Arrays.toString(values(on.body)));
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * The Vendetta knife's stance takes three stabs too (owner, 2026-12-03), here for the active Vendetta, whom Wathe
     * records dead and whom the knife's own rule lets raise it: three stance stabs at the bound killer's leg land 70
     * each on a killer who survives them and leave the once-per-round knife unspent and in her hand; the stance ends at
     * the server tick after the third and leaves no cooldown (her kill costs none); a fourth stab deals nothing and
     * spends nothing; she sharpens again at once.
     * 复仇刀的架势同样只能刺三刀（所有者，2026-12-03），这里针对被 Wathe 记为死亡、凭刀自身规则举起架势的激活仇杀客：刺向绑定杀手
     * 腿部的三次架势刺击各造成 70 点伤害，杀手全部承受住，每局一次的刀不被用掉，仍在她手中；架势在第三刺之后的服务端刻结束，不留下
     * 冷却（她的击杀不付冷却）；第四刺不造成伤害，也不消耗任何东西；她可以立刻再次磨刀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVendettaStanceTakesThreeStabsAndSpendsNothing(TestContext context) {
        Round on = new Round(context, "vendetta_three", SparkDlcItems::vendettaKnife);
        try {
            on.begin(true, SparkDlcRoles.vendetta(), WatheRoles.KILLER);
            on.join();
            on.vendetta();
            VendettaPlayerComponent bond = VendettaPlayerComponent.KEY.get(on.attacker);
            aim(on.attacker, on.feet, LEG_UP);
            on.sharpen(10);
            threeStanceStabs(on, () -> VendettaKnifeService.use(on.attacker, on.victim.getId()), 70, "Vendetta knife");
            check(bond.isKnifeAvailable() && on.attacker.getMainHandStack().isOf(SparkDlcItems.vendettaKnife()),
                    "the wounds and the refused fourth stab leave the once-per-round knife unspent and in her hand");

            on.sharpen(10);
            check(!on.cooling(), "she sharpens again at once");
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * The Cross Sword's stance takes three stabs (owner, 2026-12-03), here in a duel, where its blows cost nothing:
     * three stance stabs at the duel target's leg land 120 each on a target who survives them; the stance ends at the
     * server tick after the third and leaves no cooldown; a fourth stab deals nothing; the sword is sharpened again at
     * once.
     * 十字剑的架势只能刺三刀（所有者，2026-12-03），这里在决斗中，决斗一击不付出任何代价：刺向决斗目标腿部的三次架势刺击各造成
     * 120 点伤害，目标全部承受住；架势在第三刺之后的服务端刻结束，不留下冷却；第四刺不造成伤害；剑可以立刻再次磨好。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCrossSwordStanceTakesThreeDuelStabsAndLeavesNoCooldown(TestContext context) {
        Round on = new Round(context, "cross_three", SparkDlcItems::crossSword);
        try {
            on.begin(true, SparkDlcRoles.knight(), WatheRoles.KILLER);
            on.join();
            on.duel(on.victim.getUuid());
            aim(on.attacker, on.feet, LEG_UP);
            on.sharpen(11);
            threeStanceStabs(on, () -> crossSwordStab(on.attacker, on.victim), 120, "Cross Sword");

            on.sharpen(11);
            check(!on.cooling(), "the sword is sharpened again at once");
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * The Kunai is always ready and has no stance, so the three-stab limit of a stance (owner, 2026-12-03) is not its:
     * four stabs at a leg in four successive server ticks all land, 100 each, on a victim who survives them, with no
     * stance raised and no cooldown; the fifth, at the head, kills, and only that kill pays the Kunai's 30 s cooldown.
     * 苦无随时可刺、没有架势，因此架势的三刺限制（所有者，2026-12-03）不适用于它：在连续四个服务端刻内刺向腿部的四刺全部落下，
     * 各 100 点，受害者全部承受住，既不举起架势也不进入冷却；第五刺刺中头部击杀，只有这次击杀才付出苦无的 30 秒冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKunaiHasNoStanceAndNoStabLimit(TestContext context) {
        Round on = new Round(context, "kunai_many", SparkDlcItems::ninjaKnife);
        try {
            on.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            on.join();
            aim(on.attacker, on.feet, LEG_UP);
            for (int stabs = 1; stabs <= 4; stabs++) {
                on.use(Hand.MAIN_HAND);
                check(on.body.totalHealth() == WHOLE - stabs * 100 && on.legEmptied() && !on.dead(on.victim),
                        "Kunai stab " + stabs + " lands 100 and the victim lives: " + Arrays.toString(values(on.body)));
                check(!on.stance.isActive() && !on.cooling(),
                        "Kunai stab " + stabs + " raises no stance and starts no cooldown");
                on.stance.serverTick();
            }
            aim(on.attacker, on.feet, HEAD_UP);
            on.use(Hand.MAIN_HAND);
            check(on.dead(on.victim), "the fifth stab, at the head, kills");
            on.checkBody(on.victim, SparkDlcDeathReasons.NINJA_KNIFE_KILL);
            check(on.cooling(), "only the kill pays the 30 s cooldown");
        } finally {
            on.restore();
        }
        context.complete();
    }

    /**
     * A stance of a blade whose kill costs no cooldown costs none either (owner, 2026-12-03), also when it ends without
     * a stab: for the Swordfish, the Cross Sword (raised outside a duel, which any living holder may) and the Vendetta
     * knife (in a living civilian's hand), a kill costs this holder no cooldown, a stance with no stab runs out after
     * its 200 ticks and leaves no cooldown, the blade is sharpened again at once, and that stance, ended early
     * ({@code BladeStance.end}), leaves none either.
     * 击杀不付冷却的刀，其架势同样不付（所有者，2026-12-03），一刺未出就结束时亦然：剑鱼、十字剑（在决斗之外举起，任何存活持有者
     * 都可以）与复仇刀（在存活平民手中），该持有者击杀不付冷却；一刺未出的架势在 200 刻后耗尽且不留下冷却，刀可以立刻再次磨好，
     * 这次架势被提前结束（{@code BladeStance.end}）时同样不留下冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anIdleStanceOfABladeWhoseKillCostsNoCooldownLeavesNone(TestContext context) {
        List<Supplier<Item>> blades = List.of(SparkDlcItems::swordfish, SparkDlcItems::crossSword,
                SparkDlcItems::vendettaKnife);
        List<String> names = List.of("Swordfish", "Cross Sword", "Vendetta knife");
        int[] windups = {11, 11, 10};
        for (int index = 0; index < blades.size(); index++) {
            String name = names.get(index);
            Round round = new Round(context, "idle_stance_" + index, blades.get(index));
            try {
                round.begin(true, WatheRoles.CIVILIAN, WatheRoles.KILLER);
                BladeProfile profile = BladeProfiles.of(round.attacker.getMainHandStack());
                check(profile != null && profile.killCooldownTicks(round.attacker, round.attacker.getMainHandStack()) == 0,
                        "a kill with the " + name + " costs its holder no cooldown");
                round.sharpen(windups[index]);
                round.attacker.stopUsingItem();
                for (int tick = 1; tick < BladeRules.STANCE_TICKS; tick++) {
                    round.stance.serverTick();
                }
                check(round.stance.isActive() && round.stance.ticksLeft() == 1,
                        "199 ticks later one tick of the " + name + " stance is left: " + round.stance.ticksLeft());
                round.stance.serverTick();
                check(!round.stance.isActive(), "the " + name + " stance runs out after 200 ticks");
                check(!round.cooling(), "a " + name + " stance that ran out with no stab leaves no cooldown");

                round.sharpen(windups[index]);
                BladeStance.end(round.attacker);
                check(!round.stance.isActive() && !round.cooling(),
                        "a " + name + " stance ended early with no stab leaves no cooldown either");
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    // ---- The Feather Blade / 羽刃 ----

    /**
     * The Feather Blade's mark for whoever holds the blade (owner 2026-12-01, an item is never bound to a role): a
     * plain civilian's right click marks the aimed player in that civilian's name and pays the blade's cooldown. The
     * gates that stay: a holder who is not alive marks nobody. A role change does not take the blade
     * ({@code removeOwnedItems}, the role-loss strip, leaves it); the holder's death and the round's end do
     * ({@code removeFeatherBlades}).
     * 羽刃的标记，谁持有谁就能用（所有者 2026-12-01，物品永远不绑定角色）：普通平民的右键以该平民的名义标记被瞄准的玩家，并付出
     * 羽刃的冷却。保留下来的门槛：不再存活的持有者标记不了任何人。职业变更不会收走羽刃（职业丢失时的清理
     * {@code removeOwnedItems} 不动它）；持有者死亡与对局结束才会（{@code removeFeatherBlades}）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFeatherBladeMarksForAnyLivingHolder(TestContext context) {
        Round round = new Round(context, "feather_any", SparkDlcItems::featherBlade);
        BlackRavenMarkPlayerComponent mark = BlackRavenMarkPlayerComponent.KEY.get(round.victim);
        Object matchBefore = currentMatch();
        try {
            round.begin(false, WatheRoles.CIVILIAN, WatheRoles.KILLER);
            round.join();
            // The mark is bound to the recorded match, which a faked round does not start.
            // 标记绑定到记录中的对局，而伪造的对局不会开启它。
            GameRecordManager.startMatch(round.world, round.game);
            aim(round.attacker, round.feet, CHEST_UP);
            check(!mark.hasMark(), "nobody is marked when the test starts");
            round.use(Hand.MAIN_HAND);
            check(mark.hasMark() && round.attacker.getUuid().equals(mark.markerUuid()),
                    "a civilian's Feather Blade marks the aimed player in the civilian's name");
            check(round.cooling(), "the mark pays the blade's cooldown");

            mark.clear();
            round.attacker.getItemCooldownManager().remove(SparkDlcItems.featherBlade());
            BlackRavenLoadoutService.removeOwnedItems(round.attacker);
            check(round.attacker.getMainHandStack().isOf(SparkDlcItems.featherBlade()),
                    "the role-loss strip leaves the blade with its holder");
            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(round.attacker.getUuid());
            round.use(Hand.MAIN_HAND);
            check(!mark.hasMark(), "a holder who is not alive marks nobody");
            BlackRavenLoadoutService.removeFeatherBlades(round.attacker);
            check(round.attacker.getMainHandStack().isEmpty(), "the blade ends with its holder's life");
        } finally {
            mark.clear();
            setCurrentMatch(matchBefore);
            round.restore();
        }
        context.complete();
    }

    private static Object currentMatch() {
        try {
            Field match = GameRecordManager.class.getDeclaredField("currentMatch");
            match.setAccessible(true);
            return match.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's current match record: " + failure);
        }
    }

    private static void setCurrentMatch(Object value) {
        try {
            Field match = GameRecordManager.class.getDeclaredField("currentMatch");
            match.setAccessible(true);
            match.set(null, value);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot put Wathe's current match record back: " + failure);
        }
    }

    /** Wathe's punching question, all listeners together. / Wathe 的攻击询问，所有监听器合起来的回答。 */
    private static boolean punchAllowed(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        return AllowPlayerPunching.EVENT.invoker().allowPunching(attacker, victim);
    }

    private static void crossSwordStab(ServerPlayerEntity knight, ServerPlayerEntity target) {
        try {
            Method stab = CrossSwordStabService.class.getDeclaredMethod("stab", ServerPlayerEntity.class, int.class);
            stab.setAccessible(true);
            stab.invoke(null, knight, target.getId());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot reach the Cross Sword's stab handler: " + failure);
        }
    }

    /**
     * The owner's three stabs of one stance (2026-12-03), for a blade whose kill costs no cooldown, raised and aimed
     * at a leg of a whole victim: each of three {@code stab}s in successive server ticks lands {@code points} and the
     * victim lives; the stance is still up after the third and ends at the next server tick, long before its time,
     * leaving no cooldown on the blade; a fourth stab right after deals nothing.
     * 所有者规定的一次架势三刺（2026-12-03），针对击杀不付冷却、已举起并瞄准完好受害者腿部的刀：连续服务端刻中的三次
     * {@code stab} 各造成 {@code points} 点伤害，受害者存活；第三刺之后架势仍在，并在下一个服务端刻结束，远未到时，且不在刀上留下
     * 冷却；紧随其后的第四刺不造成任何伤害。
     */
    private static void threeStanceStabs(Round round, Runnable stab, int points, String blade) {
        check(BladeRules.STABS_PER_STANCE == 3, "the owner's limit is three stabs: " + BladeRules.STABS_PER_STANCE);
        for (int stabs = 1; stabs <= 3; stabs++) {
            stab.run();
            check(round.body.totalHealth() == WHOLE - stabs * points && round.legEmptied() && !round.dead(round.victim),
                    blade + " stance stab " + stabs + " lands " + points + " and the victim lives: "
                            + Arrays.toString(values(round.body)));
            check(round.stance.isActive() && round.stance.ticksLeft() == BladeRules.STANCE_TICKS - (stabs - 1),
                    "the " + blade + " stance is up after stab " + stabs + ": " + round.stance.ticksLeft());
            check(!round.cooling(), blade + " stab " + stabs + " starts no cooldown");
            if (stabs < 3) {
                round.stance.serverTick();
            }
        }
        round.stance.serverTick();
        check(!round.stance.isActive(), "the server tick after the third stab ends the " + blade + " stance");
        check(!round.cooling(), "a kill with the " + blade + " costs no cooldown, so its stance leaves none");
        stab.run();
        check(round.body.totalHealth() == WHOLE - 3 * points && !round.dead(round.victim),
                "a fourth " + blade + " stab in a later tick deals nothing: " + Arrays.toString(values(round.body)));
        check(!round.stance.isActive() && !round.cooling(),
                "the refused " + blade + " stab raises nothing and costs nothing");
    }

    /**
     * A faked running round around a fresh attacker who holds {@code blade} in the selected hotbar slot and a fresh
     * victim; see {@code KnifeBladeGameTest.Round}. {@link #restore} also takes back a duel and a Vendetta bond.
     * 围绕一名新建攻击者（其选中的快捷栏格中持有 {@code blade}）与一名新建受害者伪造的进行中对局；见
     * {@code KnifeBladeGameTest.Round}。{@link #restore} 还会收回决斗与复仇绑定。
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
        private final Item blade;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private boolean joined;
        private boolean dueled;
        private boolean bonded;

        Round(TestContext context, String name, Supplier<Item> blade) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            this.blade = blade.get();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            stance = BladeStanceComponent.KEY.get(attacker);
            attacker.getInventory().selectedSlot = 0;
            attacker.getInventory().setStack(0, new ItemStack(this.blade));
            aim(attacker, feet, CHEST_UP);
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

        /** Puts the victim into the world for the server's own targeting. / 把受害者放入世界，供服务端自身选靶。 */
        void join() {
            check(world.spawnEntity(victim) && world.getEntityById(victim.getId()) == victim,
                    "the victim is in the world");
            joined = true;
            check(attacker.canSee(victim), "nothing stands between the attacker and the victim");
        }

        /** The Knight's duel against {@code target}, as the duel's own start writes it. / 对 {@code target} 的骑士决斗。 */
        void duel(UUID target) {
            duel(attacker.getUuid(), target);
        }

        /** A duel of {@code knight} against {@code target}. / {@code knight} 对 {@code target} 的决斗。 */
        void duel(UUID knight, UUID target) {
            KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(world);
            try {
                Method begin = KnightDuelWorldComponent.class.getDeclaredMethod("begin", UUID.class, UUID.class,
                        long.class);
                begin.setAccessible(true);
                begin.invoke(duel, knight, target, world.getTime() + 2400L);
            } catch (ReflectiveOperationException failure) {
                throw new GameTestException("cannot start the test duel: " + failure);
            }
            dueled = true;
            check(duel.isKnight(knight) && duel.isTarget(target), "the duel runs");
        }

        /**
         * Makes the attacker an active Vendetta bound to the victim: an active, promoted Wraith whom Wathe records
         * dead, with the knife available. / 让攻击者成为绑定受害者的激活仇杀客：Wathe 记为死亡的激活且已晋升的冤魂，刀可用。
         */
        void vendetta() {
            WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(attacker);
            wraith.activate(WraithState.Alignment.GOOD);
            wraith.promote();
            VendettaPlayerComponent bond = VendettaPlayerComponent.KEY.get(attacker);
            bond.stageCreditedKiller(victim.getUuid());
            check(bond.activateForPromotion() && bond.isKnifeAvailable(), "the Vendetta bond is active");
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(attacker.getUuid());
            bonded = true;
            check(!GameFunctions.isPlayerPlayingAndAlive(attacker) && VendettaKnifeService.wieldsKnife(attacker),
                    "the Vendetta is recorded dead and wields her knife");
        }

        void use(Hand hand) {
            attacker.interactionManager.interactItem(attacker, world, attacker.getStackInHand(hand), hand);
        }

        /** Raises the main-hand blade and holds it for {@code windup} ticks: the stance starts. / 举起主手的刀并按住 {@code windup} 刻：架势开始。 */
        void sharpen(int windup) {
            use(Hand.MAIN_HAND);
            check(attacker.isUsingItem(), "the use key raises the blade");
            setUseTicks(attacker, windup);
            stance.serverTick();
            check(stance.isActive() && stance.ticksLeft() == BladeRules.STANCE_TICKS, "sharpening raised the stance");
        }

        /** Holds the main-hand blade for {@code ticks} and lets go, as the server sees a release. / 按住主手的刀 {@code ticks} 刻后松开。 */
        void release(int ticks) {
            use(Hand.MAIN_HAND);
            check(attacker.isUsingItem(), "the use key raises the blade");
            setUseTicks(attacker, ticks);
            attacker.stopUsingItem();
        }

        boolean dead(ServerPlayerEntity player) {
            return game.isPlayerDead(player.getUuid());
        }

        boolean cooling() {
            return attacker.getItemCooldownManager().isCoolingDown(blade == net.minecraft.item.Items.AIR
                    ? SparkDlcItems.ninjaKnife() : blade);
        }

        boolean legEmptied() {
            return body.health(BodyPart.LEFT_LEG) * body.health(BodyPart.RIGHT_LEG) == 0;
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
                    "the body's death reason: " + bodies.get(0).getDeathReason() + ", expected " + reason);
        }

        void restore() {
            if (dueled) {
                KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(world);
                try {
                    Method clear = KnightDuelWorldComponent.class.getDeclaredMethod("clearState");
                    clear.setAccessible(true);
                    clear.invoke(duel);
                } catch (ReflectiveOperationException failure) {
                    throw new GameTestException("cannot end the test duel: " + failure);
                }
                duel.sync();
            }
            if (bonded) {
                VendettaPlayerComponent.KEY.get(attacker).clear();
                WraithPlayerComponent.KEY.get(attacker).clear();
            }
            attacker.clearActiveItem();
            BladeStance.end(attacker);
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

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-blade-weapons-" + name).getBytes(StandardCharsets.UTF_8));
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

    private static void endJoinProtection(ServerPlayerEntity player) {
        try {
            Field ticks = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 0);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot end the join protection of the test player: " + failure);
        }
    }

    /** See {@code KnifeBladeGameTest#setUseTicks}. / 见 {@code KnifeBladeGameTest#setUseTicks}。 */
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

    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(3, 2, 1)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    /** See {@code KnifeBladeGameTest#aim}. / 见 {@code KnifeBladeGameTest#aim}。 */
    private static void aim(ServerPlayerEntity attacker, Vec3d feet, double targetUp) {
        double eyeUp = 28 * PX;
        Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
        attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
        attacker.setYaw(STRIKER_YAW);
        attacker.setHeadYaw(STRIKER_YAW);
        attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        // ProjectileUtil.getCollision (the Kunai's pick) reads the look of the previous tick; this player is never
        // ticked. / ProjectileUtil.getCollision（苦无的选靶）读取上一刻的视线；这个玩家从不被 tick。
        attacker.prevYaw = attacker.getYaw();
        attacker.prevHeadYaw = attacker.getYaw();
        attacker.prevPitch = attacker.getPitch();
        check(attacker.getEyePos().distanceTo(eyes) < 1.0e-6, "the attacker's eyes are where the test put them");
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
