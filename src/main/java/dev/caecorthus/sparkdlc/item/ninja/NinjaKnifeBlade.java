package dev.caecorthus.sparkdlc.item.ninja;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;

/**
 * The Kunai ({@code sparkdlc:ninja_knife}) as a blade ({@code item.blade}), wired into its one server path,
 * {@link NinjaKnifeItem#use}. Where the body-health pool does not apply to the victim (health mode off, a victim
 * outside the round, a Raven Form crow resolved to its owner) nothing here acts and the Kunai kills outright as it
 * always did, its 30 s cooldown paid on every kill attempt.
 *
 * <p>Owner, 2026-11-30: no charge and no sharpening at all. The use key stabs at once, as before, from either hand
 * ({@link BladeProfile#alwaysReady}, so it never has a stance): 10 ({@link BladeRules#KUNAI_STAB_DAMAGE}, 100 body
 * points) on the part the look strikes, through the armour over it, killing with {@code sparkdlc:ninja_knife_kill}
 * when that leaves the pool lethal. The plain left-click with the Kunai in the main hand is worth 0.2
 * ({@link BladeRules#KUNAI_PLAIN_DAMAGE}). The Kunai's own 30 s cooldown ({@link NinjaKnifeItem#KNIFE_COOLDOWN_TICKS})
 * is paid only for a blow that costs what a kill costs: a lethal stab or click, or one a shield absorbed whole; a
 * wound and a blow an immunity voided cost nothing. Partygoers and Bomber drones stay the stand-ins they were
 * (their own use-item handlers end them outright before this path runs).</p>
 *
 * 作为刀刃（{@code item.blade}）的苦无（{@code sparkdlc:ninja_knife}），接入其唯一的服务端路径 {@link NinjaKnifeItem#use}。
 * 部位血量池不适用于受害者时（血量模式关闭、受害者不在对局中、被解析为其主人的化鸦乌鸦），这里不做任何事，苦无照旧直接击杀，
 * 每次击杀尝试都付出 30 秒冷却。
 *
 * <p>所有者，2026-11-30：完全没有蓄力与磨刀。使用键与以往一样立刻刺出，任一只手皆可（{@link BladeProfile#alwaysReady}，因此
 * 从不进入架势）：对视线击中的部位经其上的护甲造成 10（{@link BladeRules#KUNAI_STAB_DAMAGE}，100 点部位伤害），血量池因此致死时
 * 以 {@code sparkdlc:ninja_knife_kill} 击杀。主手持苦无的普通左键折合 0.2（{@link BladeRules#KUNAI_PLAIN_DAMAGE}）。苦无自身的
 * 30 秒冷却（{@link NinjaKnifeItem#KNIFE_COOLDOWN_TICKS}）只为付出击杀代价的一击支付：致命的刺击或左键，或被护盾整个吸收的一击；
 * 未致死的伤害与被免疫判为无效的一击不付出任何代价。派对客与炸弹客无人机仍是原来的替身（它们自己的使用物品处理器在本路径之前
 * 将其直接击杀）。</p>
 */
public final class NinjaKnifeBlade {
    public static final BladeProfile PROFILE = BladeProfile
            .of(stack -> stack.getItem() instanceof NinjaKnifeItem, SparkDlcDeathReasons.NINJA_KNIFE_KILL)
            .damage(BladeRules.KUNAI_PLAIN_DAMAGE, BladeRules.KUNAI_STAB_DAMAGE)
            .reach(NinjaKnifeItem.MAX_RANGE)
            .alwaysReadyFor(holder -> true)
            .plainClick((attacker, victim) -> costsAKill -> {
                if (costsAKill) {
                    attacker.getItemCooldownManager().set(SparkDlcItems.ninjaKnife(),
                            NinjaKnifeItem.KNIFE_COOLDOWN_TICKS);
                }
            })
            .build();

    private static boolean registered;

    private NinjaKnifeBlade() {
    }

    /** Registered once, from {@code NinjaFeatureService.register}. / 由 {@code NinjaFeatureService.register} 注册一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BladeProfiles.register(PROFILE);
    }

    /**
     * Whether a Kunai stab of {@code attacker} from {@code hand} at {@code victim} must be dropped: the pool applies
     * to the victim ({@code standIn} false) and the stab is not accepted ({@code BladeStrike.accepts}: the Kunai in
     * that hand, off cooldown, one stab per server tick). False, with nothing touched, where the pool does not apply.
     * {@code attacker} 用 {@code hand} 中的苦无刺向 {@code victim} 的一刺是否必须丢弃：血量池适用于受害者（{@code standIn} 为
     * false），且这一刺未被接受（{@code BladeStrike.accepts}：苦无在那只手中、不在冷却、每个服务端刻一刺）。血量池不适用时返回
     * false，且不改动任何状态。
     */
    static boolean refusesStab(ServerPlayerEntity attacker, ServerPlayerEntity victim, Hand hand, boolean standIn) {
        return BladeStrike.poolApplies(victim, standIn) && !BladeStrike.accepts(attacker, PROFILE, hand);
    }

    /**
     * The blow of an accepted Kunai stab, in place of the path's own kill call, which the caller passes as
     * {@code kill} unchanged; see {@code BladeStrike.strike}. The caller pays the 30 s cooldown only if the result
     * {@code costsAKill()}.
     * 已被接受的苦无刺击的这一击，用来取代该路径自身的击杀调用——调用方把后者原样作为 {@code kill} 传入；见
     * {@code BladeStrike.strike}。只有结果 {@code costsAKill()} 时，调用方才支付 30 秒冷却。
     */
    static BladeStrike.Result strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, boolean standIn,
                                     Runnable kill) {
        return BladeStrike.strike(attacker, victim, PROFILE, standIn, kill);
    }
}
