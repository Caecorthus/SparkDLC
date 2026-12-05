package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;

import java.util.Random;
import java.util.Set;

/**
 * The arm strain of a hand action (owner 2026-12-01): with one impaired arm (fractured or destroyed) a hand action has
 * a {@link BodyConditionRules#ONE_ARM_STRAIN_CHANCE} chance to cost that arm
 * {@link BodyConditionRules#ONE_ARM_STRAIN_POINTS}; with two, a {@link BodyConditionRules#TWO_ARMS_STRAIN_CHANCE}
 * chance to cost each of them {@link BodyConditionRules#TWO_ARMS_STRAIN_POINTS}. Contained
 * ({@link BodyConditions#strain}): a destroyed arm has nothing left to lose. Sedation does not stop it. The action
 * itself is never refused.
 *
 * <p>A hand action is an attempt the server receives: item use, block use, entity use, an entity attack and the start
 * of breaking a block (Fabric's five callbacks, observed from the phase {@link #PHASE}, ordered before the default
 * phase so that a listener which ends the event there, such as a weapon killing inside its callback, cannot hide the
 * action; the listener always answers PASS, so every other listener keeps its order and verdict), and Wathe's own
 * gun-shot and knife-stab packets, which bypass those callbacks ({@code mixin.health.GunShootPayloadArmStrainMixin},
 * {@code mixin.health.KnifeStabPayloadArmStrainMixin}). One click can fire several of them (a block use and then an
 * item use, an item use and a shot), so a player rolls at most once per server tick.</p>
 *
 * 手部动作造成的手臂劳损（所有者 2026-12-01）：一条手臂受损（骨折或损毁）时，手部动作有 {@link BodyConditionRules#ONE_ARM_STRAIN_CHANCE}
 * 的概率让该手臂失去 {@link BodyConditionRules#ONE_ARM_STRAIN_POINTS}；两条都受损时，有 {@link BodyConditionRules#TWO_ARMS_STRAIN_CHANCE}
 * 的概率让每条手臂各失去 {@link BodyConditionRules#TWO_ARMS_STRAIN_POINTS}。受限写入（{@link BodyConditions#strain}）：损毁的手臂
 * 已无可失去。镇静不能阻止它。动作本身绝不会被拒绝。
 *
 * <p>手部动作指服务端收到的一次尝试：使用物品、使用方块、使用实体、攻击实体、开始破坏方块（Fabric 的五个回调，在阶段 {@link #PHASE}
 * 中观察；该阶段排在默认阶段之前，因此在默认阶段结束事件的监听器——例如在回调内直接击杀的武器——无法掩盖这次动作；监听器始终回答
 * PASS，其他监听器的顺序与结论不变），以及绕过这些回调的 Wathe 枪击与刀刺数据包（{@code mixin.health.GunShootPayloadArmStrainMixin}、
 * {@code mixin.health.KnifeStabPayloadArmStrainMixin}）。一次点击可能触发其中好几个（先使用方块再使用物品、使用物品再开枪），因此
 * 每名玩家每个服务端刻最多掷一次。</p>
 */
public final class BodyConditionArmStrain {
    /** The phase the five observers sit in, before the default phase. / 五个观察者所在的阶段，排在默认阶段之前。 */
    public static final Identifier PHASE = SparkDLC.id("body_arm_strain");
    private static final BodyConditionArmStrain SERVER = new BodyConditionArmStrain(new Random());
    private static boolean registered;

    private final Random random;

    /**
     * An arm strain rolling with {@code random} (uniform doubles); the server uses one of its own.
     * 以 {@code random}（均匀分布的 double）掷骰的手臂劳损；服务端使用自己的实例。
     */
    public BodyConditionArmStrain(Random random) {
        this.random = random;
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseItemCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        UseItemCallback.EVENT.register(PHASE, (player, world, hand) -> {
            observe(player);
            return TypedActionResult.pass(player.getStackInHand(hand));
        });
        UseBlockCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(PHASE, (player, world, hand, hit) -> observe(player));
        UseEntityCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(PHASE, (player, world, hand, entity, hit) -> observe(player));
        AttackEntityCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(PHASE, (player, world, hand, entity, hit) -> observe(player));
        AttackBlockCallback.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        AttackBlockCallback.EVENT.register(PHASE, (player, world, hand, pos, direction) -> observe(player));
    }

    /**
     * A hand action of {@code player} that no Fabric callback sees (Wathe's gun and knife packets); the server's roll.
     * {@code player} 的一次 Fabric 回调看不到的手部动作（Wathe 的枪与刀数据包）；由服务端实例掷骰。
     */
    public static void handAction(ServerPlayerEntity player) {
        SERVER.onHandAction(player);
    }

    private static ActionResult observe(PlayerEntity player) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            SERVER.onHandAction(serverPlayer);
        }
        return ActionResult.PASS;
    }

    /**
     * One hand action of {@code player}: rolls once per server tick when an arm is impaired and the pool covers the
     * player, and strains the impaired arms on a hit. Returns whether it strained.
     * {@code player} 的一次手部动作：手臂受损且血量池覆盖该玩家时，每个服务端刻掷一次，命中时让受损的手臂劳损。返回是否造成了劳损。
     */
    public boolean onHandAction(ServerPlayerEntity player) {
        if (!BodyDamageService.applies(player)) {
            return false;
        }
        Set<BodyPart> arms = BodyConditions.impairedArms(player);
        if (arms.isEmpty() || !BodyConditionComponent.KEY.get(player).claimArmStrainRoll(player.getServer().getTicks())) {
            return false;
        }
        if (random.nextDouble() >= BodyConditionRules.armStrainChance(arms.size())) {
            return false;
        }
        int points = BodyConditionRules.armStrainPoints(arms.size());
        for (BodyPart arm : arms) {
            BodyConditions.strain(player, arm, points);
        }
        return true;
    }
}
