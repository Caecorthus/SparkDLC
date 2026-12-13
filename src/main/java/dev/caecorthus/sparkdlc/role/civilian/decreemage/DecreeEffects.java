/*
 * Derived from StarRailExpress DecreeEffects and DecreeService (tickEffects) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphlingService;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The status effects of the decree domains, server side.
 *
 * <p><b>Marker.</b> {@code sparkdlc:decree_range} (律令范围, neutral, the role's colour, icon only) is on everyone
 * inside any domain, the caster and a spared 禁止光明 caster included, for as long as the longest domain around them
 * still runs. It shows the player that a decree holds here; no rule reads it (rules read {@link Decrees}), so a
 * command or an item that clears effects changes nothing but the icon, which the next tick puts back.</p>
 *
 * <p><b>Leases.</b> 禁止移动 gives Slowness IV and 禁止光明 gives Darkness and Blindness to the players they bind.
 * A domain only ever holds a short lease of such an effect ({@link #LEASE_TICKS}, taken again when
 * {@link #RENEW_AT_TICKS} are left), and remembers what the player had of that effect when the lease began. When the
 * player is no longer bound, the lease's own instance is removed (recognised by its amplifier and short rest) and the
 * remembered one is given back with the time it would have left, so leaving a domain never takes away another
 * source's longer effect. An effect another source put over the lease (other amplifier, or longer) is left alone.</p>
 *
 * <p><b>禁止盲视</b> removes Blindness and Darkness from the players it binds at the end of every tick and wins over
 * an overlapping 禁止光明: no lease of those two is taken for such a player.</p>
 *
 * 律令领域的状态效果，服务端。
 *
 * <p><b>标记。</b>{@code sparkdlc:decree_range}（律令范围，中性，职业色，只显示图标）存在于身处任何领域的所有人身上，包括施法者与被
 * 豁免的“禁止光明”施法者，持续到其周围最长的领域结束。它告诉玩家此处有律令生效；没有任何规则读取它（规则读取 {@link Decrees}），
 * 因此清除效果的指令或物品只会影响图标，下一刻就会补回。</p>
 *
 * <p><b>短租。</b>“禁止移动”给予被约束者缓慢 IV，“禁止光明”给予黑暗与失明。领域只持有这类效果的短租（{@link #LEASE_TICKS}，剩余
 * {@link #RENEW_AT_TICKS} 时续租），并记住短租开始时玩家身上已有的同类效果。玩家不再被约束时，移除短租自己的实例（按放大值与很短的
 * 剩余时间识别），并把记住的效果按其本应剩余的时间还回，因此离开领域绝不会清掉其他来源更长的效果。其他来源盖在短租之上的效果（放大值
 * 不同或更长）不受影响。</p>
 *
 * <p><b>禁止盲视</b>在每刻末清除被约束者的失明与黑暗，并压过重叠的“禁止光明”：不会为这样的玩家租用这两种效果。</p>
 */
public final class DecreeEffects {
    /** The marker effect's id, published. / 标记效果的 id，已发布。 */
    public static final Identifier RANGE_ID = SparkDLC.id("decree_range");
    /** 禁止移动: Slowness IV. / 禁止移动：缓慢 IV。 */
    public static final int MOVEMENT_SLOWNESS_AMPLIFIER = 3;
    /**
     * A lease's length. StarRailExpress leases 24 ticks and renews at 4; here it is 46 and 26, the same 20-tick
     * rhythm, because vanilla draws Blindness fading out below 20 ticks and Darkness below 22: with the shorter lease
     * the screen of a player under 禁止光明 would clear and darken again every second.
     * 短租时长。StarRailExpress 租 24 刻、剩 4 刻时续租；这里是 46 与 26，节奏同为 20 刻，因为原版在失明不足 20 刻、黑暗不足 22 刻
     * 时会绘制淡出：用较短的短租，“禁止光明”下玩家的画面每秒都会亮一下再变暗。
     */
    public static final int LEASE_TICKS = 46;
    public static final int RENEW_AT_TICKS = 26;
    /** The marker is rewritten when its time is off by more than this. / 标记的时间偏差超过此值时重写。 */
    private static final int RANGE_DRIFT_TICKS = 2;

    /** What the player had of an effect when the lease began, and the lease's amplifier. / 短租开始时玩家已有的同类效果，以及短租的放大值。 */
    private record Lease(@Nullable StatusEffectInstance previous, long since, int amplifier) {
    }

    /** Server thread only. / 仅服务端线程。 */
    private static final Map<UUID, Map<RegistryEntry<StatusEffect>, Lease>> LEASES = new HashMap<>();
    private static RegistryEntry<StatusEffect> range;
    private static boolean registered;

