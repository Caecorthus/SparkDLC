package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionWounds;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKind;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKinds;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverTomahawkService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.EntityStatusEffectS2CPacket;
import net.minecraft.network.packet.s2c.play.RemoveEntityStatusEffectS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The body conditions ({@code health.condition}): the wound kinds, the bleed and fracture rolls (on an instance of
 * {@link BodyConditionWounds} each test builds with a {@link Random} of its own, so the numbers are fixed), the bleed
 * ticks per tier on the parts that are not destroyed, per-part bleeding (each bleeding part its own source, timer, age
 * and credit; a destroyed part stops), escalation, one roll per (part, kind) per tick whatever the number of hits,
 * fractures and the mirror effects (only fractures counted, a destroyed limb's too; one broken_bone whatever is
 * fractured), pain
 * and tremor, sedation, the contained strain, bleeding out, the bleeding API
 * that lowers and stops, the sync formats, the saved data (and the former one-tier keys), and health mode off. Real server players that never join, in a faked running round, as in
 * {@code BodyHitGameTest}; the per-player step and the end-of-tick roll of {@link BodyConditionService} are called by
 * the test where the server would call them.
 *
 * 伤病状态（{@code health.condition}）：伤口类别、出血与骨折掷骰（在每个测试用自己的 {@link Random} 构造的
 * {@link BodyConditionWounds} 实例上进行，因此数值固定）、各等级在未损毁部位上的出血跳伤、加重、无论受击多少次每刻每（部位、
 * 类别）只掷一次、按部位出血（每个出血部位各自的来源、计时、时长与归属；损毁的部位止血）、骨折与镜像效果（损毁的肢体与脚不计入，
 * 无论哪里骨折都只有一个 broken_bone）、疼痛与战栗、镇静、受限
 * 劳损、失血而死、降低与止住出血的接口、同步格式、保存数据（及旧的单一等级键），以及血量模式关闭。与 {@code BodyHitGameTest}
 * 一样，在伪造的进行中对局里使用从未加入的真实服务端玩家；{@link BodyConditionService} 的逐玩家步骤与刻末掷骰由测试在服务器本会
 * 调用它们的地方调用。
 */
public final class BodyConditionGameTest implements FabricGameTest {
    private static final Map<UUID, Death> DEATHS = new ConcurrentHashMap<>();
    private static boolean listening;

