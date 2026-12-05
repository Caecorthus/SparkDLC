package dev.caecorthus.sparkdlc.role.civilian.usec;

import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Stable contract (owner O3, 2026-10-07): the AXMC's round. One rifle shot is ONE attack in both damage modes
 * (2026-12-03, mode parity, {@code UsecFirePunishment}) whose pierce is the round's budget ({@link #budget}: FMJ 2
 * layers, AP 5, +1 on a Heavy Artillery trait shot), declared on the attack and spent layer by layer by the protections
 * as any attack's pierce is. The scope opened around that strike ({@link #run}) holds no budget: it names the round
 * ({@link #scopedAmmo}), which {@code SparkRoleApi.piercingShotAmmoId} exposes so a shield that is never pierced (the
 * Bodyguard's Democracy Shield) can price its block by round, and it marks the AXMC for the layers that are barriers to
 * it (the Otherworld shield, the curtain), for the record of a pierced psycho-armour layer and for the Dream's strength,
 * whose pierce floor stays out of it ({@link #isScoped}). Only the exact scoped victim, shooter and
 * {@code wathe:gun_shot} reason match, so nested kills inside the scope (a Bodyguard sacrifice, a death in AFTER,
 * Tofana retaliation) never see it. The scope is a server-thread {@link ThreadLocal}, restored in {@code finally}.
 * Holds no item, world or registry state, so it is unit-testable.
 * 稳定契约（所有者 O3，2026-10-07）：AXMC 的子弹。一发步枪射击在两种伤害模式下都是<b>一次</b>攻击（2026-12-03，模式互通，
 * {@code UsecFirePunishment}），其穿透是本发子弹的预算（{@link #budget}：FMJ 2 层，AP 5 层，重炮手词条射击再 +1），声明在攻击上，
 * 由各项保护像对待任何攻击的穿透一样逐层花费。在这次出手外围打开的作用域（{@link #run}）不持有任何额度：它标明弹种
 * （{@link #scopedAmmo}），由 {@code SparkRoleApi.piercingShotAmmoId} 对外提供，使从不被击穿的盾牌（保镖的民主盾牌）能按弹种为
 * 格挡定价；并为对 AXMC 而言是屏障的护盾层（里世界护盾、谢幕护盾）、被击穿的疯魔护甲层的记录以及巨幕的药水力量标记 AXMC——
 * 后者的穿透下限不进入该作用域（{@link #isScoped}）。只有作用域内确切的受害者、射手与 {@code wathe:gun_shot} 死因才匹配，因此
 * 作用域内的嵌套击杀（保镖牺牲、AFTER 中的死亡、托法娜反击）从不会看到它。作用域是服务端线程上的 {@link ThreadLocal}，在
 * {@code finally} 中恢复。不持有任何物品、世界或注册表状态，可直接单测。
 */
public final class UsecShieldPierce {
    private static final ThreadLocal<Round> SCOPE = new ThreadLocal<>();

    private UsecShieldPierce() {
    }

    /** Layers one shot pierces, the attack's pierce. / 单发可击穿的层数，即攻击的穿透。 */
    public static int budget(UsecAmmoType ammo, boolean heavyArtillery) {
        return Objects.requireNonNull(ammo, "ammo").shieldPierce()
                + (heavyArtillery ? UsecRules.HEAVY_ARTILLERY_SHIELD_PIERCE_BONUS : 0);
    }

    /**
     * Runs {@code strike} (the AXMC's one attack on {@code victim}, in either damage mode) inside the scope of a round of
     * {@code ammo} from this exact shooter at this exact victim; the previous scope comes back afterwards, even on a
     * throw.
     * 在该射手射向该受害者、弹种为 {@code ammo} 的子弹作用域内执行 {@code strike}（AXMC 对 {@code victim} 的那一次攻击，任一伤害
     * 模式）；之后恢复原作用域，抛出异常时亦然。
     */
    public static void run(UUID shooter, UUID victim, UsecAmmoType ammo, Runnable strike) {
        Round previous = SCOPE.get();
        SCOPE.set(new Round(shooter, victim, ammo));
        try {
            strike.run();
        } finally {
            if (previous == null) {
                SCOPE.remove();
            } else {
                SCOPE.set(previous);
            }
        }
    }

    /**
     * Whether this kill or attack is the scoped one (exact victim, exact shooter, {@code wathe:gun_shot}).
     * 本次击杀或攻击是否在作用域内（确切的受害者、射手与 {@code wathe:gun_shot}）。
     */
    public static boolean isScoped(@Nullable PlayerEntity victim, @Nullable PlayerEntity killer,
                                   @Nullable Identifier reason) {
        return scopedAmmo(victim, killer, reason) != null;
    }

    /**
     * The round of the scope being settled against exactly this victim, shooter and {@code wathe:gun_shot}; null
     * outside the exact scope.
     * 正对确切的受害者、射手与 {@code wathe:gun_shot} 结算的作用域的弹种；不在确切作用域内时为 null。
     */
    public static @Nullable UsecAmmoType scopedAmmo(@Nullable PlayerEntity victim, @Nullable PlayerEntity killer,
                                                    @Nullable Identifier reason) {
        return victim == null || killer == null ? null : scopedAmmo(victim.getUuid(), killer.getUuid(), reason);
    }

    static @Nullable UsecAmmoType scopedAmmo(UUID victim, UUID killer, @Nullable Identifier reason) {
        Round scope = SCOPE.get();
        return scope != null && scope.matches(victim, killer, reason) ? scope.ammo() : null;
    }

    /** One shot's scope. Server thread only. / 单发射击的作用域。仅服务端线程。 */
    private record Round(UUID shooter, UUID victim, UsecAmmoType ammo) {
        Round {
            Objects.requireNonNull(shooter, "shooter");
            Objects.requireNonNull(victim, "victim");
            Objects.requireNonNull(ammo, "ammo");
        }

        boolean matches(UUID victimUuid, UUID killerUuid, @Nullable Identifier reason) {
            return victim.equals(victimUuid) && shooter.equals(killerUuid)
                    && GameConstants.DeathReasons.GUN.equals(reason);
        }
    }
}