    private DecreeEffects() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        range = Registry.registerReference(Registries.STATUS_EFFECT, RANGE_ID, new RangeEffect());
        registered = true;
    }

    /** {@code sparkdlc:decree_range}. */
    public static RegistryEntry<StatusEffect> range() {
        if (range == null) {
            throw new IllegalStateException("Decree effects are not registered yet");
        }
        return range;
    }

    /**
     * Server only, end of tick: brings the player's marker, leases and the 禁止盲视 clearing in line with the domains
     * around them ({@code around} empty = in none: everything of the domains is taken off and what was there before
     * comes back).
     * 仅服务端，刻末：让玩家的标记、短租与“禁止盲视”的清除与其周围的领域一致（{@code around} 为空 = 不在任何领域内：领域带来的一切
     * 被移除，此前已有的效果恢复）。
     */
    static void apply(ServerPlayerEntity player, List<DecreeDomain> around, long now) {
        Map<RegistryEntry<StatusEffect>, Integer> wanted = new LinkedHashMap<>();
        UUID id = player.getUuid();
        int remaining = 0;
        boolean clearsBlindness = false;
        for (DecreeDomain domain : around) {
            remaining = Math.max(remaining, domain.ticksLeft(now));
            if (!domain.runsAt(now) || !domain.binds(id)) {
                continue;
            }
            switch (domain.decree()) {
                case MORPH -> MorphlingService.revertForDecree(player);
                case MOVEMENT -> wanted.put(StatusEffects.SLOWNESS, MOVEMENT_SLOWNESS_AMPLIFIER);
                case LIGHT -> {
                    wanted.put(StatusEffects.DARKNESS, 0);
                    wanted.put(StatusEffects.BLINDNESS, 0);
                }
                case BLINDNESS -> clearsBlindness = true;
                default -> {
                }
            }
        }
        mark(player, remaining);
        if (clearsBlindness) {
            // 禁止盲视 wins over an overlapping 禁止光明. / “禁止盲视”压过重叠的“禁止光明”。
            wanted.remove(StatusEffects.DARKNESS);
            wanted.remove(StatusEffects.BLINDNESS);
        }
        lease(player, wanted, now);
        if (clearsBlindness) {
            player.removeStatusEffect(StatusEffects.DARKNESS);
            player.removeStatusEffect(StatusEffects.BLINDNESS);
        }
    }

    private static void mark(ServerPlayerEntity player, int remaining) {
        StatusEffectInstance marker = player.getStatusEffect(range());
        if (remaining <= 0) {
            if (marker != null) {
                player.removeStatusEffect(range());
            }
            return;
        }
        if (marker != null && Math.abs(marker.getDuration() - remaining) <= RANGE_DRIFT_TICKS) {
            return;
        }
        if (marker != null && (marker.isInfinite() || marker.getDuration() > remaining)) {
            // Vanilla never shortens a running effect by adding one. / 原版不会通过添加来缩短进行中的效果。
            player.removeStatusEffect(range());
        }
        player.addStatusEffect(new StatusEffectInstance(range(), remaining, 0, false, false, true));
    }

    private static void lease(ServerPlayerEntity player, Map<RegistryEntry<StatusEffect>, Integer> wanted, long now) {
        Map<RegistryEntry<StatusEffect>, Lease> leases = LEASES.get(player.getUuid());
        if (leases == null && wanted.isEmpty()) {
            return;
        }
        if (leases == null) {
            leases = new HashMap<>();
            LEASES.put(player.getUuid(), leases);
        }
        Iterator<Map.Entry<RegistryEntry<StatusEffect>, Lease>> ended = leases.entrySet().iterator();
        while (ended.hasNext()) {
            Map.Entry<RegistryEntry<StatusEffect>, Lease> entry = ended.next();
            if (wanted.containsKey(entry.getKey())) {
                continue;
            }
            giveBack(player, entry.getKey(), entry.getValue(), now);
            ended.remove();
        }
        for (Map.Entry<RegistryEntry<StatusEffect>, Integer> entry : wanted.entrySet()) {
            RegistryEntry<StatusEffect> effect = entry.getKey();
            int amplifier = entry.getValue();
            boolean entered = !leases.containsKey(effect);
            if (entered) {
                StatusEffectInstance previous = player.getStatusEffect(effect);
                leases.put(effect, new Lease(previous == null ? null : new StatusEffectInstance(previous), now,
                        amplifier));
            }
            StatusEffectInstance current = player.getStatusEffect(effect);
            if (entered || current == null || (!current.isInfinite() && current.getDuration() <= RENEW_AT_TICKS)) {
                player.addStatusEffect(new StatusEffectInstance(effect, LEASE_TICKS, amplifier, false, false, true));
            }
        }
        if (leases.isEmpty()) {
            LEASES.remove(player.getUuid());
        }
    }

    private static void giveBack(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect, Lease lease, long now) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (current == null || current.isInfinite() || current.getAmplifier() != lease.amplifier()
                || current.getDuration() > LEASE_TICKS) {
            // Gone already, or another source's instance is on top: not the lease's to take.
            // 已经不在，或其他来源的实例盖在上面：不归短租移除。
            return;
        }
        player.removeStatusEffect(effect);
        StatusEffectInstance previous = lease.previous();
        if (previous == null) {
            return;
        }
        if (previous.isInfinite()) {
            player.addStatusEffect(new StatusEffectInstance(effect, StatusEffectInstance.INFINITE,
                    previous.getAmplifier(), previous.isAmbient(), previous.shouldShowParticles(),
                    previous.shouldShowIcon()));
            return;
        }
        long left = previous.getDuration() - (now - lease.since());
        if (left > 0L) {
            player.addStatusEffect(new StatusEffectInstance(effect, (int) left, previous.getAmplifier(),
                    previous.isAmbient(), previous.shouldShowParticles(), previous.shouldShowIcon()));
        }
    }

    /** Server only: a player who left takes no lease record along. / 仅服务端：离开的玩家不留下短租记录。 */
    static void forget(UUID playerId) {
        LEASES.remove(playerId);
    }

    static void forgetAll() {
        LEASES.clear();
    }

    private static final class RangeEffect extends StatusEffect {
        RangeEffect() {
            super(StatusEffectCategory.NEUTRAL, DecreeMageRules.ROLE_COLOR);
        }
    }
}
