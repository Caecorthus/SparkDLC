package dev.caecorthus.sparkdlc.role.civilian.usec;

import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Stable contract (owner O3, 2026-10-07): AXMC shield piercing. One rifle kill is ONE ordinary
 * {@code killPlayer(victim, true, shooter, wathe:gun_shot)} run inside a scoped pierce budget ({@link #run}): FMJ 2
 * layers, AP 5, +1 on a Heavy Artillery trait shot ({@link #budget}). The scope also carries the round
 * ({@link #scopedAmmo}), which {@code SparkRoleApi.piercingShotAmmoId} exposes so a shield that is never pierced (the
 * Bodyguard's Democracy Shield) can price its block by round, and the layers that are barriers to a round (the
 * Otherworld shield, the curtain) can tell it. Only the exact scoped victim, killer and {@code wathe:gun_shot} reason
 * match, so nested kills inside the scope (a Bodyguard sacrifice, a death in AFTER, Tofana retaliation) never spend
 * it. The scope is a server-thread {@link ThreadLocal}, restored in {@code finally}. Holds no item, world or registry
 * state, so it is unit-testable.
 *
 * <p>Since the protections were written once for both modes (2026-12-03, mode parity) nothing spends this scope
 * directly any more: every layer, converted ({@code attack.api.ClassicProtection}) or native (Wathe's psycho armour,
 * NoellesRoles' Iron Man and whiskey, {@code ClassicProtection.pierceNativeLayer}), spends the classic attack's one
 * budget, which, transitionally, draws on this scope as a reserve ({@link #CLASSIC_RESERVE}, spent through
 * {@link #tryPierce}) until the AXMC and the Dream declare their pierce on the attack. In health mode (owner
 * 2026-11-30) the round is a {@code BodyHit} with {@code piercing(budget)}, landed inside {@link #run}
 * ({@code UsecFirePunishment.land}); the hit's dispatcher spends that pierce and the scope only names the round.</p>
 * 稳定契约（所有者 O3，2026-10-07）：AXMC 穿盾。一次步枪击杀就是在限定作用域的穿盾预算内（{@link #run}）执行的一次普通
 * {@code killPlayer(victim, true, shooter, wathe:gun_shot)}：FMJ 2 层，AP 5 层，重炮手词条射击再 +1（{@link #budget}）。作用域还
 * 携带弹种（{@link #scopedAmmo}），由 {@code SparkRoleApi.piercingShotAmmoId} 对外提供，使从不被击穿的盾牌（保镖的民主盾牌）能按
 * 弹种为格挡定价，并让对子弹而言是屏障的护盾层（里世界护盾、谢幕护盾）认出它。只有作用域内确切的受害者、击杀者与
 * {@code wathe:gun_shot} 死因才匹配，因此作用域内的嵌套击杀（保镖牺牲、AFTER 中的死亡、托法娜反击）从不花费预算。作用域是服务端
 * 线程上的 {@link ThreadLocal}，在 {@code finally} 中恢复。不持有任何物品、世界或注册表状态，可直接单测。
 *
 * <p>自各项保护在两种模式下只写一次起（2026-12-03，模式互通），再没有任何东西直接花费本作用域：每一层，无论已转换
 * （{@code attack.api.ClassicProtection}）还是原生（Wathe 疯魔护甲、NoellesRoles 铁人与威士忌，
 * {@code ClassicProtection.pierceNativeLayer}），都花费原模式攻击唯一的额度，而该额度在过渡期内把本作用域当作储备
 * （{@link #CLASSIC_RESERVE}，经 {@link #tryPierce} 花费），直到 AXMC 与巨幕在攻击上声明各自的穿透。血量模式下（所有者 2026-11-30）
 * 这一发是带 {@code piercing(budget)} 的 {@code BodyHit}，在 {@link #run} 内落下（{@code UsecFirePunishment.land}）；由受击分派器
 * 花费该穿透，作用域只用于标明弹种。</p>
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
     * Transitional, the classic reserve's spend only ({@link #CLASSIC_RESERVE}, registered in
     * {@code SparkDLC#registerProtections}): true spends one pierce of the exact scope. Never true outside the exact
     * scope or with the budget empty. No layer asks this itself any more; it goes with the reserve.
     * 过渡用，仅供原模式储备花费（{@link #CLASSIC_RESERVE}，在 {@code SparkDLC#registerProtections} 中注册）：返回 true 即花费确切作用域
     * 的一次穿透。作用域不匹配或预算已空时绝不为 true。任何护盾层都不再自行询问它；它随储备一起移除。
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
