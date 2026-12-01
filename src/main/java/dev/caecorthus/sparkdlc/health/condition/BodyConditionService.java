package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Random;
import java.util.UUID;

/**
 * The server half of the body conditions (owner 2026-12-01), registered once from {@code SparkDLC#registerBodyHealth}.
 * Everything here acts only on a player the body pool covers ({@link BodyDamageService#applies}: health mode on, the
 * player playing and alive); for anyone else the mirror effects are taken off and nothing else happens, so with
 * health mode off nothing changes (the stored state is kept, like the pool's, and resumes when it is switched on).
 *
 * <p>At the end of every server tick, after every older end-of-tick listener: first the wounds of the tick are rolled
 * ({@link BodyConditionWounds}, registered as the body pool's {@code BodyWoundListener}), then each online player is
 * ticked ({@link #tick}): the bleed tick when its interval is up, every non-destroyed part losing the tier's points,
 * contained and asked of no rule ({@link BodyDamageService#damageByCondition}), killing with
 * {@link SparkDlcDeathReasons#BLEED_OUT} credited to the stored player if online; then pain (an impaired limb or a
 * destroyed stomach, not sedated), the continuous pain counter, tremor (200 ticks of it, or Fear, not sedated), and
 * last the mirror effects are reconciled: added or changed only when they differ from what the player has, never
 * re-added every tick, and the leg and stomach penalties follow ({@link BodyConditionPenalties}; for anyone the pool
 * does not cover they are taken off with the mirror effects). Sedated means the {@code sedation} or the {@code last_stand} effect. Bleeding and fractures are
 * not cured by time (owner: no cures yet). Wathe's {@code ResetPlayer} and a committed death clear everything.</p>
 *
 * 伤病状态的服务端部分（所有者 2026-12-01），由 {@code SparkDLC#registerBodyHealth} 注册一次。这里的一切只作用于部位血量池覆盖的
 * 玩家（{@link BodyDamageService#applies}：血量模式开启、玩家在局中存活）；对其他人只移除镜像效果，别的什么都不做，因此血量模式
 * 关闭时一切不变（保存的状态与血量池一样保留，开关重新打开后继续）。
 *
 * <p>每个服务端刻结束时，排在所有更早的刻末监听器之后：先对本刻的伤口掷骰（{@link BodyConditionWounds}，注册为部位血量池的
 * {@code BodyWoundListener}），再逐个处理在线玩家（{@link #tick}）：间隔到时进行出血跳伤，每个未损毁的部位失去当前等级的点数，
 * 受限写入且不询问任何规则（{@link BodyDamageService#damageByCondition}），致死时以 {@link SparkDlcDeathReasons#BLEED_OUT}
 * 击杀，记在保存的玩家名下（若其在线）；然后是疼痛（有受损的肢体或胃部损毁，且未镇静）、持续疼痛计数、战栗（持续疼痛 200 刻或
 * 恐惧，且未镇静），最后核对镜像效果：只在与玩家现有效果不同时才添加或修改，绝不每刻重新添加，随后是腿部与胃部惩罚（{@link BodyConditionPenalties}；
 * 对血量池不覆盖的玩家，它们与镜像效果一起被移除）。镇静指拥有 {@code sedation} 或
 * {@code last_stand} 效果。出血与骨折不会随时间痊愈（所有者：暂无治疗手段）。Wathe 的 {@code ResetPlayer} 与真正落定的死亡会
 * 清空一切。</p>
 */
public final class BodyConditionService {
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final BodyConditionWounds WOUNDS = new BodyConditionWounds(new Random());
    private static boolean registered;

