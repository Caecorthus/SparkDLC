package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.LethalOverflow;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.RegistryWrapper;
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
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The two per-player seams of the body-health pool and the raised maxima: a coverage rule puts a player on the pool in
 * a round whose health mode is off ({@link BodyPoolCoverage}: weapon hits and vanilla damage land on the pool, the
 * blade mechanic exists for a covered holder, an uncovered holder's stab at a covered victim is not refused); a
 * condition exemption spares a covered player every condition ({@link BodyConditions#registerExemption}: reads say
 * nothing, writes and wound rolls do nothing, stored conditions, mirror effects and penalties go); a pool scaled by
 * {@link BodyHealthComponent#scaleMaxAndFill} is saved, synced and reset; a lethal hit records what it did past zero on
 * a vital part for the kill that follows ({@link BodyHealthComponent#lastLethalOverflow}), and a death-saver that
 * refills the pool and cancels the kill is not rolled back. The test registers its own rule and exemption, each
 * answering only for the players a test puts in its set. Real server players that never join, in a faked running
 * round, as in {@code BodyConditionGameTest}.
 *
 * 部位血量池的两个逐玩家接缝与提高后的上限：覆盖规则在血量模式关闭的对局中把某玩家放上血量池（{@link BodyPoolCoverage}：武器
 * 受击与原版伤害落在血量池上，刀刃机制对被覆盖的持有者存在，未被覆盖的持有者刺向被覆盖的受害者不会被拒绝）；伤病豁免让被覆盖的
 * 玩家免除一切伤病状态（{@link BodyConditions#registerExemption}：读取回答“没有”，写入与伤口掷骰什么都不做，已保存的状态、镜像
 * 效果与惩罚都被移除）；经 {@link BodyHealthComponent#scaleMaxAndFill} 缩放的血量池能保存、同步与重置；致死受击为随后的击杀记录
 * 其在要害部位上越过零点的部分（{@link BodyHealthComponent#lastLethalOverflow}），而回满血量池并取消击杀的救死机制不会被回滚。
 * 测试注册自己的规则与豁免，它们只对测试放进各自集合的玩家作答。与 {@code BodyConditionGameTest} 一样，在伪造的进行中对局里使用
 * 从未加入的真实服务端玩家。
 */
public final class BodyPoolCoverageGameTest implements FabricGameTest {
    private static final Identifier COVERAGE_RULE = Identifier.of("sparkdlc_gametest", "pool_coverage");
    private static final Identifier EXEMPTION = Identifier.of("sparkdlc_gametest", "condition_exemption");
    private static final Identifier FIRST = Identifier.of("sparkdlc_gametest", "pool_coverage_first");
    private static final Set<UUID> COVERED = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> EXEMPT = ConcurrentHashMap.newKeySet();
    /** The scaled maxima of ×1.5, rounded half up. / ×1.5 的缩放上限，四舍五入。 */
    private static final int[] SCALED = {53, 128, 105, 90, 90, 98, 98, 30, 30};
    private static boolean registered;
    private static volatile @Nullable Saver saver;

    /**
     * Health mode off: a player no rule covers is not on the pool; once the test rule covers the victim, the pool's
     * gates say so, a knife hit through the attack core wounds the chest instead of killing, a fall lands on the legs
     * and feet and vanilla health does not move. The blade mechanic exists for a covered holder only, so an uncovered
     * holder's stab at a covered victim is not refused (it lands on the pool as in classic mode), while a covered
     * holder without a stance is refused as in health mode.
     * 血量模式关闭：没有规则覆盖的玩家不在血量池上；测试规则覆盖受害者之后，血量池的各关口都如此回答，经攻击核心的小刀受击使胸部
     * 受伤而非击杀，摔落落在双腿与双脚上，原版血量不变。刀刃机制只对被覆盖的持有者存在，因此未被覆盖的持有者刺向被覆盖的受害者
     * 不会被拒绝（与原模式一样落在血量池上），而没有架势的被覆盖持有者与血量模式下一样被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCoveredPlayerInAHealthOffRoundIsOnThePool(TestContext context) {
        register();
        Round round = new Round(context, "covered");
        try {
            round.begin();
            ServerPlayerEntity victim = round.victim;
            ServerPlayerEntity attacker = round.attacker;
            check(!HealthModeComponent.isEnabled(round.world), "the round's health mode is off");
            check(!BodyPoolCoverage.covers(victim) && !BodyDamageService.applies(victim) && !Attacks.landsOnPool(victim),
                    "with health mode off a player no rule covers is not on the pool");

            COVERED.add(victim.getUuid());
            check(BodyPoolCoverage.extraCovered(victim) && BodyPoolCoverage.healthModeFor(victim)
                            && BodyPoolCoverage.covers(victim) && BodyDamageService.applies(victim)
                            && Attacks.landsOnPool(victim)
                            && Attacks.landsOnPool(victim, attacker, GameConstants.DeathReasons.KNIFE),
                    "the rule puts the victim on the pool");
            check(!BodyPoolCoverage.extraCovered(attacker) && !BodyPoolCoverage.covers(attacker)
                    && !BodyPoolCoverage.healthModeFor(attacker), "the attacker, whom no rule covers, stays classic");

            BodyHit hit = BodyHit.of(victim, round.world.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 3.0F).build();
            AttackOutcome outcome = Attacks.strike(hit,
                    () -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
            check(outcome == AttackOutcome.WOUNDED && round.body.health(BodyPart.CHEST) == 55
                            && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a 3-point knife hit wounds the chest by 30 and kills nobody: " + outcome + ", chest "
                            + round.body.health(BodyPart.CHEST));

            round.body.restoreAll();
            endJoinProtection(victim);
            victim.timeUntilRegen = 0;
            float health = victim.getHealth();
            check(victim.damage(round.world.getDamageSources().fall(), 2.0F), "a 2-point fall hurts");
            round.checkPool("a 2-point fall on a covered player", 35, 85, 70, 60, 60, 57, 57, 18, 18);
            check(victim.getHealth() == health, "vanilla health did not move: " + victim.getHealth());

            check(BladeStance.maySharpen(victim) && !BladeStance.maySharpen(attacker),
                    "the blade mechanic exists for the covered player only");
            attacker.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.KNIFE));
            check(BladeStrike.gate(attacker, victim, WatheKnife.PROFILE, false) == BladeStrike.StabGate.UNGOVERNED,
                    "an uncovered holder's stab at a covered victim is not refused");
            COVERED.add(attacker.getUuid());
            check(BladeStrike.gate(attacker, victim, WatheKnife.PROFILE, false) == BladeStrike.StabGate.REFUSED,
                    "a covered holder without a stance is refused, as in health mode");

            COVERED.remove(victim.getUuid());
            check(!BodyDamageService.applies(victim), "once the rule lets go the victim is classic again");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A covered player the conditions apply to gets them (the control: a fracture, a bleeding, a leg penalty and the
     * mirror effects). Once exempt: every read answers nothing, the next tick clears what was stored and takes the
     * mirror effects and the penalty off, every write does nothing, a heavy knife wound hurts the pool but rolls no
     * bleeding or fracture, and a destroyed leg brings no pain and no sprint stop. {@link BodyConditions#clearAll}
     * clears at once.
     * 伤病状态适用的被覆盖玩家会得到伤病（对照：骨折、出血、腿部惩罚与镜像效果）。一旦被豁免：每个读取都回答“没有”，下一刻清空
     * 已保存的状态并移除镜像效果与惩罚，每个写入都不做任何事，沉重的刀伤只伤血量池而不掷出血或骨折，打废的腿也不带来疼痛或停止
     * 疾跑。{@link BodyConditions#clearAll} 立即清空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anExemptCoveredPlayerHasNoConditions(TestContext context) {
        register();
        Round round = new Round(context, "exempt");
        try {
            round.begin();
            ServerPlayerEntity victim = round.victim;
            COVERED.add(victim.getUuid());
            double speed = victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            check(BodyConditions.applies(victim) && !BodyConditions.isExempt(victim),
                    "the conditions apply to a covered player");
            BodyConditionService.settleWounds();
            BodyDamageService.damage(victim, EnumSet.of(BodyPart.CHEST), 60, round.attacker,
                    GameConstants.DeathReasons.KNIFE);
            BodyConditionService.settleWounds();
            check(BodyConditions.bleedingTier(victim, BodyPart.CHEST) >= 1,
                    "a 60-point sharp wound bleeds on a covered player");
            check(BodyConditions.fracture(victim, BodyPart.LEFT_LEG), "a covered player's leg can be fractured");
            BodyConditionService.tick(victim);
            check(BodyConditions.isFractured(victim, BodyPart.LEFT_LEG) && BodyConditions.isGrounded(victim)
                            && victim.hasStatusEffect(BodyConditionEffects.brokenBone())
                            && victim.hasStatusEffect(BodyConditionEffects.pain())
                            && victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) < speed,
                    "the control: fracture, grounded, broken bone, pain and a slower leg");

            EXEMPT.add(victim.getUuid());
            check(BodyConditions.isExempt(victim) && !BodyConditions.applies(victim) && BodyDamageService.applies(victim),
                    "the exempt player stays on the pool, the conditions do not apply");
            check(!BodyConditions.isFractured(victim, BodyPart.LEFT_LEG) && BodyConditions.bleedingTier(victim) == 0
                            && !BodyConditions.isBleeding(victim, BodyPart.CHEST) && !BodyConditions.isGrounded(victim)
                            && BodyConditions.impairedLegCount(victim) == 0,
                    "every read about an exempt player answers nothing");
            BodyConditionService.tick(victim);
            check(round.condition.isClear(), "the next tick clears what was stored");
            check(noMirrorEffects(victim), "the next tick takes the mirror effects off");
            check(victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == speed,
                    "the leg penalty is off: " + victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED));

            check(!BodyConditions.fracture(victim, BodyPart.RIGHT_LEG)
                            && !BodyConditions.ensureBleeding(victim, BodyPart.CHEST, 3, null, null)
                            && !BodyConditions.causePain(victim, 200)
                            && BodyConditions.strain(victim, BodyPart.LEFT_ARM, 5) == AttackOutcome.VOIDED
                            && round.condition.isClear(),
                    "every condition write does nothing to an exempt player");

            round.body.restoreAll();
            BodyConditionService.settleWounds();
            AttackOutcome wound = BodyDamageService.damage(victim, EnumSet.of(BodyPart.LEFT_LEG), 60, round.attacker,
                    GameConstants.DeathReasons.KNIFE);
            BodyConditionService.settleWounds();
            check(wound == AttackOutcome.WOUNDED && round.body.health(BodyPart.LEFT_LEG) == 5,
                    "the heavy wound still lands on the pool: " + wound + ", " + round.body.health(BodyPart.LEFT_LEG));
            check(round.condition.isClear(), "a heavy blade wound rolls no bleeding and no fracture");
            round.body.setHealth(BodyPart.LEFT_LEG, 0);
            round.body.setHealth(BodyPart.ABDOMEN, 0);
            BodyConditionService.tick(victim);
            check(!BodyConditions.isImpaired(victim, BodyPart.LEFT_LEG) && !BodyConditions.isGrounded(victim)
                            && !BodyConditions.isStomachDestroyed(victim) && noMirrorEffects(victim)
                            && victim.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == speed,
                    "a destroyed leg and stomach bring no pain, no sprint stop and no penalty");

            EXEMPT.remove(victim.getUuid());
            round.body.restoreAll();
            check(BodyConditions.fracture(victim, BodyPart.LEFT_ARM), "the conditions apply again without the exemption");
            BodyConditions.clearAll(victim);
            check(round.condition.isClear() && !BodyConditions.isFractured(victim, BodyPart.LEFT_ARM),
                    "clearAll clears at once");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * {@code scaleMaxAndFill(1.5)} sets every maximum to its base ×1.5 rounded half up and fills every part, in one
     * write; the raised maxima and healths are saved (every key differs from the base) and load back, the sync packet
     * carries them to a client copy, {@code restoreMaxHealth} raises only a lowered maximum, {@code restoreAll} brings
     * every maximum and health back to the base. The ceiling is base × {@link BodyHealthRules#MAX_SCALE}; a factor that
     * is not a finite positive number is refused.
     * {@code scaleMaxAndFill(1.5)} 一次写入就把每个上限设为基础上限 ×1.5（四舍五入）并回满每个部位；提高后的上限与血量会被保存
     * （每个键都不同于基础值）并能读回，同步包把它们带到客户端副本，{@code restoreMaxHealth} 只提高被降低的上限，{@code restoreAll}
     * 把所有上限与血量恢复为基础值。上限的上限为基础上限 × {@link BodyHealthRules#MAX_SCALE}；不是有限正数的系数被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aScaledPoolIsFilledSavedSyncedAndRestored(TestContext context) {
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        check(BodyHealthRules.scaledMax(BodyPart.HEAD, 1.5) == 53 && BodyHealthRules.scaledMax(BodyPart.CHEST, 1.5) == 128
                        && BodyHealthRules.maxCeiling(BodyPart.HEAD) == 350
                        && BodyHealthRules.scaledMax(BodyPart.HEAD, 100.0) == 350,
                "the scaled maxima round half up and stop at the ceiling");

        body.setHealth(BodyPart.HEAD, 10);
        body.scaleMaxAndFill(1.5);
        check(Arrays.equals(body.maxSnapshot(), SCALED) && Arrays.equals(body.snapshot(), SCALED)
                        && body.totalMaxHealth() == 722 && body.totalHealth() == 722,
                "every maximum is base x 1.5 and every part is full: " + Arrays.toString(body.maxSnapshot()) + " / "
                        + Arrays.toString(body.snapshot()));

        NbtCompound saved = new NbtCompound();
        body.writeToNbt(saved, registries);
        check(saved.getKeys().size() == 18 && saved.getInt("MaxHead") == 53 && saved.getInt("Head") == 53
                && saved.getInt("MaxChest") == 128, "every raised maximum and health is saved: " + saved);
        BodyHealthComponent loaded = BodyHealthComponent.KEY.get(context.createMockPlayer(GameMode.SURVIVAL));
        loaded.readFromNbt(saved, registries);
        check(Arrays.equals(loaded.maxSnapshot(), SCALED) && Arrays.equals(loaded.snapshot(), SCALED),
                "the raised pool loads back: " + Arrays.toString(loaded.maxSnapshot()));

        RegistryByteBuf packet = new RegistryByteBuf(Unpooled.buffer(), context.getWorld().getRegistryManager());
        body.writeSyncPacket(packet, null);
        BodyHealthComponent mirror = BodyHealthComponent.KEY.get(context.createMockPlayer(GameMode.SURVIVAL));
        mirror.applySyncPacket(packet);
        check(Arrays.equals(mirror.maxSnapshot(), SCALED) && Arrays.equals(mirror.snapshot(), SCALED),
                "a client copy reads the raised pool: " + Arrays.toString(mirror.maxSnapshot()));

        body.setMaxHealth(BodyPart.LEFT_ARM, 30);
        body.restoreMaxHealth();
        check(body.maxHealth(BodyPart.LEFT_ARM) == 60 && body.maxHealth(BodyPart.HEAD) == 53
                        && body.health(BodyPart.LEFT_ARM) == 30,
                "restoreMaxHealth raises a lowered maximum and keeps the raised ones");

        body.restoreAll();
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax())
                        && Arrays.equals(body.snapshot(), BodyHealthRules.baseMax()),
                "restoreAll brings every maximum and health back to the base");
        NbtCompound full = new NbtCompound();
        body.writeToNbt(full, registries);
        check(full.isEmpty(), "a restored pool saves nothing: " + full);

        body.scaleMaxAndFill(100.0);
        check(body.totalMaxHealth() == BodyHealthRules.TOTAL_MAX * BodyHealthRules.MAX_SCALE
                        && body.totalHealth() == body.totalMaxHealth(),
                "a huge factor stops at base x MAX_SCALE: " + body.totalMaxHealth());
        body.scaleMaxAndFill(1.0);
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax())
                && body.totalHealth() == BodyHealthRules.TOTAL_MAX, "a factor of 1 is the base pool, full");
        for (double bad : new double[] {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY}) {
            try {
                body.scaleMaxAndFill(bad);
                throw new GameTestException("a factor of " + bad + " must be refused");
            } catch (IllegalArgumentException expected) {
                // refused / 被拒绝
            }
        }
        check(Arrays.equals(body.maxSnapshot(), BodyHealthRules.baseMax()), "a refused factor changes nothing");
        context.complete();
    }

    /**
     * The pure record: of two vital parts at zero the one with more points past zero is named (a 400-point hit shared
     * 117 : 283 by the head and the chest: 82 and 198 past zero); a pool left alive records nothing.
     * 纯规则的记录：两个要害部位都归零时，取越过零点更多的那个（头部与胸部按 117 : 283 分担的 400 点：分别越过 82 与 198）；
     * 未致死的血量池不记录任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLethalOverflowNamesTheVitalPartFurthestPastZero(TestContext context) {
        int[] base = BodyHealthRules.baseMax();
        float[] unarmored = new float[base.length];
        Arrays.fill(unarmored, 1.0F);
        int[] pool = base.clone();
        int[] landed = new int[base.length];
        BodyDamageRules.apply(pool, base, EnumSet.of(BodyPart.HEAD, BodyPart.CHEST), 400, unarmored, landed);
        check(landed[BodyPart.HEAD.ordinal()] == 117 && landed[BodyPart.CHEST.ordinal()] == 283,
                "what struck the head and the chest: " + Arrays.toString(landed));
        check(new LethalOverflow(BodyPart.CHEST, 198).equals(BodyDamageRules.lethalOverflow(base, pool, landed)),
                "the chest went further past zero: " + BodyDamageRules.lethalOverflow(base, pool, landed));

        int[] alive = base.clone();
        int[] small = new int[base.length];
        BodyDamageRules.applyEach(alive, base, new int[] {20, 0, 0, 0, 0, 0, 0, 0, 0}, unarmored, small);
        check(BodyDamageRules.lethalOverflow(base, alive, small) == null && small[BodyPart.HEAD.ordinal()] == 20,
                "a pool left alive records nothing");
        context.complete();
    }

    /**
     * A covered victim scaled ×1.5 (head 53): a 200-point head hit records (head, 147) for its kill, which a
     * death-saver-like listener reads; the listener that only cancels gets the hit rolled back
     * ({@code KILL_TAKEN_BACK}, the pool as before the hit); the listener that refills the pool to its scaled maxima and
     * cancels is not rolled back ({@code LETHAL}, alive, full, still scaled). A wound records nothing, and once the kill
     * is over the record is gone.
     * 被覆盖且缩放 ×1.5（头部 53）的受害者：200 点的头部受击为其击杀记录（头部，147），由类救死监听器读取；只取消击杀的监听器
     * 使受击被回滚（{@code KILL_TAKEN_BACK}，血量池回到受击之前）；把血量池回满到缩放上限再取消击杀的监听器不会被回滚
     * （{@code LETHAL}，存活、满血、仍是缩放上限）。伤势不记录任何东西，击杀结束后记录随即消失。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLethalHitRecordsItsOverflowAndARefillingSaverIsNotRolledBack(TestContext context) {
        register();
        Round round = new Round(context, "overflow");
        try {
            round.begin();
            ServerPlayerEntity victim = round.victim;
            COVERED.add(victim.getUuid());
            EXEMPT.add(victim.getUuid());
            round.body.scaleMaxAndFill(1.5);

            Saver onlyCancels = new Saver(victim, false);
            saver = onlyCancels;
            AttackOutcome first = round.strike(BodyPart.HEAD, 20.0F);
            check(onlyCancels.calls == 1 && new LethalOverflow(BodyPart.HEAD, 147).equals(onlyCancels.seen),
                    "the kill reads 147 points past the 53-point head: " + onlyCancels.seen);
            check(first == AttackOutcome.KILL_TAKEN_BACK && Arrays.equals(round.body.snapshot(), SCALED)
                            && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a saver that only cancels gets the hit rolled back: " + first + " "
                            + Arrays.toString(round.body.snapshot()));
            check(round.body.lastLethalOverflow() == null, "the record is gone once the kill is over");

            saver = null;
            AttackOutcome wound = round.strike(BodyPart.CHEST, 4.0F);
            check(wound == AttackOutcome.WOUNDED && round.body.health(BodyPart.CHEST) == 88
                    && round.body.lastLethalOverflow() == null, "a wound records nothing: " + wound);

            Saver refills = new Saver(victim, true);
            saver = refills;
            AttackOutcome second = round.strike(BodyPart.HEAD, 10.0F);
            check(refills.calls == 1 && new LethalOverflow(BodyPart.HEAD, 47).equals(refills.seen),
                    "the kill reads 47 points past the head: " + refills.seen);
            check(second == AttackOutcome.LETHAL && second.costsAKill() && !second.victimDied(victim)
                            && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "a refilling saver: the kill ran and was cancelled, the victim lives: " + second);
            check(Arrays.equals(round.body.maxSnapshot(), SCALED) && Arrays.equals(round.body.snapshot(), SCALED),
                    "the refill is not rolled back: " + Arrays.toString(round.body.snapshot()));
            check(round.body.lastLethalOverflow() == null, "the record is gone after the second kill too");
        } finally {
            saver = null;
            round.restore();
        }
        context.complete();
    }

    private static boolean noMirrorEffects(ServerPlayerEntity player) {
        for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
            if (player.hasStatusEffect(BodyConditionEffects.bleeding(tier))) {
                return false;
            }
        }
        return !player.hasStatusEffect(BodyConditionEffects.pain())
                && !player.hasStatusEffect(BodyConditionEffects.tremor())
                && !player.hasStatusEffect(BodyConditionEffects.brokenBone());
    }

    /**
     * The test's coverage rule, exemption and death-saver-like listener, once; each answers only for the players a
     * test puts in its set (or the saver it arms), so every other test sees nothing of them.
     * 测试的覆盖规则、豁免与类救死监听器，只注册一次；它们只对测试放入各自集合的玩家（或测试布置的救死者）作答，因此其他测试
     * 完全看不到它们。
     */
    private static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BodyPoolCoverage.register(COVERAGE_RULE, player -> COVERED.contains(player.getUuid()));
        BodyConditions.registerExemption(EXEMPTION, player -> EXEMPT.contains(player.getUuid()));
        KillPlayer.BEFORE.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        KillPlayer.BEFORE.register(FIRST, (victim, killer, reason) -> {
            Saver armed = saver;
            if (armed == null || victim != armed.victim) {
                return null;
            }
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
            armed.calls++;
            armed.seen = pool.lastLethalOverflow();
            if (armed.refill) {
                pool.restore(pool.maxSnapshot());
            }
            return KillPlayer.KillResult.cancel();
        });
    }

    /** A death-saver stand-in armed for one victim. / 为一名受害者布置的救死机制替身。 */
    private static final class Saver {
        final ServerPlayerEntity victim;
        final boolean refill;
        int calls;
        @Nullable LethalOverflow seen;

        Saver(ServerPlayerEntity victim, boolean refill) {
            this.victim = victim;
            this.refill = refill;
        }
    }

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

        /** A running round with health mode off. / 血量模式关闭的进行中对局。 */
        void begin() {
            mode.setEnabled(false);
            game.addRole(attacker, WatheRoles.KILLER);
            game.addRole(victim, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts the victim as alive");
        }

        /** A knife hit of {@code amount} on {@code part} through the attack core. / 经攻击核心对 {@code part} 的一次小刀受击。 */
        AttackOutcome strike(BodyPart part, float amount) {
            BodyHit hit = BodyHit.of(victim, world.getDamageSources().playerAttack(attacker), attacker,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(part), amount).build();
            return Attacks.strike(hit,
                    () -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
        }

        void checkPool(String what, int... expected) {
            check(Arrays.equals(body.snapshot(), expected), what + ": expected " + Arrays.toString(expected)
                    + " but was " + Arrays.toString(body.snapshot()));
        }

        void restore() {
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                COVERED.remove(player.getUuid());
                EXEMPT.remove(player.getUuid());
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
            }
            mode.setEnabled(modeBefore);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-pool-coverage-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        return player;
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