    /** Every reason the table names maps to the owner's kind; the role reasons written as ids equal their constants. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWoundKindTableNamesEveryReason(TestContext context) {
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.KNIFE) == BodyWoundKind.SHARP, "knife");
        check(BodyWoundKinds.kindOf(UndercoverTomahawkService.DEATH_REASON) == BodyWoundKind.SHARP, "tomahawk");
        check(BodyWoundKinds.kindOf(SaviorRules.LIGHTSABER_DEATH_REASON) == BodyWoundKind.SHARP, "lightsaber");
        check(BodyWoundKinds.kindOf(PartyAnimalRules.DEATH_REASON_EATEN) == BodyWoundKind.SHARP, "bite");
        check(BodyWoundKinds.kindOf(SaviorRules.PISTOL_DEATH_REASON) == BodyWoundKind.BALLISTIC, "savior pistol");
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.GUN) == BodyWoundKind.BALLISTIC, "gun");
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.GRENADE) == BodyWoundKind.BLAST, "grenade");
        check(BodyWoundKinds.kindOf(SparkDlcDeathReasons.POTION_SHELL) == BodyWoundKind.BLAST, "shell");
        check(BodyWoundKinds.kindOf(GameConstants.DeathReasons.BAT) == BodyWoundKind.BLUNT, "bat");
        check(BodyWoundKinds.kindOf(SparkDlcDeathReasons.STRANGLED) == BodyWoundKind.OTHER, "rope");
        check(BodyWoundKinds.kindOf(Identifier.of("sparkdlc", "no_such_reason")) == BodyWoundKind.OTHER, "unknown");
        ServerWorld world = context.getWorld();
        check(BodyWoundKinds.kindOf(world.getDamageSources().fall()) == BodyWoundKind.FALL, "fall");
        check(BodyWoundKinds.kindOf(world.getDamageSources().fallingAnvil(null)) == BodyWoundKind.BLUNT, "anvil");
        check(BodyWoundKinds.kindOf(world.getDamageSources().onFire()) == BodyWoundKind.OTHER, "fire");
        context.complete();
    }

    /**
     * A sharp wound rolls with the given random: a wound worth 1.46 tiers with u = 0.5 is minor bleeding, credited to
     * the attacker; the same again on the same bleeding part with u = 0.6 adds 2; a fresh part takes its own roll and
     * leaves the other part's tier alone; the player's tier is the worst part's.
     * 锐器伤口按给定随机数掷骰：价值 1.46 级的伤口在 u = 0.5 时为小流血，归属攻击者；同一出血部位再受同样的伤口、u = 0.6 时
     * 加 2 级；新部位按自己的掷骰，不影响另一部位的等级；玩家的等级取最严重的部位。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSharpWoundRollsAndASecondOneOnABleedingPartWorsensIt(TestContext context) {
        Round round = new Round(context, "roll");
        try {
            round.begin(true);
            FixedRandom random = new FixedRandom(0.5);
            BodyConditionWounds wounds = new BodyConditionWounds(random);
            int wound = (int) (BodyConditionRules.BLEED_POINTS_PER_TIER * 1.46);
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, wound));
            check(round.condition.bleedingTier() == 0, "nothing happens before the end of the tick");
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 1 && round.condition.isBleeding(BodyPart.CHEST),
                    wound + " sharp points at u = 0.5 are minor bleeding: " + round.condition.bleedingTier(BodyPart.CHEST));
            check(round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST)), "the attacker is credited");
            check(random.draws == 1, "one bleed roll and no fracture roll on the chest: " + random.draws);

            random.value = 0.6;
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, wound));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 3,
                    "the bleeding part worsens by 2: " + round.condition.bleedingTier(BodyPart.CHEST));

            random.value = 0.0;
            wounds.onWound(round.stab(BodyPart.HEAD), lost(BodyPart.HEAD, tiers(1)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.HEAD) == 1 && round.condition.bleedingTier(BodyPart.CHEST) == 3,
                    "a fresh bleeding part takes its own roll, the chest keeps its tier");
            check(round.condition.bleedingTier() == 3 && BodyConditions.bleedingTier(round.victim) == 3
                    && BodyConditions.bleedingTier(round.victim, BodyPart.HEAD) == 1, "the player's tier is the worst");
            check(!round.condition.isBleeding(BodyPart.ABDOMEN), "an unwounded part does not bleed");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Through the landing point: a 6-point stab (60 body points) on the chest is rolled at the end of the tick by
     * the service with its own random, minor or moderate ({@code floor(60 / 35 + u)}); a condition's damage is no wound.
     * 经由落点：胸部 6 点刺击（60 部位点）在刻末由服务用自己的随机数掷骰，结果为小流血或中等出血
     * （{@code floor(60 / 35 + u)}）；状态造成的伤害不是伤口。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLandedStabIsRolledAtTheEndOfTheTick(TestContext context) {
        Round round = new Round(context, "landed");
        try {
            round.begin(true);
            BodyConditionService.settleWounds();
            AttackOutcome outcome = BodyDamageService.damage(round.victim, EnumSet.of(BodyPart.CHEST), 60,
                    round.attacker, GameConstants.DeathReasons.KNIFE);
            check(outcome == AttackOutcome.WOUNDED, "the stab wounds: " + outcome);
            BodyConditionService.settleWounds();
            int least = (int) Math.floor(60 / BodyConditionRules.BLEED_POINTS_PER_TIER);
            check(round.condition.bleedingTier() >= least && round.condition.bleedingTier() <= least + 1
                    && round.condition.isBleeding(BodyPart.CHEST),
                    "60 sharp points are tier " + least + " or " + (least + 1) + ": " + round.condition.bleedingTier());

            BodyConditionService.reset(round.victim);
            int[] points = new int[BodyPart.values().length];
            Arrays.fill(points, 15);
            BodyDamageService.damageByCondition(round.victim, points, round.attacker, SparkDlcDeathReasons.BLEED_OUT);
            BodyConditionService.settleWounds();
            check(round.condition.bleedingTier() == 0, "a condition's damage rolls nothing");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** A blast's thousand rays in one tick are one roll per (part, kind). */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThousandRaysInOneTickRollOnce(TestContext context) {
        Round round = new Round(context, "rays");
        try {
            round.begin(true);
            FixedRandom random = new FixedRandom(0.99);
            BodyConditionWounds wounds = new BodyConditionWounds(random);
            for (int ray = 0; ray < 1000; ray++) {
                BodyHit hit = BodyHit.of(round.victim, round.world.getDamageSources().explosion(null, null),
                        round.attacker, GameConstants.DeathReasons.GRENADE).on(EnumSet.of(BodyPart.CHEST), 0.1F).build();
                wounds.onWound(hit, lost(BodyPart.CHEST, 1));
                BodyHit leg = BodyHit.of(round.victim, round.world.getDamageSources().explosion(null, null),
                        round.attacker, GameConstants.DeathReasons.GRENADE).on(EnumSet.of(BodyPart.LEFT_LEG), 0.1F)
                        .build();
                wounds.onWound(leg, lost(BodyPart.LEFT_LEG, 1));
            }
            wounds.settle();
            check(random.draws == 3, "a bleed roll for the chest, a bleed and a fracture roll for the leg: "
                    + random.draws);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 4 && round.condition.bleedingTier(BodyPart.LEFT_LEG) == 4,
                    "1000 blast points on each: " + round.condition.bleedingTier());
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the leg broke");
            check(!wounds.hasPending(), "the tick's wounds are forgotten");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** Each tier ticks at its interval for its points, on every part that is not destroyed, and never overflows. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bleedingTicksPerTierOnPartsThatAreNotDestroyed(TestContext context) {
        Round round = new Round(context, "ticks");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            round.body.setHealth(BodyPart.LEFT_ARM, 0);
            round.body.setHealth(BodyPart.RIGHT_ARM, 1);
            int[] expected = round.pool();
            for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
                // One tier's worth of sharp points on the bleeding chest at u = 0 adds one tier. / 每次加重一级。
                wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(1)));
                wounds.settle();
                check(round.condition.bleedingTier(BodyPart.CHEST) == tier,
                        "tier " + tier + ": " + round.condition.bleedingTier(BodyPart.CHEST));
                int interval = BodyConditionRules.bleedInterval(tier);
                int already = round.condition.bleedTimer(BodyPart.CHEST);
                for (int tick = already + 1; tick < interval; tick++) {
                    BodyConditionService.tick(round.victim);
                }
                check(Arrays.equals(round.pool(), expected), "tier " + tier + " waits its interval");
                check(round.victim.hasStatusEffect(BodyConditionEffects.bleeding(tier)),
                        "the tier's effect shows: " + tier);
                BodyConditionService.tick(round.victim);
                for (BodyPart part : BodyPart.values()) {
                    int left = expected[part.ordinal()];
                    expected[part.ordinal()] = Math.max(0, left - BodyConditionRules.bleedPoints(tier));
                }
                check(Arrays.equals(round.pool(), expected), "tier " + tier + " bled " + Arrays.toString(round.pool())
                        + ", expected " + Arrays.toString(expected));
            }
            check(round.body.health(BodyPart.LEFT_ARM) == 0 && round.body.health(BodyPart.RIGHT_ARM) == 0,
                    "destroyed parts stay at 0 and nothing overflowed");
            for (int tier = 1; tier < BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
                check(!round.victim.hasStatusEffect(BodyConditionEffects.bleeding(tier)), "only one tier shows");
            }
            check(GameFunctions.isPlayerPlayingAndAlive(round.victim), "the victim lives");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Minor bleeding stops by itself 15 s after its part's last bleeding wound and moderate after 60 s (owner
     * 2026-12-01), each part on its own age; a new bleeding wound on a part restarts that part's count; heavy bleeding
     * never stops; fractures stay.
     * 小流血在其部位最近一次出血伤口 15 秒后自行止住，中等出血 60 秒后（所有者 2026-12-01），每个部位按自己的时长计；部位上新的
     * 出血伤口重新计算该部位的时长；大出血不会止住；骨折保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void minorAndModerateBleedingStopByThemselves(TestContext context) {
        Round round = new Round(context, "self_stop");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            // One tier's worth of sharp points at u = 0: minor. / 一级的利器伤点数，u = 0：小流血。
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(1)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 1, "minor: " + round.condition.bleedingTier());
            BodyConditions.fracture(round.victim, BodyPart.LEFT_LEG);
            int minorStop = BodyConditionRules.bleedSelfStopTicks(1);
            round.tickKeepingAlive(minorStop - 1);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 1, "minor still bleeds one tick before " + minorStop);
            round.tickKeepingAlive(1);
            check(round.condition.bleedingTier() == 0 && !round.condition.isBleeding(BodyPart.CHEST)
                    && round.condition.credit(BodyPart.CHEST) == null, "minor stopped after " + minorStop + " ticks");
            check(!round.victim.hasStatusEffect(BodyConditionEffects.minorBleeding()), "its effect is gone");
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the fracture stays");

            // Moderate on the abdomen; a minor wound on the head halfway has its own age. / 腹部中等出血；中途头部的
            // 小流血有自己的时长。
            wounds.onWound(round.stab(BodyPart.ABDOMEN), lost(BodyPart.ABDOMEN, tiers(2)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.ABDOMEN) == 2, "moderate: " + round.condition.bleedingTier());
            int moderateStop = BodyConditionRules.bleedSelfStopTicks(2);
            round.tickKeepingAlive(moderateStop / 2);
            wounds.onWound(round.stab(BodyPart.HEAD), lost(BodyPart.HEAD, tiers(1)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.HEAD) == 1 && round.condition.bleedAge(BodyPart.HEAD) == 0
                    && round.condition.bleedingTier(BodyPart.ABDOMEN) == 2
                    && round.condition.bleedAge(BodyPart.ABDOMEN) == moderateStop / 2,
                    "the head's wound starts the head's count and leaves the abdomen's");
            round.tickKeepingAlive(1);
            check(round.victim.hasStatusEffect(BodyConditionEffects.moderateBleeding())
                    && round.victim.hasStatusEffect(BodyConditionEffects.minorBleeding()), "one effect per tier present");
            round.tickKeepingAlive(minorStop - 1);
            check(!round.condition.isBleeding(BodyPart.HEAD) && round.condition.bleedingTier(BodyPart.ABDOMEN) == 2,
                    "the head's minor bleeding stopped on its own age, the abdomen still bleeds");
            round.tickKeepingAlive(moderateStop - 1 - round.condition.bleedAge(BodyPart.ABDOMEN));
            check(round.condition.bleedingTier(BodyPart.ABDOMEN) == 2,
                    "moderate still bleeds one tick before " + moderateStop);
            round.tickKeepingAlive(1);
            check(round.condition.bleedingTier() == 0, "moderate stopped " + moderateStop + " ticks after its last wound");

            // A new bleeding wound on a bleeding part restarts that part's count. / 出血部位上的新出血伤口重新计时。
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(1)));
            wounds.settle();
            round.tickKeepingAlive(minorStop / 2);
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(1)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2 && round.condition.bleedAge(BodyPart.CHEST) == 0,
                    "the chest worsens to moderate and its count restarts");
            round.tickKeepingAlive(minorStop);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2, "now it lasts as moderate");

            // Heavy never stops. / 大出血不会止住。
            check(BodyConditions.stopAllBleeding(round.victim), "every part stops");
            round.body.restoreAll();
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(3)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 3, "heavy: " + round.condition.bleedingTier());
            check(BodyConditionRules.bleedSelfStopTicks(3) == 0 && BodyConditionRules.bleedSelfStopTicks(4) == 0,
                    "heavy and catastrophic have no self-stop");
            round.tickKeepingAlive(moderateStop + 20);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 3, "heavy still bleeds");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Each bleeding part is its own source on its own timer (owner 2026-12-01): a minor chest and two heavy limbs bleed
     * every living part at their own intervals, the damage adds up, the mirror effects show one effect per tier with
     * amplifier = parts at that tier - 1, each part keeps its own credit, and a part at 0 stops bleeding; a roll on a
     * part at 0 makes it bleed nothing.
     * 每个出血部位都是一个独立计时的来源（所有者 2026-12-01）：小流血的胸部与两处大出血的肢体按各自的间隔让每个存活部位流血，伤害
     * 叠加；镜像效果每个等级一个，效果等级 = 处于该等级的部位数 - 1；每个部位保留自己的归属；为 0 的部位止血；对为 0 的部位掷骰
     * 不会让它出血。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eachBleedingPartIsItsOwnSource(TestContext context) {
        Round round = new Round(context, "per_part");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(1)));
            wounds.onWound(round.stab(BodyPart.LEFT_LEG), lost(BodyPart.LEFT_LEG, tiers(3)));
            wounds.onWound(round.stab(BodyPart.RIGHT_ARM), lost(BodyPart.RIGHT_ARM, tiers(3)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 1 && round.condition.bleedingTier(BodyPart.LEFT_LEG) == 3
                    && round.condition.bleedingTier(BodyPart.RIGHT_ARM) == 3, "minor chest, heavy leg and arm");
            for (BodyPart part : List.of(BodyPart.CHEST, BodyPart.LEFT_LEG, BodyPart.RIGHT_ARM)) {
                check(round.attacker.getUuid().equals(round.condition.credit(part)), "each part is credited: " + part);
            }
            int[] expected = round.pool();
            int heavy = BodyConditionRules.bleedInterval(3);
            int minor = BodyConditionRules.bleedInterval(1);
            check(heavy < minor && minor < 2 * heavy, "the test's timeline: " + heavy + ", " + minor);

            round.tick(1);
            check(amplifier(round.victim, BodyConditionEffects.minorBleeding()) == 0, "one minor part: amplifier 0");
            check(amplifier(round.victim, BodyConditionEffects.heavyBleeding()) == 1, "two heavy parts: amplifier 1");
            check(!round.victim.hasStatusEffect(BodyConditionEffects.moderateBleeding())
                    && !round.victim.hasStatusEffect(BodyConditionEffects.catastrophicBleeding()), "no other tier");

            round.tick(heavy - 2);
            check(Arrays.equals(round.pool(), expected), "nothing before the heavy interval");
            round.tick(1);
            subtract(expected, 2 * BodyConditionRules.bleedPoints(3));
            check(Arrays.equals(round.pool(), expected), "two heavy sources add up: " + Arrays.toString(round.pool()));
            round.tick(minor - heavy);
            subtract(expected, BodyConditionRules.bleedPoints(1));
            check(Arrays.equals(round.pool(), expected), "the minor chest ticks on its own timer: "
                    + Arrays.toString(round.pool()));
            round.tick(2 * heavy - minor);
            subtract(expected, 2 * BodyConditionRules.bleedPoints(3));
            check(Arrays.equals(round.pool(), expected), "the heavy parts tick again: " + Arrays.toString(round.pool()));

            round.body.setHealth(BodyPart.RIGHT_ARM, 0);
            round.tick(1);
            check(!round.condition.isBleeding(BodyPart.RIGHT_ARM) && round.condition.credit(BodyPart.RIGHT_ARM) == null,
                    "a part at 0 stops bleeding");
            check(amplifier(round.victim, BodyConditionEffects.heavyBleeding()) == 0, "one heavy part left");
            wounds.onWound(round.stab(BodyPart.RIGHT_ARM), lost(BodyPart.RIGHT_ARM, tiers(3)));
            wounds.settle();
            check(!round.condition.isBleeding(BodyPart.RIGHT_ARM), "a part at 0 does not start bleeding");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The bleeding API of the medical items: {@code setBleedingTier} only lowers, keeps the timer and credit of a part
     * still bleeding and restarts its age, and clears them all at 0; {@code stopAllBleeding} stops every part; with
     * health mode off both do nothing and the per-part read answers 0.
     * 医疗物品的出血接口：{@code setBleedingTier} 只降低，仍在出血的部位保留计时与归属、时长重新计，降到 0 时全部清空；
     * {@code stopAllBleeding} 让所有部位止血；血量模式关闭时二者都不做任何事，按部位的读取返回 0。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBleedingApiLowersAndStops(TestContext context) {
        Round round = new Round(context, "api");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(4)));
            wounds.onWound(round.stab(BodyPart.LEFT_ARM), lost(BodyPart.LEFT_ARM, tiers(1)));
            wounds.settle();
            round.tick(10);
            check(round.condition.bleedTimer(BodyPart.CHEST) == 10 && round.condition.bleedAge(BodyPart.CHEST) == 10,
                    "the chest counts");
            check(!BodyConditions.setBleedingTier(victim, BodyPart.CHEST, 4)
                    && !BodyConditions.setBleedingTier(victim, BodyPart.CHEST, 9), "never raises or keeps");
            check(!BodyConditions.setBleedingTier(victim, BodyPart.HEAD, 0), "a part that does not bleed");
            check(BodyConditions.setBleedingTier(victim, BodyPart.CHEST, 2), "lowered to moderate");
            check(BodyConditions.bleedingTier(victim, BodyPart.CHEST) == 2 && round.condition.bleedTimer(BodyPart.CHEST) == 10
                    && round.condition.bleedAge(BodyPart.CHEST) == 0
                    && round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST)),
                    "a part still bleeding keeps its timer and credit, its age restarts");
            round.tick(1);
            check(amplifier(victim, BodyConditionEffects.moderateBleeding()) == 0
                    && !victim.hasStatusEffect(BodyConditionEffects.catastrophicBleeding()), "the mirrors follow");
            check(BodyConditions.setBleedingTier(victim, BodyPart.CHEST, -3), "below 0 is 0");
            check(!round.condition.isBleeding(BodyPart.CHEST) && round.condition.bleedTimer(BodyPart.CHEST) == 0
                    && round.condition.bleedAge(BodyPart.CHEST) == 0 && round.condition.credit(BodyPart.CHEST) == null,
                    "stopped: timer, age and credit cleared");
            check(round.condition.bleedingTier(BodyPart.LEFT_ARM) == 1, "the arm is untouched");

            wounds.onWound(round.stab(BodyPart.HEAD), lost(BodyPart.HEAD, tiers(2)));
            wounds.settle();
            BodyConditions.fracture(victim, BodyPart.RIGHT_LEG);
            check(BodyConditions.stopAllBleeding(victim), "every part stops");
            check(round.condition.bleedingTier() == 0 && round.condition.isFractured(BodyPart.RIGHT_LEG),
                    "no part bleeds, the fracture stays");
            check(!BodyConditions.stopAllBleeding(victim), "nothing left to stop");

            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(2)));
            wounds.settle();
            round.mode.setEnabled(false);
            check(BodyConditions.bleedingTier(victim, BodyPart.CHEST) == 0 && BodyConditions.bleedingTier(victim) == 0,
                    "off: the reads answer 0");
            check(!BodyConditions.setBleedingTier(victim, BodyPart.CHEST, 0) && !BodyConditions.stopAllBleeding(victim),
                    "off: the writes do nothing");
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2, "the state is kept");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A lowered tier's self-stop time counts from the lowering: a moderate chest older than the minor self-stop time,
     * lowered one step to minor, keeps bleeding at the next tick and stops only a full minor self-stop time later.
     * 降级后的自行止住时间从降级时起算：一处已超过小流血自行止住时间的中等出血胸部降一级为小流血后，下一刻仍在出血，要再过完整的
     * 小流血自行止住时间才止住。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLoweredTierStopsByItselfFromTheLowering(TestContext context) {
        Round round = new Round(context, "lowered_age");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(2)));
            wounds.settle();
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2, "a moderate chest");
            int minorStop = BodyConditionRules.bleedSelfStopTicks(1);
            check(minorStop > 0 && minorStop < BodyConditionRules.bleedSelfStopTicks(2), "the test's timeline");
            round.tick(minorStop + 10);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 2
                    && round.condition.bleedAge(BodyPart.CHEST) == minorStop + 10, "still moderate, older than minor's stop");
            check(BodyConditions.setBleedingTier(victim, BodyPart.CHEST, 1), "one step down");
            round.tick(1);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 1 && round.condition.bleedAge(BodyPart.CHEST) == 1,
                    "one step is no full stop");
            round.tick(minorStop - 2);
            check(round.condition.isBleeding(BodyPart.CHEST), "minor until its own self-stop time");
            round.tick(1);
            check(!round.condition.isBleeding(BodyPart.CHEST) && round.condition.credit(BodyPart.CHEST) == null,
                    "stopped a minor self-stop time after the lowering");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A bleed tick that leaves the head at 0 kills with sparkdlc:bleed_out. The attacker is stored as the credit, but
     * a test player never joins, so it is not online and nobody is credited, as for a player who left.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bleedingOutKillsWithTheCredit(TestContext context) {
        Round round = new Round(context, "bleed_out");
        listen();
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(4)));
            wounds.settle();
            check(round.attacker.getUuid().equals(round.condition.credit(BodyPart.CHEST)),
                    "the attacker is stored as the chest's credit");
            round.body.setHealth(BodyPart.HEAD, 3);
            for (int tick = 0; tick < BodyConditionRules.bleedInterval(4); tick++) {
                BodyConditionService.tick(round.victim);
            }
            check(!GameFunctions.isPlayerPlayingAndAlive(round.victim), "the victim bled out");
            Death death = DEATHS.get(round.victim.getUuid());
            check(death != null && SparkDlcDeathReasons.BLEED_OUT.equals(death.reason()) && death.killer() == null,
                    "bleed_out, nobody online to credit: " + death);
            check(round.condition.isClear(), "a death clears the conditions");
            check(!round.victim.hasStatusEffect(BodyConditionEffects.catastrophicBleeding()), "and their effects");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A fracture gives broken_bone and pain; amplifier = fractured limbs - 1; a destroyed arm is impaired but adds
     * nothing to broken_bone; healing.
     * 骨折带来 broken_bone 与疼痛；等级 = 骨折的肢体数 - 1；损毁的手臂算受损，但不计入 broken_bone；治疗。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFractureShowsBrokenBoneAndPain(TestContext context) {
        Round round = new Round(context, "fracture");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            check(BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "the leg breaks");
            check(!BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "a broken leg does not break again");
            check(!BodyConditions.fracture(victim, BodyPart.CHEST), "the chest is no limb");
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0, "broken_bone 0");
            check(victim.hasStatusEffect(BodyConditionEffects.pain()), "pain");
            check(!victim.hasStatusEffect(BodyConditionEffects.tremor()), "no tremor yet");
            StatusEffectInstance shown = victim.getStatusEffect(BodyConditionEffects.brokenBone());
            check(shown.isInfinite() && !shown.shouldShowParticles() && shown.shouldShowIcon(), "a quiet mirror");
            BodyConditionService.tick(victim);
            check(victim.getStatusEffect(BodyConditionEffects.brokenBone()) == shown, "not re-added every tick");

            check(BodyConditions.fracture(victim, BodyPart.RIGHT_LEG), "the other leg breaks");
            round.body.setHealth(BodyPart.RIGHT_ARM, 0);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 1,
                    "two legs: broken_bone 1, the destroyed arm adds nothing");
            check(BodyConditions.impairedLegCount(victim) == 2 && BodyConditions.impairedArms(victim)
                    .equals(EnumSet.of(BodyPart.RIGHT_ARM)), "the API counts them, the destroyed arm as impaired");

            check(BodyConditions.healOneFracture(victim) == BodyPart.LEFT_LEG, "legs heal first");
            check(!BodyConditions.healFracture(victim, BodyPart.RIGHT_ARM), "a destroyed limb does not heal");
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0, "one leg left: broken_bone 0");

            round.body.setHealth(BodyPart.ABDOMEN, 0);
            BodyConditions.healOneFracture(victim);
            round.body.setHealth(BodyPart.RIGHT_ARM, 5);
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "nothing broken any more");
            check(BodyConditions.isStomachDestroyed(victim) && victim.hasStatusEffect(BodyConditionEffects.pain()),
                    "a destroyed stomach hurts too");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A destroyed limb that is not fractured is impaired (pain, the API) but adds nothing to broken_bone: its going
     * dark on the body HUD shows it, as for the stomach. A fractured limb keeps showing its fracture when it is
     * destroyed and after it is restored (owner 2026-12-05).
     * 未骨折的损毁肢体算受损（疼痛、接口），但不计入 broken_bone：与胃部一样，由部位血量 HUD 上该部位变暗来显示。骨折的肢体在
     * 损毁时与恢复后都继续显示其骨折（所有者 2026-12-05）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aDestroyedLimbRaisesNoFractureEffect(TestContext context) {
        Round round = new Round(context, "destroyed_limb");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "a destroyed leg alone: no effect");
            check(BodyConditions.impairedLegCount(victim) == 1 && victim.hasStatusEffect(BodyConditionEffects.pain()),
                    "it is impaired all the same: pain");

            check(BodyConditions.fracture(victim, BodyPart.RIGHT_LEG), "the other leg breaks");
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0
                    && drawsIcon(victim, BodyConditionEffects.brokenBone()), "the fractured leg shows, counted alone");

            round.body.setHealth(BodyPart.RIGHT_LEG, 0);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0
                    && drawsIcon(victim, BodyConditionEffects.brokenBone()), "fractured and destroyed: still shown");
            check(round.condition.isFractured(BodyPart.RIGHT_LEG) && BodyConditions.impairedLegCount(victim) == 2,
                    "the fracture is kept and both legs are impaired");

            round.body.setHealth(BodyPart.RIGHT_LEG, 5);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0
                    && drawsIcon(victim, BodyConditionEffects.brokenBone()), "restored: its fracture still shows");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Whatever is fractured, arms, legs and feet, it is one effect, broken_bone (owner 2026-12-04): its amplifier
     * counts every fractured limb and foot, destroyed or not (owner 2026-12-05), and it always draws its HUD icon; a
     * tick that changes nothing sends nothing;
     * whatever else removes the effect or takes its icon away is undone at the next tick, the icon in place (updated
     * and sent again, never removed).
     * 无论哪里骨折（手臂、腿或脚），都只有一个效果 broken_bone（所有者 2026-12-04）：其等级统计所有已骨折的肢体与脚（无论是否
     * 损毁，所有者 2026-12-05），并始终绘制 HUD 图标；没有变化的刻不发送任何东西；被别的东西移除、或图标被别的东西去掉时，
     * 下一刻即被纠正，图标就地恢复（更新并重新发送，绝不移除）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyFractureIsOneBrokenBone(TestContext context) {
        Round round = new Round(context, "one_effect");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            RegistryEntry<StatusEffect> bone = BodyConditionEffects.brokenBone();
            List<Packet<?>> sent = round.effectPackets();
            BodyConditions.fracture(victim, BodyPart.LEFT_FOOT);
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 0 && drawsIcon(victim, bone), "a foot alone: broken_bone 0, its icon drawn");
            BodyConditions.fracture(victim, BodyPart.LEFT_ARM);
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 1 && drawsIcon(victim, bone), "a foot and an arm: broken_bone 1");
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            sent.clear();
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 2 && drawsIcon(victim, bone), "a leg too: broken_bone 2");
            check(sentWithIcon(sent, bone, true) == 1 && sentWithIcon(sent, bone, false) == 0,
                    "the client is told once, with the icon: " + sent.size());
            sent.clear();
            BodyConditionService.tick(victim);
            check(sent.isEmpty(), "a tick that changes nothing sends nothing");

            for (BodyPart part : BodyPart.values()) {
                if (BodyConditionRules.isLimb(part)) {
                    BodyConditions.fracture(victim, part);
                }
            }
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 5 && drawsIcon(victim, bone), "every arm, leg and foot: broken_bone 5");

            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            round.body.setHealth(BodyPart.RIGHT_ARM, 0);
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 5 && drawsIcon(victim, bone),
                    "two of them destroyed: still counted, broken_bone 5");
            round.body.setHealth(BodyPart.LEFT_LEG, 5);
            round.body.setHealth(BodyPart.RIGHT_ARM, 5);
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 5, "restored: still counted");

            victim.removeStatusEffect(bone);
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 5 && drawsIcon(victim, bone), "removed by something else: put back");
            StatusEffectInstance shown = victim.getStatusEffect(bone);
            victim.addStatusEffect(new StatusEffectInstance(bone, StatusEffectInstance.INFINITE, 5, false, false, false));
            check(victim.getStatusEffect(bone) == shown && !drawsIcon(victim, bone), "something else takes its icon away");
            sent.clear();
            BodyConditionService.tick(victim);
            check(victim.getStatusEffect(bone) == shown && drawsIcon(victim, bone), "undone at the next tick, in place");
            check(sent.stream().noneMatch(RemoveEntityStatusEffectS2CPacket.class::isInstance)
                    && sentWithIcon(sent, bone, true) == 1, "and the client is told, with no removal: " + sent.size());

            BodyConditions.healFracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            check(amplifier(victim, bone) == 4 && drawsIcon(victim, bone), "a leg healed: broken_bone 4");
            for (BodyPart part : BodyPart.values()) {
                if (BodyConditionRules.isLimb(part)) {
                    BodyConditions.healFracture(victim, part);
                }
            }
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(bone), "nothing fractured: no effect");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A foot (2026-12-01) is a limb: a wound on it rolls a fracture; a fractured or destroyed foot hurts and is
     * impaired for the API; a fractured foot counts in broken_bone like any limb, destroyed or not (owner 2026-12-05;
     * amplifier = those feet - 1 here, nothing else being fractured), a destroyed one that is not fractured adds
     * nothing; sedation takes the pain; a reset and health mode off take the mirror off.
     * 脚（2026-12-01）是肢体：脚上的伤口会掷骨折骰；骨折或损毁的脚带来疼痛，在接口里算受损；已骨折的脚与其他肢体一样计入
     * broken_bone，无论是否损毁（所有者 2026-12-05；此处没有别的骨折，等级 = 这样的脚数 - 1）；未骨折的损毁脚不计入；镇静消除疼痛；重置与
     * 关闭血量模式移除镜像效果。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFootFracturesFromAWoundAndHurts(TestContext context) {
        Round round = new Round(context, "foot");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            check(BodyConditionRules.isLimb(BodyPart.LEFT_FOOT) && BodyConditionRules.isFoot(BodyPart.RIGHT_FOOT)
                    && !BodyConditionRules.isLeg(BodyPart.LEFT_FOOT) && !BodyConditionRules.isArm(BodyPart.LEFT_FOOT)
                    && !BodyConditionRules.isFoot(BodyPart.LEFT_LEG), "a foot is a limb, neither leg nor arm");

            // 10 sharp points at u = 0.5: floor(10 / 35 + 0.5) = 0, no bleeding; the fracture chance is
            // 1 - exp(-0.3 * 5 / 30) ≈ 0.049, so 0.5 does not fracture and 0 does.
            // u = 0.5 时 10 点锐器伤：floor(10 / 35 + 0.5) = 0，不出血；骨折概率约 0.049，因此 0.5 不骨折，0 骨折。
            FixedRandom random = new FixedRandom(0.5);
            BodyConditionWounds wounds = new BodyConditionWounds(random);
            wounds.onWound(round.stab(BodyPart.LEFT_FOOT), lost(BodyPart.LEFT_FOOT, 10));
            wounds.settle();
            check(random.draws == 2 && !round.condition.isFractured(BodyPart.LEFT_FOOT)
                    && !round.condition.isBleeding(BodyPart.LEFT_FOOT),
                    "a bleed roll and a fracture roll on the foot, 0.5 is above the sharp chance of 10: " + random.draws);
            random.value = 0.0;
            wounds.onWound(round.stab(BodyPart.LEFT_FOOT), lost(BodyPart.LEFT_FOOT, 10));
            wounds.settle();
            check(round.condition.isFractured(BodyPart.LEFT_FOOT) && BodyConditions.isFractured(victim, BodyPart.LEFT_FOOT),
                    "u = 0 fractures the foot");
            check(!round.condition.isFractured(BodyPart.LEFT_LEG), "only the foot");

            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0, "broken_bone 0");
            check(victim.hasStatusEffect(BodyConditionEffects.pain()), "a broken foot hurts");
            StatusEffectInstance shown = victim.getStatusEffect(BodyConditionEffects.brokenBone());
            check(shown.isInfinite() && !shown.shouldShowParticles() && shown.shouldShowIcon(), "a quiet mirror");

            round.body.setHealth(BodyPart.RIGHT_FOOT, 0);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0,
                    "a destroyed foot adds nothing to broken_bone: the fractured foot is counted alone");
            check(BodyConditions.impairedFootCount(victim) == 2 && BodyConditions.impairedFeet(victim)
                    .equals(EnumSet.of(BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT)) && BodyConditions.impairedLegCount(victim) == 0
                    && BodyConditions.impairedArmCount(victim) == 0,
                    "the API counts the feet apart, the destroyed one as impaired");
            check(victim.hasStatusEffect(BodyConditionEffects.pain()), "both hurt");

            // Fractured and destroyed: still shown (owner 2026-12-05). / 既骨折又损毁：仍然显示（所有者 2026-12-05）。
            int leftFoot = round.body.health(BodyPart.LEFT_FOOT);
            round.body.setHealth(BodyPart.LEFT_FOOT, 0);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0
                    && round.condition.isFractured(BodyPart.LEFT_FOOT) && BodyConditions.impairedFootCount(victim) == 2
                    && victim.hasStatusEffect(BodyConditionEffects.pain()),
                    "two destroyed feet: the fractured one still shows, and they still hurt");
            round.body.setHealth(BodyPart.LEFT_FOOT, leftFoot);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0, "restored: its fracture still shows");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.pain())
                    && victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "sedation takes the pain, not the mirror");
            victim.removeStatusEffect(BodyConditionEffects.sedation());

            check(BodyConditions.healOneFracture(victim) == BodyPart.LEFT_FOOT, "the foot fracture heals");
            round.body.setHealth(BodyPart.RIGHT_FOOT, 20);
            BodyConditions.fracture(victim, BodyPart.RIGHT_FOOT);
            BodyConditionService.tick(victim);
            check(amplifier(victim, BodyConditionEffects.brokenBone()) == 0, "one foot again");
            round.mode.setEnabled(false);
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "health mode off takes broken_bone off");
            round.mode.setEnabled(true);
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "and on puts it back");
            BodyConditionService.reset(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "a reset takes it off");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** 200 ticks of pain bring tremor; sedation or Last Stand take both away; Fear brings tremor alone. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void painBringsTremorAndSedationTakesThemAway(TestContext context) {
        Round round = new Round(context, "tremor");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            BodyConditions.fracture(victim, BodyPart.LEFT_ARM);
            for (int tick = 1; tick < BodyConditionRules.PAIN_TICKS_FOR_TREMOR; tick++) {
                BodyConditionService.tick(victim);
            }
            check(!victim.hasStatusEffect(BodyConditionEffects.tremor()), "199 ticks of pain");
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.tremor()), "200 ticks of pain tremble");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), 100));
            BodyConditionService.tick(victim);
            check(BodyConditions.isSedated(victim) && !victim.hasStatusEffect(BodyConditionEffects.pain())
                    && !victim.hasStatusEffect(BodyConditionEffects.tremor()), "sedation takes both away");
            victim.removeStatusEffect(BodyConditionEffects.sedation());
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.pain())
                    && !victim.hasStatusEffect(BodyConditionEffects.tremor()), "pain is back, its count starts over");

            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.lastStand(), 100));
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.pain()), "Last Stand sedates");
            victim.removeStatusEffect(BodyConditionEffects.lastStand());

            BodyConditions.healOneFracture(victim);
            victim.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.fear(), 100));
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.pain())
                    && victim.hasStatusEffect(BodyConditionEffects.tremor()), "fear trembles without pain");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** The strain lands on the one limb, down to 0, and never overflows. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theStrainOfABrokenLimbIsContained(TestContext context) {
        Round round = new Round(context, "strain");
        try {
            round.begin(true);
            round.body.setHealth(BodyPart.LEFT_ARM, 2);
            AttackOutcome outcome = BodyConditions.strain(round.victim, BodyPart.LEFT_ARM, 3);
            check(outcome == AttackOutcome.WOUNDED, "the strain lands: " + outcome);
            round.checkPool("down to 0", 35, 85, 70, 0, 60, 65, 65, 20, 20);
            BodyConditions.strain(round.victim, BodyPart.LEFT_ARM, 6);
            round.checkPool("nothing overflows", 35, 85, 70, 0, 60, 65, 65, 20, 20);
            check(BodyConditions.strain(round.victim, BodyPart.HEAD, 6) == AttackOutcome.VOIDED, "limbs only");
            BodyConditions.strain(round.victim, BodyPart.RIGHT_FOOT, 25);
            round.checkPool("a foot is a limb, contained too", 35, 85, 70, 0, 60, 65, 65, 20, 0);
            BodyConditionService.settleWounds();
            check(round.condition.bleedingTier() == 0, "a strain is no wound");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The owner gets the per-part tiers and the fractures; anyone else the per-part tiers alone (drips per part). The
     * retired one-tier formats still read as they did.
     * 拥有者得到各部位等级与骨折；其他人只得到各部位等级（按部位滴血）。已退役的单一等级格式仍按原样读取。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSyncPacketDependsOnTheRecipient(TestContext context) {
        Round round = new Round(context, "sync");
        try {
            round.begin(true);
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(2)));
            wounds.onWound(round.stab(BodyPart.LEFT_LEG), lost(BodyPart.LEFT_LEG, tiers(4)));
            wounds.settle();
            BodyConditions.fracture(round.victim, BodyPart.RIGHT_LEG);
            check(round.condition.bleedingTier(BodyPart.LEFT_LEG) == 4, "a catastrophic leg");

            RegistryByteBuf owner = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            round.condition.writeSyncPacket(owner, round.victim);
            check(owner.getByte(0) == BodyConditionComponent.FORMAT_PARTS_FULL, "the owner's packet is full");
            BodyConditionComponent mine = new BodyConditionComponent(round.victim);
            mine.applySyncPacket(owner);
            check(mine.bleedingTier(BodyPart.CHEST) == 2 && mine.bleedingTier(BodyPart.LEFT_LEG) == 4
                    && mine.bleedingTier() == 4 && !mine.isBleeding(BodyPart.HEAD)
                    && mine.isFractured(BodyPart.RIGHT_LEG), "the owner sees the per-part tiers and fractures");
            check(owner.readableBytes() == 0, "the owner's packet is read to its end");

            RegistryByteBuf other = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            round.condition.writeSyncPacket(other, round.attacker);
            check(other.getByte(0) == BodyConditionComponent.FORMAT_PARTS
                    && other.readableBytes() == 2 + BodyPart.values().length,
                    "anyone else gets the format, the count and a byte per part: " + other.readableBytes());
            BodyConditionComponent theirs = new BodyConditionComponent(round.victim);
            theirs.applySyncPacket(other);
            check(theirs.bleedingTier(BodyPart.CHEST) == 2 && theirs.bleedingTier(BodyPart.LEFT_LEG) == 4
                    && !theirs.isFractured(BodyPart.RIGHT_LEG), "anyone else sees the per-part tiers alone");

            RegistryByteBuf retiredFull = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            retiredFull.writeByte(BodyConditionComponent.FORMAT_FULL);
            retiredFull.writeByte(3);
            retiredFull.writeVarInt((1 << BodyPart.HEAD.ordinal()) | (1 << BodyPart.LEFT_ARM.ordinal()));
            retiredFull.writeVarInt(1 << BodyPart.LEFT_LEG.ordinal());
            BodyConditionComponent retired = new BodyConditionComponent(round.victim);
            retired.applySyncPacket(retiredFull);
            check(retired.bleedingTier(BodyPart.HEAD) == 3 && retired.bleedingTier(BodyPart.LEFT_ARM) == 3
                    && !retired.isBleeding(BodyPart.CHEST) && retired.isFractured(BodyPart.LEFT_LEG),
                    "the retired owner format: each marked part at the tier");
            RegistryByteBuf retiredTier = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            retiredTier.writeByte(BodyConditionComponent.FORMAT_TIER);
            retiredTier.writeByte(2);
            retired.applySyncPacket(retiredTier);
            check(retired.bleedingTier(BodyPart.CHEST) == 2 && retired.bleedingTier() == 2,
                    "the retired tier format: the chest at the tier");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The per-part bleeding is saved under new keys and read back; the former one-tier keys still read, each marked
     * part with the one tier, timer, age and credit, and are never written.
     * 按部位的出血存在新键下并能读回；旧的单一等级键仍可读取，每个被标记的部位得到原先唯一的等级、计时、时长与归属，且不再写出。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSavedDataKeepsEachPartAndReadsTheFormerKeys(TestContext context) {
        Round round = new Round(context, "nbt");
        try {
            round.begin(true);
            RegistryWrapper.WrapperLookup lookup = round.world.getRegistryManager();
            UUID credit = round.attacker.getUuid();
            NbtCompound former = new NbtCompound();
            former.putInt("BleedTier", 3);
            former.putInt("BleedingParts", (1 << BodyPart.CHEST.ordinal()) | (1 << BodyPart.LEFT_LEG.ordinal()));
            former.putInt("BleedTimer", 7);
            former.putInt("BleedAge", 9);
            former.putUuid("BleedCredit", credit);
            former.putInt("Fractures", 1 << BodyPart.RIGHT_ARM.ordinal());
            BodyConditionComponent loaded = new BodyConditionComponent(round.victim);
            loaded.readFromNbt(former, lookup);
            for (BodyPart part : List.of(BodyPart.CHEST, BodyPart.LEFT_LEG)) {
                check(loaded.bleedingTier(part) == 3 && loaded.bleedTimer(part) == 7 && loaded.bleedAge(part) == 9
                        && credit.equals(loaded.credit(part)), "the former keys give " + part + " the one bleeding");
            }
            check(!loaded.isBleeding(BodyPart.HEAD) && loaded.isFractured(BodyPart.RIGHT_ARM), "the rest as saved");

            NbtCompound saved = new NbtCompound();
            loaded.writeToNbt(saved, lookup);
            check(saved.contains("Bleeding") && !saved.contains("BleedTier") && !saved.contains("BleedingParts")
                    && !saved.contains("BleedCredit"), "only the new keys are written: " + saved);
            BodyConditionComponent again = new BodyConditionComponent(round.victim);
            again.readFromNbt(saved, lookup);
            for (BodyPart part : BodyPart.values()) {
                check(again.bleedingTier(part) == loaded.bleedingTier(part)
                        && again.bleedTimer(part) == loaded.bleedTimer(part)
                        && again.bleedAge(part) == loaded.bleedAge(part)
                        && Objects.equals(again.credit(part), loaded.credit(part)), "round trip: " + part);
            }
            NbtCompound empty = new NbtCompound();
            new BodyConditionComponent(round.victim).writeToNbt(empty, lookup);
            check(empty.isEmpty(), "nothing is written for nothing: " + empty);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /** With health mode off nothing happens, and switching it off takes the mirror effects away. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffNothingChanges(TestContext context) {
        Round round = new Round(context, "off");
        try {
            round.begin(false);
            ServerPlayerEntity victim = round.victim;
            check(!BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "no fracture");
            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(4)));
            wounds.settle();
            check(round.condition.isClear(), "no roll");
            check(BodyConditions.strain(victim, BodyPart.LEFT_ARM, 3) == AttackOutcome.VOIDED, "no strain");
            BodyConditionService.tick(victim);
            check(victim.getStatusEffects().isEmpty(), "no effect");

            round.mode.setEnabled(true);
            BodyConditions.fracture(victim, BodyPart.LEFT_LEG);
            BodyConditionService.tick(victim);
            check(victim.hasStatusEffect(BodyConditionEffects.brokenBone()), "on: the leg shows");
            round.mode.setEnabled(false);
            check(BodyConditions.impairedLegCount(victim) == 0, "off: the API answers nothing");
            BodyConditionService.tick(victim);
            check(!victim.hasStatusEffect(BodyConditionEffects.brokenBone())
                    && !victim.hasStatusEffect(BodyConditionEffects.pain()), "off: the mirrors are gone");
            check(round.condition.isFractured(BodyPart.LEFT_LEG), "the state is kept, like the pool");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * {@code /sparkdlc healthMode reset} is a full reset of the body, as Wathe's {@code ResetPlayer} is: the pool and
     * the maxima back to their base and every condition gone with its mirror effects (it used to restore the pool
     * only, so a reset player went on bleeding). {@code set} refuses 0 for a vital part, before the selector runs and
     * without touching anyone: a living player with a lethal pool would die of the next scratch. A limb or a foot may
     * still be set to 0 and a vital part to 1.
     * {@code /sparkdlc healthMode reset} 与 Wathe 的 {@code ResetPlayer} 一样是对身体的完整重置：血量池与上限恢复为基础值，所有
     * 伤病状态连同镜像效果一并清除（以前只恢复血量池，被重置的玩家仍在出血）。{@code set} 拒绝把要害部位设为 0，在选择器解析之前
     * 拒绝且不改动任何人：血量池处于致死状态的存活玩家会死于下一次擦伤。肢体与脚仍可设为 0，要害部位仍可设为 1。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theHealthModeCommandResetsConditionsAndRefusesAVitalZero(TestContext context) {
        Round round = new Round(context, "command");
        try {
            round.begin(true);
            ServerPlayerEntity victim = round.victim;
            CommandDispatcher<ServerCommandSource> dispatcher =
                    round.world.getServer().getCommandManager().getDispatcher();
            ServerCommandSource source = victim.getCommandSource().withLevel(4).withSilent();

            BodyConditionWounds wounds = new BodyConditionWounds(new FixedRandom(0.0));
            wounds.onWound(round.stab(BodyPart.CHEST), lost(BodyPart.CHEST, tiers(4)));
            wounds.settle();
            check(BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "the leg breaks");
            check(BodyConditions.fracture(victim, BodyPart.RIGHT_FOOT), "a foot breaks");
            round.body.setMaxHealth(BodyPart.ABDOMEN, 40);
            round.body.setHealth(BodyPart.HEAD, 5);
            round.tick(10);
            check(round.condition.bleedingTier(BodyPart.CHEST) == 4 && round.condition.credit(BodyPart.CHEST) != null
                    && round.condition.bleedTimer(BodyPart.CHEST) > 0
                    && victim.hasStatusEffect(BodyConditionEffects.catastrophicBleeding())
                    && victim.hasStatusEffect(BodyConditionEffects.pain())
                    && amplifier(victim, BodyConditionEffects.brokenBone()) == 1, "wounded before the reset");

            int reset;
            try {
                reset = dispatcher.execute("sparkdlc healthMode reset @s", source);
            } catch (CommandSyntaxException e) {
                throw new GameTestException("reset failed: " + e.getMessage());
            }
            check(reset == 1, "one player reset: " + reset);
            check(round.condition.isClear() && !round.condition.isFractured(BodyPart.LEFT_LEG)
                    && !round.condition.isFractured(BodyPart.RIGHT_FOOT),
                    "bleeding, timers, credits, fractures and pain are cleared");
            check(!victim.hasStatusEffect(BodyConditionEffects.catastrophicBleeding())
                    && !victim.hasStatusEffect(BodyConditionEffects.pain())
                    && !victim.hasStatusEffect(BodyConditionEffects.brokenBone()),
                    "the mirror effects are gone: " + victim.getStatusEffects());
            for (BodyPart part : BodyPart.values()) {
                check(round.body.maxHealth(part) == part.maxHealth() && round.body.health(part) == part.maxHealth(),
                        part + " is back at its base maximum");
            }
            round.tick(40);
            check(round.body.totalHealth() == round.body.totalMaxHealth(), "nothing bleeds after the reset");

            // A vital part at 0: refused with its own message, even when the selector finds nobody; nothing changes.
            // 要害部位设为 0：以专门的提示拒绝，选择器选不中任何人时也是如此；什么都不变。
            for (String command : List.of("sparkdlc healthMode set @s head 0", "sparkdlc healthMode set @s chest 0",
                    "sparkdlc healthMode set @a[name=sparkdlc_nobody_here] head 0")) {
                try {
                    dispatcher.execute(command, source);
                    throw new GameTestException("'" + command + "' was accepted");
                } catch (CommandSyntaxException e) {
                    check(e.getRawMessage() instanceof Text text
                            && text.getContent() instanceof TranslatableTextContent content
                            && content.getKey().equals("commands.sparkdlc.healthmode.vital_zero"),
                            "'" + command + "' is refused as a vital part at 0: " + e.getMessage());
                }
            }
            check(!round.body.isLethal() && round.body.totalHealth() == round.body.totalMaxHealth(),
                    "a refused set changed nothing");
            try {
                check(dispatcher.execute("sparkdlc healthMode set @s left_arm 0", source) == 1
                        && round.body.health(BodyPart.LEFT_ARM) == 0, "a limb may be set to 0");
                check(dispatcher.execute("sparkdlc healthMode set @s left_foot 0", source) == 1
                        && round.body.health(BodyPart.LEFT_FOOT) == 0 && !round.body.isLethal(),
                        "a foot is no vital part: it may be set to 0");
                check(dispatcher.execute("sparkdlc healthMode set @s head 1", source) == 1
                        && round.body.health(BodyPart.HEAD) == 1 && !round.body.isLethal(),
                        "a vital part may be set to 1");
            } catch (CommandSyntaxException e) {
                throw new GameTestException("a valid set failed: " + e.getMessage());
            }
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Harness / 测试支架 ----

    /**
     * The body points of a sharp wound that, at u = 0, roll exactly {@code tiers}: {@code tiers} times
     * {@link BodyConditionRules#BLEED_POINTS_PER_TIER}.
     * 在 u = 0 时恰好掷出 {@code tiers} 级的锐器伤口部位点数。
     */
    private static int tiers(int tiers) {
        return (int) Math.ceil(tiers * BodyConditionRules.BLEED_POINTS_PER_TIER);
    }

    private static int[] lost(BodyPart part, int points) {
        int[] lost = new int[BodyPart.values().length];
        lost[part.ordinal()] = points;
        return lost;
    }

    private static void subtract(int[] pool, int points) {
        for (int i = 0; i < pool.length; i++) {
            pool[i] = Math.max(0, pool[i] - points);
        }
    }

    private static int amplifier(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance == null ? -1 : instance.getAmplifier();
    }

    /** Whether {@code effect} is on and draws its HUD icon. / {@code effect} 是否生效并绘制 HUD 图标。 */
    private static boolean drawsIcon(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance instance = player.getStatusEffect(effect);
        return instance != null && instance.shouldShowIcon();
    }

    /**
     * How many of the {@code sent} packets give {@code effect} with its HUD icon as {@code icon} says.
     * {@code sent} 中给予 {@code effect} 且 HUD 图标开关为 {@code icon} 的数据包数量。
     */
    private static long sentWithIcon(List<Packet<?>> sent, RegistryEntry<StatusEffect> effect, boolean icon) {
        return sent.stream().filter(packet -> packet instanceof EntityStatusEffectS2CPacket given
                && given.getEffectId().equals(effect) && given.shouldShowIcon() == icon).count();
    }

    private static synchronized void listen() {
        if (listening) {
            return;
        }
        listening = true;
        KillPlayer.AFTER.register((victim, killer, reason) -> DEATHS.put(victim.getUuid(),
                new Death(killer == null ? null : killer.getUuid(), reason)));
    }

    private record Death(@Nullable UUID killer, Identifier reason) {
    }

    /** A {@link Random} whose every double is {@link #value}, counting the draws. / 每个 double 都是 value 的随机数，并计数。 */
    private static final class FixedRandom extends Random {
        double value;
        int draws;

        FixedRandom(double value) {
            this.value = value;
        }

        @Override
        public double nextDouble() {
            draws++;
            return value;
        }
    }

    /** A faked running round with a fresh attacker and victim; see {@code BodyHitGameTest.Round}. / 伪造的进行中对局。 */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final BodyConditionComponent condition;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1, 2, 1)));
            victim.setPosition(feet);
            attacker.setPosition(feet.add(-2.0, 0.0, 0.0));
            body = BodyHealthComponent.KEY.get(victim);
            condition = BodyConditionComponent.KEY.get(victim);
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, WatheRoles.KILLER);
            game.addRole(victim, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts the victim as alive");
        }

        /** A knife stab by the attacker on {@code part}, as a hit; never landed. / 攻击者对 {@code part} 的一次小刀刺击。 */
        BodyHit stab(BodyPart part) {
            DamageSource source = world.getDamageSources().playerAttack(attacker);
            return BodyHit.of(victim, source, attacker, GameConstants.DeathReasons.KNIFE)
                    .on(EnumSet.of(part), 1.0F).build();
        }

        /** {@code ticks} per-player steps of the service. / 服务的 {@code ticks} 次逐玩家步骤。 */
        void tick(int ticks) {
            for (int tick = 0; tick < ticks; tick++) {
                BodyConditionService.tick(victim);
            }
        }

        /**
         * Like {@link #tick}, restoring the pool whenever the head falls below 10, for a long run of bleeding.
         * 与 {@link #tick} 相同，但头部低于 10 时恢复血量池，用于长时间的出血。
         */
        void tickKeepingAlive(int ticks) {
            for (int tick = 0; tick < ticks; tick++) {
                BodyConditionService.tick(victim);
                if (body.health(BodyPart.HEAD) < 10) {
                    body.restoreAll();
                }
            }
        }

        int[] pool() {
            int[] values = new int[BodyPart.values().length];
            for (BodyPart part : BodyPart.values()) {
                values[part.ordinal()] = body.health(part);
            }
            return values;
        }

        /**
         * The status-effect packets the victim was sent so far (given or removed), a live list the test may clear.
         * 受害者至今被发送的状态效果数据包（给予或移除），是可由测试清空的实时列表。
         */
        List<Packet<?>> effectPackets() {
            return ((DeafNetworkHandler) victim.networkHandler).effectPackets;
        }

        void checkPool(String what, int... expected) {
            check(Arrays.equals(pool(), expected), what + ": expected " + Arrays.toString(expected) + " but was "
                    + Arrays.toString(pool()));
        }

        void restore() {
            BodyConditionService.reset(victim);
            body.restoreAll();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                DEATHS.remove(uuid);
            }
            mode.setEnabled(modeBefore);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-body-condition-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
    }

    /**
     * Sends nothing, and keeps the status-effect packets it was asked to send; its superclass makes it the player's
     * handler. / 不发送任何数据，但记下被要求发送的状态效果数据包。
     */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        final List<Packet<?>> effectPackets = new ArrayList<>();

        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof EntityStatusEffectS2CPacket || packet instanceof RemoveEntityStatusEffectS2CPacket) {
                effectPackets.add(packet);
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
