package dev.caecorthus.sparkdlc.attack.api;

import dev.caecorthus.sparkdlc.attack.AttackFrames;
import dev.caecorthus.sparkdlc.attack.ClassicAttack;
import dev.doctor4t.wathe.api.event.KillPlayer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The classic adapter of the protections: the one-line body of every classic kill hook of a protection. The hook stays
 * exactly where it always was (its mixin, priority and config entry, or its {@code KillPlayer.BEFORE} registration:
 * that order is Wathe's and is behaviour); what it decides is the protection's {@link ProtectionRule}, registered under
 * its id, asked about the current classic attack with the same arithmetic the pool uses, on the attack's one pierce
 * budget. A protection is therefore written once and answers the same way in both damage modes.
 *
 * 各项保护的原模式适配器：每个保护在原模式下的击杀钩子只剩这一行。钩子留在原处（其 mixin、优先级与配置条目，或其
 * {@code KillPlayer.BEFORE} 注册位置：那是 Wathe 的顺序，即行为）；由什么决定则是以其 id 注册的那条 {@link ProtectionRule}，以血量池
 * 所用的同一套算术、在这次攻击唯一的穿透额度上，就当前的原模式攻击询问它。因此一项保护只写一次，在两种伤害模式下作答方式相同。
 */
public final class ClassicProtection {
    private ClassicProtection() {
    }

    /**
     * Whether the kill of {@code victim} by {@code killer} for {@code reason} that is running must be cancelled by the
     * protection registered under {@code id}. False (stand down) when {@link AttackScope} says the protection's stage
     * has already answered this attack (the kill of a lethal pool hit; a condition's kill, for a shield: ruling 1). Otherwise it asks
     * the rule about the current classic attack, as this hook sees it (its killer and reason), on the attack's one
     * budget: pass, spent and scaled let the kill go on (false); voided and blocked cancel it (true); absorbed spends a
     * pierce and asks again while the budget lasts, else cancels. The answer is recorded on the attack. A shield is
     * asked only if the attack is offered to shields. A hook run outside any kill call gets an attack of its own.
     * 正在执行的、{@code killer} 因 {@code reason} 对 {@code victim} 的击杀是否须由以 {@code id} 注册的保护取消。当
     * {@link AttackScope} 表明该保护的阶段已就这次攻击作过答时（致死的血量池受击的击杀；伤病状态的击杀对护盾而言：裁决 1）为 false（让位）。
     * 否则就当前的原模式攻击（按本钩子看到的凶手与死因）在其唯一的额度上询问该规则：pass、spent、scaled 让击杀继续（false）；
     * voided、blocked 取消它（true）；absorbed 在额度尚存时花一次穿透并再问，否则取消。答复记录在攻击上。只有交给护盾的攻击才询问
     * 护盾。在任何击杀调用之外执行的钩子会得到一次单独的攻击。
     */
    public static boolean cancels(Identifier id, ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  @Nullable Identifier reason) {
        Protections.Entry protection = Protections.entry(id);
        if (protection == null) {
            throw new IllegalStateException("no protection is registered under " + id);
        }
        // A kill call that names no reason has no attack to judge (the outer wrap opens none): no protection answers
        // it, as every protection's reason table passed it before. / 未给出死因的击杀调用没有可评判的攻击（外层包装不为它打开
        // 攻击）：任何保护都不作答，与此前每项保护的死因表都放行它一致。
        if (reason == null) {
            return false;
        }
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        if (frame != null && frame.answered(protection.stage())) {
            return false;
        }
        ClassicAttack attack;
        if (frame == null) {
            attack = ClassicAttack.open(victim, killer, reason, false, null);
        } else if (frame.classic() != null) {
            attack = frame.classic().as(killer, reason);
        } else {
            // The kill of a pool hit whose shield stage was never asked (environment damage, a hit that ignores
            // shields): it is not offered to shields, so a shield has no say. / 从未询问护盾阶段的血量池受击的击杀
            // （环境伤害、无视护盾的受击）：它不交给护盾，护盾无权作答。
            return false;
        }
        return attack.ask(protection);
    }

    /**
     * A {@code KillPlayer.BEFORE} listener that is {@link #cancels} for {@code id}: cancel or null, never
     * {@code allow()}, so every later listener still runs. / 即针对 {@code id} 的 {@link #cancels} 的
     * {@code KillPlayer.BEFORE} 监听器：取消或 null，绝不 {@code allow()}，后续监听器仍会执行。
     */
    public static KillPlayer.Before before(Identifier id) {
        return (victim, killer, reason) -> cancels(id, victim, killer, reason) ? KillPlayer.KillResult.cancel() : null;
    }

    /**
     * For a native layer the mod does not own (Wathe's psycho armour, NoellesRoles' Iron Man and whiskey): spends one
     * pierce of the classic attack running on {@code victim}, true if one was left (the layer is then pierced). False
     * outside a classic attack.
     * 供本模组并不拥有的原生护盾层使用（Wathe 的疯魔护甲、NoellesRoles 的铁人与威士忌）：为正在 {@code victim} 身上执行的原模式
     * 攻击花一次穿透，有剩余时为 true（该层随即被击穿）。不在原模式攻击之中时为 false。
     */
    public static boolean pierceNativeLayer(ServerPlayerEntity victim) {
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        ClassicAttack attack = frame == null ? null : frame.classic();
        return attack != null && attack.pierceNativeLayer();
    }

    /**
     * For a native layer the mod does not own, once its native step has stopped the classic attack running on
     * {@code victim} with a layer and no pierce left (Wathe absorbs the kill with psycho armour; NoellesRoles cancels it
     * after spending Iron Man or whiskey): records that stop under {@code id}, the protection that answers for that
     * layer on the pool, so the attack is {@code ABSORBED} and the repeats (Second Strike) are asked, as after any
     * shield. Nothing outside a classic attack.
     * 供本模组并不拥有的原生护盾层使用：其原生步骤以一层、在没有剩余穿透时挡下了正在 {@code victim} 身上执行的原模式攻击之后
     * （Wathe 以疯魔护甲吸收击杀；NoellesRoles 消耗铁人或威士忌后取消击杀），以 {@code id}（血量池上为该层作答的保护）记录这次挡下，
     * 因此这次攻击为 {@code ABSORBED}，并与任何护盾之后一样询问重复规则（二次打击）。不在原模式攻击之中时不做任何事。
     */
    public static void nativeLayerHeld(Identifier id, ServerPlayerEntity victim) {
        AttackFrames.Frame frame = AttackFrames.innermost(victim);
        ClassicAttack attack = frame == null ? null : frame.classic();
        if (attack != null) {
            attack.nativeLayerHeld(id);
        }
    }
}
