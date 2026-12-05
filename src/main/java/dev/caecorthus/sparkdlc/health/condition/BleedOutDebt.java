package dev.caecorthus.sparkdlc.health.condition;

import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * What one hit still owes if the victim it only wounded dies of the bleeding it caused (owner 2026-12-02: a bleed-out
 * credited to an attacker costs that attacker what the kill would have cost). A hit that landed without killing hands
 * over, through {@link BodyConditions#oweOnBleedOut}, the consequences its weapon declared on the attack, the very
 * things it does when its hit kills: its friendly-fire punishment, its kill cooldown, a counted use. Each is decided when the hit landed, by the weapon's
 * own code and with what that code knew then (Wathe's held punishment tasks, a listener's custom punishment, a
 * snapshot of both factions), so a later death is judged "as if that hit had killed"; a consequence that reads live
 * state when it runs (is the shooter still alive, does it still carry a gun) still reads it then.
 *
 * <p>The debt travels with the credit of a bleeding part ({@link BodyConditionComponent}): the hit whose bleed roll
 * last started or worsened the part owns credit, cause and debt together. It is paid at most once, by
 * {@link BodyConditionService} right after the bleed tick of such a part really killed the victim, and only while the
 * credited attacker is the same online player who landed the hit; it is dropped, unpaid, when the part stops bleeding
 * (time, treatment, destruction), when another hit takes the part over, and when the victim dies of anything else or
 * is reset. It is never saved.</p>
 *
 * 一次受击在只造成伤势的受害者因其引发的出血而死时仍欠下的后果（所有者 2026-12-02：记在攻击者名下的流血致死，让该攻击者付出
 * 这次击杀本应付出的代价）。命中但未击杀的一击通过 {@link BodyConditions#oweOnBleedOut} 交出其武器在攻击上声明的后果，即它在击杀时所做的事：误杀惩罚、
 * 击杀冷却、计次。每一项都在命中时由武器自己的代码、凭当时所知作出判定（Wathe 扣下的惩罚任务、监听器的自定义惩罚、双方阵营的
 * 快照），因此之后的死亡按“如同那一击击杀了受害者”来判定；执行时读取实时状态的后果（射手是否还活着、是否还带着枪）仍在执行时
 * 读取。
 *
 * <p>这笔欠下的后果随出血部位的归属一起流转（{@link BodyConditionComponent}）：最近一次让该部位开始出血或加重的那一击同时拥有
 * 归属、起因与欠下的后果。它至多支付一次：由 {@link BodyConditionService} 在这样一个部位的出血跳伤真正杀死受害者之后立即支付，
 * 且只在被记名的攻击者仍是当初落下那一击的同一名在线玩家时支付；在该部位止血（时间、治疗、损毁）、被另一击接手，或受害者死于
 * 别的原因或被重置时，它被直接丢弃而不支付。它从不保存。</p>
 */
final class BleedOutDebt {
    private final ServerPlayerEntity attacker;
    private final List<Runnable> consequences = new ArrayList<>(2);

    BleedOutDebt(ServerPlayerEntity attacker) {
        this.attacker = attacker;
    }

    /** The player who landed the hit, as the entity it was then. / 落下那一击的玩家（当时的实体）。 */
    ServerPlayerEntity attacker() {
        return attacker;
    }

    void add(Runnable consequence) {
        consequences.add(consequence);
    }

    /**
     * Runs every consequence, in the order they were handed over (the order the weapon's handler would have run them
     * after its kill). / 按交出的顺序执行每一项后果（即武器的处理代码在其击杀之后执行它们的顺序）。
     */
    void pay() {
        for (Runnable consequence : List.copyOf(consequences)) {
            consequence.run();
        }
    }
}
