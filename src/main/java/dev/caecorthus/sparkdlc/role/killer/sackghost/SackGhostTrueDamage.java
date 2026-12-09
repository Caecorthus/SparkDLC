package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * "True damage" as the Sack Ghost's realm reads it (owner 2026-12-09): the Savior's pistol, the lightsaber and the
 * Ceremonial Sword. Only these end the realm ghost form, and the substitute death does not answer them there.
 * 布袋鬼的里世界所认的“真实伤害”（所有者 2026-12-09）：救世主的手枪、光剑与仪式剑。只有它们能终结里世界的鬼形态，替死在那里也不会
 * 对它们作答。
 */
public final class SackGhostTrueDamage {
    private SackGhostTrueDamage() {
    }

    /**
     * Whether an attack with this reason is true damage. It reads the attack's own reason, as the two rules it joins
     * do. / 带有该死因的攻击是否是真实伤害。与它合并的两条规则一样，读取的是攻击自身的死因。
     */
    public static boolean pierces(@Nullable Identifier reason) {
        return SaviorRules.isTerminalKill(reason) || CeremonialSwordProtectionPolicy.pierces(reason);
    }
}
