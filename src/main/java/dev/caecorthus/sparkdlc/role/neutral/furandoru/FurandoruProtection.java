package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.MaidSakuyaRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Devil's Sister cannot hurt Remilia or the Maid Sakuya (owner 2026-12-09, passive 4: "你无法伤害蕾米莉亚、女仆咲夜、
 * 帕秋莉"; Patchouli is not ported): an immunity that voids every attack a Devil's Sister answers for on a Remilia or a
 * Maid Sakuya, by their real roles (never a disguise), whatever the weapon or the damage mode. Every other pair
 * passes, so no other role, faction or weapon is touched; Remilia's servant is not covered. Registered after the
 * servant's rule (its classic hook is a KillPlayer.BEFORE listener of the roles' step registered after the servant's,
 * from {@code FurandoruFeatureService}), with a two-mode parity fixture.
 * 恶魔之妹伤害不了蕾米莉亚与女仆长咲夜（所有者 2026-12-09，被动 4：“你无法伤害蕾米莉亚、女仆咲夜、帕秋莉”；帕秋莉没有联动）：一项
 * 免疫，把恶魔之妹负责的、落在蕾米莉亚或女仆长咲夜身上的每次攻击判为无效，按真实职业（从不看伪装），不论武器与伤害模式。其余任何
 * 组合一律放行，因此不触及任何其他职业、阵营或武器；大小姐的仆从不在其内。注册在仆从的规则之后（其原模式钩子是职业步骤中、在仆从
 * 之后由 {@code FurandoruFeatureService} 注册的 KillPlayer.BEFORE 监听），并有双模式对照夹具。
 */
public final class FurandoruProtection {
    /** The protection id; not saved, not on the wire. / 保护 id；不保存，也不上线路。 */
    public static final Identifier PROTECTION = SparkDLC.id("furandoru_spares_mansion");

    private FurandoruProtection() {
    }

    /** The rule (see the class comment). / 规则（见类注释）。 */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        ServerPlayerEntity attacker = attack.killer();
        if (attacker == null || attacker == victim) {
            return ProtectionAnswer.pass();
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        return spares(game.getRole(attacker), game.getRole(victim))
                ? ProtectionAnswer.voided() : ProtectionAnswer.pass();
    }

    /** True only for a Devil's Sister attacking a Remilia or a Maid Sakuya. / 只有恶魔之妹攻击蕾米莉亚或女仆长咲夜时为 true。 */
    public static boolean spares(@Nullable Role attacker, @Nullable Role victim) {
        if (!FurandoruRules.isFurandoru(attacker) || victim == null) {
            return false;
        }
        return RemiliaRules.isRemilia(victim) || MaidSakuyaRules.ROLE_ID.equals(victim.identifier());
    }
}
