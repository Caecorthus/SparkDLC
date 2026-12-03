package dev.caecorthus.sparkdlc.role.civilian.usec;

import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Stable contract (owner O3, 2026-10-07): AXMC shield piercing. One rifle kill is ONE ordinary
 * {@code killPlayer(victim, true, shooter, wathe:gun_shot)} run inside a scoped pierce budget ({@link #run}): FMJ 2
 * layers, AP 5, +1 on a Heavy Artillery trait shot. Only the shield-layer consumers spend it, each through
 * {@link #tryPierce}: the NoellesRoles whiskey / Iron Man BEFORE listener (re-invoked by
 * {@code mixin/usec/NoellesUsecShieldPierceMixin} through {@link #pierceLayers}), the Guardian Angel shield
 * ({@code GuardianAngelFeatureService}), Wathe psycho armour, Jester-moment armour included
 * ({@code mixin/usec/GameFunctionsUsecPsychoArmourMixin}), and other shield layers through the frozen
 * {@code SparkRoleApi.tryPierceShieldLayer} (owner 2026-10-07: the Bodyguard vest). A pierced layer is
 * spent as if it had blocked, then the shot goes on; the layer that finds the budget empty blocks as usual. The scope
 * also carries the round ({@link #scopedAmmo}), which {@code SparkRoleApi.piercingShotAmmoId} exposes so a
 * shield that is never pierced (the Bodyguard's Democracy Shield) can price its block by round. Every other
 * protection (Judge, the {@code PlayerAffectPolicy} veto, Fiend, Ninja parry, Pig God, Last Stand, Last Escape,
 * Depression, Jester fake death, Tofana) runs exactly once in its native place and is never pierced, because nothing
 * calls {@code killPlayer} again. Only the exact scoped victim, killer and {@code wathe:gun_shot} reason match, so
 * nested kills inside the scope (a Bodyguard sacrifice, a death in AFTER, Tofana retaliation) never spend it. The
 * scope is a server-thread {@link ThreadLocal}, restored in {@code finally}. Holds no item, world or registry state,
 * so it is unit-testable.
 * <p>Health mode (owner 2026-11-30): where the body-health pool covers the victim, the round is not a bare
 * {@code killPlayer} but a {@code BodyHit} with {@code piercing(budget)}, landed inside {@link #run}
 * ({@code UsecFirePunishment.land}). The hit dispatcher spends that pierce, one per shield layer, so this scope's
 * budget is not spent; the scope then only names the round ({@link #scopedAmmo}, {@code piercingShotAmmoId}, which
 * prices the Democracy Shield) and marks the AXMC for the Otherworld shield, and the kill hooks of the shields that
 * already answered the hit do not spend a layer again.</p>
 * 稳定契约（所有者 O3，2026-10-07）：AXMC 穿盾。一次步枪击杀就是在限定作用域的穿盾预算内（{@link #run}）执行的一次普通
 * {@code killPlayer(victim, true, shooter, wathe:gun_shot)}：FMJ 2 层，AP 5 层，重炮手词条射击再 +1。只有护盾层
 * 消耗方会通过 {@link #tryPierce} 花费它：NoellesRoles 威士忌 / 铁人 BEFORE 监听（由
 * {@code mixin/usec/NoellesUsecShieldPierceMixin} 经 {@link #pierceLayers} 重复调用）、守护天使护盾
 * （{@code GuardianAngelFeatureService}）、Wathe 疯魔护甲，含小丑时刻护甲（{@code mixin/usec/GameFunctionsUsecPsychoArmourMixin}），
 * 以及经冻结的 {@code SparkRoleApi.tryPierceShieldLayer} 接入的其他护盾层（所有者 2026-10-07：保镖防弹衣）。
 * 被击穿的一层如同挡下一样被消耗，随后子弹继续；遇到预算已空的那一层照常挡下。作用域还携带弹种（{@link #scopedAmmo}），由
 * {@code SparkRoleApi.piercingShotAmmoId} 对外提供，使从不被击穿的盾牌（保镖的民主盾牌）能按弹种为格挡定价。
 * 其他所有保护（法官、{@code PlayerAffectPolicy} 否决、
 * 魔人、忍者格挡、猪神、背水一战、绝处逢生、抑郁、小丑假死、托法娜）都只在原处执行一次且从不被击穿，因为没有任何地方再次调用
 * {@code killPlayer}。只有作用域内确切的受害者、击杀者与 {@code wathe:gun_shot} 死因才匹配，因此作用域内的嵌套击杀（保镖牺牲、
 * AFTER 中的死亡、托法娜反击）从不花费预算。作用域是服务端线程上的 {@link ThreadLocal}，在 {@code finally} 中恢复。不持有任何
 * 物品、世界或注册表状态，可直接单测。
 * <p>血量模式（所有者 2026-11-30）：部位血量池覆盖受害者时，这一发不是单纯的 {@code killPlayer}，而是带
 * {@code piercing(budget)} 的 {@code BodyHit}，在 {@link #run} 内落下（{@code UsecFirePunishment.land}）。由受击分派器按每层
 * 护盾花费该穿透，因此本作用域的预算不会被花费；此时作用域只用于标明弹种（{@link #scopedAmmo}、{@code piercingShotAmmoId}，
 * 供民主盾牌定价）并为里世界护盾标记 AXMC，已对这一击作答的护盾，其击杀钩子不会再消耗一层。</p>
 */
public final class UsecShieldPierce {
    /**
     * Transitional: this scope as the pierce reserve of a classic attack ({@code attack.api.ClassicPierceReserve}). Not saved, not on the wire.
     * 过渡用：本作用域作为原模式攻击的穿透储备（{@code attack.api.ClassicPierceReserve}）。不保存，也不上线路。
     */
    public static final Identifier CLASSIC_RESERVE = Identifier.of("sparkdlc", "usec_shield_pierce");

    private static final ThreadLocal<Budget> SCOPE = new ThreadLocal<>();

    private UsecShieldPierce() {
    }

    /** Layers one shot may pierce. / 单发可击穿的层数。 */
    public static int budget(UsecAmmoType ammo, boolean heavyArtillery) {
        return Objects.requireNonNull(ammo, "ammo").shieldPierce()
                + (heavyArtillery ? UsecRules.HEAVY_ARTILLERY_SHIELD_PIERCE_BONUS : 0);
    }

    /**
     * Runs {@code kill} (the single AXMC {@code killPlayer}, or in health mode the landing of the round's hit) with
     * {@code budget} pierces of {@code ammo} for this exact shooter and victim; the previous scope comes back
     * afterwards, even on a throw.
     * 以针对该射手与受害者、弹种为 {@code ammo} 的 {@code budget} 次穿透执行 {@code kill}（唯一的 AXMC {@code killPlayer}，
     * 血量模式下则是这一发受击的落下）；之后恢复原作用域，抛出异常时亦然。
     */
    public static void run(UUID shooter, UUID victim, UsecAmmoType ammo, int budget, Runnable kill) {
        run(shooter, victim, GameConstants.DeathReasons.GUN, ammo, budget, kill);
    }

    /**
     * Runs {@code kill} with {@code budget} pierces for this exact shooter, victim and death {@code reason}; a null
     * {@code ammo} marks a scope with no round (the Dream's brewed strength). / 以针对该射手、受害者与死因 {@code reason} 的
     * {@code budget} 次穿透执行 {@code kill}；{@code ammo} 为 null 表示不带弹种的作用域（巨幕的药水力量）。
     */
    public static void run(UUID shooter, UUID victim, Identifier reason, @Nullable UsecAmmoType ammo,
                           int budget, Runnable kill) {
        Budget previous = SCOPE.get();
        SCOPE.set(new Budget(shooter, victim, reason, ammo, budget));
        try {
            kill.run();
        } finally {
            if (previous == null) {
                SCOPE.remove();
            } else {
                SCOPE.set(previous);
            }
        }
    }

    /**
     * Whether this kill is the scoped one (exact victim, exact killer, the scope's reason: {@code wathe:gun_shot} for
     * the AXMC, the kill's own reason for the Dream's brewed strength), budget left or not.
     * 本次击杀是否在作用域内（确切的受害者、击杀者与作用域死因：AXMC 为 {@code wathe:gun_shot}，巨幕药水力量为该次击杀自身的
     * 死因），不论预算是否剩余。
     */
    public static boolean isScoped(@Nullable PlayerEntity victim, @Nullable PlayerEntity killer,
                                   @Nullable Identifier reason) {
        return victim != null && killer != null && isScoped(victim.getUuid(), killer.getUuid(), reason);
    }

    static boolean isScoped(UUID victim, UUID killer, @Nullable Identifier reason) {
        Budget scope = SCOPE.get();
        return scope != null && scope.matches(victim, killer, reason);
    }

    /**
     * A shield-layer consumer asks this right after spending one layer: true spends one pierce, and the consumer then
     * lets the shot go on instead of blocking it. Never true outside the exact scope or with the budget empty.
     * 护盾层消耗方在消耗一层后立即询问：返回 true 即花费一次穿透，消耗方随后放行子弹而不是挡下。作用域不匹配或预算已空时绝不为 true。
     */
    public static boolean tryPierce(@Nullable PlayerEntity victim, @Nullable PlayerEntity killer,
                                    @Nullable Identifier reason) {
        return victim != null && killer != null && tryPierce(victim.getUuid(), killer.getUuid(), reason);
    }

    static boolean tryPierce(UUID victim, UUID killer, @Nullable Identifier reason) {
        Budget scope = SCOPE.get();
        return scope != null && scope.matches(victim, killer, reason) && scope.trySpend();
    }

    /**
     * The round of the scope being settled against exactly this victim, killer and the scope's reason
     * ({@code wathe:gun_shot} for the AXMC), budget left or not; null outside the exact scope, and also null inside a
     * scope opened without a round (the Dream's brewed strength, {@code GameFunctionsDreamStrengthMixin}, any of the
     * Dream's kill reasons). Spends nothing.
     * 正对确切的受害者、击杀者与作用域死因（AXMC 为 {@code wathe:gun_shot}）结算的作用域的弹种，不论预算是否剩余；不在确切作用域内
     * 时为 null，在未带弹种开启的作用域内（巨幕的药水力量，{@code GameFunctionsDreamStrengthMixin}，巨幕任一击杀死因）同样为
     * null。不花费任何预算。
     */
    public static @Nullable UsecAmmoType scopedAmmo(@Nullable PlayerEntity victim, @Nullable PlayerEntity killer,
                                                    @Nullable Identifier reason) {
        return victim == null || killer == null ? null : scopedAmmo(victim.getUuid(), killer.getUuid(), reason);
    }

    static @Nullable UsecAmmoType scopedAmmo(UUID victim, UUID killer, @Nullable Identifier reason) {
        Budget scope = SCOPE.get();
        return scope != null && scope.matches(victim, killer, reason) ? scope.ammo : null;
    }

    /**
     * Pure re-invocation loop for a listener that spends at most one layer per call and then cancels (the NoellesRoles
     * whiskey / Iron Man listener): call it; while its result is a cancel that spent exactly one layer and a pierce is
     * paid for, call it again. A cancel that spent no layer (a non-shield branch such as Jester stasis or the Jester
     * moment), a non-cancel result, or an empty budget is returned as is. Each extra call costs one pierce, so it ends.
     * 针对每次调用至多消耗一层后取消的监听（NoellesRoles 威士忌 / 铁人监听）的纯重复调用循环：调用它；只要结果是恰好消耗了一层的
     * 取消且穿透已付费，就再次调用。未消耗任何层的取消（非护盾分支，如小丑禁锢或小丑时刻）、非取消结果或预算已空时原样返回。
     * 每多调用一次就花费一次穿透，因此必然结束。
     */
    public static <R> R pierceLayers(Supplier<Layers> layers, Supplier<R> listener, Predicate<R> cancelled,
                                     BooleanSupplier pierce) {
        while (true) {
            Layers before = layers.get();
            R result = listener.get();
            if (!cancelled.test(result) || !before.spentExactlyOne(layers.get()) || !pierce.getAsBoolean()) {
                return result;
            }
        }
    }

    /**
     * NoellesRoles shield layers on the victim: the Iron Man buff and the whiskey stack (amplifier + 1).
     * 受害者身上的 NoellesRoles 护盾层：铁人增益与威士忌层数（等级 + 1）。
     */
    public record Layers(boolean ironMan, int whiskey) {
        /** One layer, and only one, was spent since this snapshot. / 自本快照以来恰好消耗了一层。 */
        public boolean spentExactlyOne(Layers after) {
            boolean ironSpent = ironMan && !after.ironMan();
            int whiskeySpent = whiskey - after.whiskey();
            return ironSpent ? whiskeySpent == 0 : (ironMan == after.ironMan() && whiskeySpent == 1);
        }
    }

    /** One shot's scope. Server thread only. / 单发射击的作用域。仅服务端线程。 */
    static final class Budget {
        private final UUID shooter;
        private final UUID victim;
        private final @Nullable UsecAmmoType ammo;
        private final Identifier reason;
        private int remaining;

        Budget(UUID shooter, UUID victim, UsecAmmoType ammo, int remaining) {
            this(shooter, victim, GameConstants.DeathReasons.GUN, ammo, remaining);
        }

        Budget(UUID shooter, UUID victim, Identifier reason, @Nullable UsecAmmoType ammo, int remaining) {
            this.shooter = Objects.requireNonNull(shooter, "shooter");
            this.victim = Objects.requireNonNull(victim, "victim");
            this.ammo = ammo;
            this.reason = Objects.requireNonNull(reason, "reason");
            this.remaining = Math.max(0, remaining);
        }

        boolean matches(UUID victimUuid, UUID killerUuid, @Nullable Identifier reason) {
            return victim.equals(victimUuid) && shooter.equals(killerUuid)
                    && this.reason.equals(reason);
        }

        boolean trySpend() {
            if (remaining <= 0) {
                return false;
            }
            remaining--;
            return true;
        }
    }
}