    private BodyConditionService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BodyDamageService.registerWoundListener(WOUNDS);
        ServerTickEvents.END_SERVER_TICK.register(BodyConditionService::endTick);
        ResetPlayer.EVENT.register(BodyConditionService::reset);
        KillPlayer.AFTER.register((victim, killer, deathReason) -> reset(victim));
    }

    private static void endTick(MinecraftServer server) {
        settleWounds();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            tick(player);
        }
    }

    /**
     * Rolls the wounds gathered since the last end of a server tick ({@link BodyConditionWounds#settle()}); the
     * first step of each end of tick.
     * 对上一个服务端刻结束以来汇总的伤口掷骰（{@link BodyConditionWounds#settle()}）；每个刻末的第一步。
     */
    public static void settleWounds() {
        WOUNDS.settle();
    }

    /**
     * One tick of {@code player}'s conditions (class comment); what the end of each server tick does for every
     * online player. / {@code player} 的伤病状态走过一刻（见类注释）；每个服务端刻结束时对每名在线玩家所做的事。
     */
    public static void tick(ServerPlayerEntity player) {
        if (!BodyDamageService.applies(player)) {
            removeMirrorEffects(player);
            return;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        int tier = condition.bleedingTier();
        // Minor and moderate bleeding stop by themselves, checked before the bleed tick of the same tick.
        // 小流血与中等出血会自行止住；在同一刻的出血跳伤之前判断。
        if (tier > 0 && BodyConditionRules.stopsBleeding(tier, condition.advanceBleedAge())) {
            condition.stopBleeding();
            tier = 0;
        }
        if (tier > 0 && condition.advanceBleedTimer() >= BodyConditionRules.bleedInterval(tier)) {
            condition.resetBleedTimer();
            bleed(player, condition, tier);
            if (!BodyDamageService.applies(player)) {
                removeMirrorEffects(player);
                return;
            }
        }
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        boolean sedated = BodyConditions.isSedated(player);
        int legs = impaired(condition, body, BodyPart.LEFT_LEG) + impaired(condition, body, BodyPart.RIGHT_LEG);
        int arms = impaired(condition, body, BodyPart.LEFT_ARM) + impaired(condition, body, BodyPart.RIGHT_ARM);
        boolean pain = BodyConditionRules.inPain(legs + arms, body.health(BodyPart.ABDOMEN) <= 0, sedated);
        int painTicks = BodyConditionRules.painTicksAfter(condition.painTicks(), pain);
        condition.setPainTicks(painTicks);
        boolean tremor = BodyConditionRules.trembles(painTicks,
                player.hasStatusEffect(BodyConditionEffects.fear()), sedated);

        tier = condition.bleedingTier();
        for (int each = 1; each <= BodyConditionRules.MAX_BLEEDING_TIER; each++) {
            reconcile(player, BodyConditionEffects.bleeding(each), each == tier ? 0 : -1);
        }
        reconcile(player, BodyConditionEffects.pain(), pain ? 0 : -1);
        reconcile(player, BodyConditionEffects.tremor(), tremor ? 0 : -1);
        reconcile(player, BodyConditionEffects.brokenLeg(), legs - 1);
        reconcile(player, BodyConditionEffects.brokenArm(), arms - 1);
        BodyConditionPenalties.tick(player, condition, legs, sedated);
    }

    /** The bleed tick of {@code tier}: every part that is not destroyed loses the tier's points. / {@code tier} 的出血跳伤。 */
    private static void bleed(ServerPlayerEntity player, BodyConditionComponent condition, int tier) {
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        int[] points = new int[PARTS.length];
        int each = BodyConditionRules.bleedPoints(tier);
        for (BodyPart part : PARTS) {
            points[part.ordinal()] = body.health(part) > 0 ? each : 0;
        }
        BodyDamageService.damageByCondition(player, points, credited(player, condition.credit()),
                SparkDlcDeathReasons.BLEED_OUT);
    }

    /** The credited player while online and not the victim, else null. / 被记名的玩家（在线且不是受害者本人时），否则为 null。 */
    private static @Nullable ServerPlayerEntity credited(ServerPlayerEntity victim, @Nullable UUID credit) {
        if (credit == null || victim.getServer() == null) {
            return null;
        }
        ServerPlayerEntity killer = victim.getServer().getPlayerManager().getPlayer(credit);
        return killer == victim ? null : killer;
    }

    /** 1 when the limb is fractured or destroyed (the two count once), else 0. / 肢体骨折或损毁时为 1（两者只计一次），否则为 0。 */
    static int impaired(BodyConditionComponent condition, BodyHealthComponent body, BodyPart limb) {
        return condition.isFractured(limb) || body.health(limb) <= 0 ? 1 : 0;
    }

    /**
     * Server only: clears {@code player}'s conditions and takes the mirror effects off; Wathe's {@code ResetPlayer}
     * and a committed death call it. / 仅服务端：清空 {@code player} 的伤病状态并移除镜像效果；由 Wathe 的
     * {@code ResetPlayer} 与真正落定的死亡调用。
     */
    public static void reset(ServerPlayerEntity player) {
        BodyConditionComponent.KEY.get(player).clear();
        removeMirrorEffects(player);
    }

    /**
     * Gives {@code player} the mirror {@code effect} at {@code amplifier} (infinite, no particles, with its icon), or
     * takes it off for a negative amplifier; touches nothing when the player already has exactly that.
     * 给予 {@code player} 等级为 {@code amplifier} 的镜像效果 {@code effect}（无限时长、无粒子、显示图标），等级为负时移除；玩家
     * 已经恰好拥有它时不做任何事。
     */
    private static void reconcile(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (amplifier < 0) {
            if (current != null) {
                player.removeStatusEffect(effect);
            }
            return;
        }
        if (current != null && current.getAmplifier() == amplifier && current.isInfinite()) {
            return;
        }
        if (current != null) {
            // A lower amplifier would only be stored as a hidden effect under the higher one.
            // 更低的等级只会被存为更高等级之下的隐藏效果。
            player.removeStatusEffect(effect);
        }
        player.addStatusEffect(new StatusEffectInstance(effect, StatusEffectInstance.INFINITE, amplifier, false,
                false, true));
    }

    private static void removeMirrorEffects(ServerPlayerEntity player) {
        for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
            reconcile(player, BodyConditionEffects.bleeding(tier), -1);
        }
        reconcile(player, BodyConditionEffects.pain(), -1);
        reconcile(player, BodyConditionEffects.tremor(), -1);
        reconcile(player, BodyConditionEffects.brokenLeg(), -1);
        reconcile(player, BodyConditionEffects.brokenArm(), -1);
        BodyConditionPenalties.remove(player);
    }
}
