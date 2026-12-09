/*
 * Derived from StarRailExpress TouhouHandlers (AllowPlayerDeathWithKiller: a blood servant never kills Remilia) at
 * commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A servant can never kill Remilia (owner 2026-12-09: "你不能杀死吸血鬼大小姐", StarRailExpress
 * {@code AllowPlayerDeathWithKiller}): an immunity that voids every attack a servant answers for on a Remilia, by their
 * real roles (never a disguise), whatever the weapon or the damage mode. Every other pair passes, so no other role,
 * faction or weapon is touched. Registered after the Cat Killer's rule (its classic hook is a KillPlayer.BEFORE
 * listener of the roles' step registered after the Cat Killer's, from {@code RemiliaServantFeatureService}), with a
 * two-mode parity fixture.
 * 仆从永远杀不死蕾米莉亚（所有者 2026-12-09：“你不能杀死吸血鬼大小姐”，StarRailExpress {@code AllowPlayerDeathWithKiller}）：一项
 * 免疫，把仆从负责的、落在蕾米莉亚身上的每次攻击判为无效，按两人的真实职业（从不看伪装），不论武器与伤害模式。其余任何组合一律
 * 放行，因此不触及任何其他职业、阵营或武器。注册在猫娘杀手的规则之后（其原模式钩子是职业步骤中、在猫娘杀手之后由
 * {@code RemiliaServantFeatureService} 注册的 KillPlayer.BEFORE 监听），并有双模式对照夹具。
 */
public final class RemiliaServantProtection {
    /** The protection id; not saved, not on the wire. / 保护 id；不保存，也不上线路。 */
    public static final Identifier PROTECTION = SparkDLC.id("remilia_servant_spares_remilia");

    private RemiliaServantProtection() {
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

    /** True only for a servant attacking a Remilia. / 只有仆从攻击蕾米莉亚时为 true。 */
    public static boolean spares(@Nullable Role attacker, @Nullable Role victim) {
        return RemiliaServantRules.isServant(attacker) && RemiliaRules.isRemilia(victim);
    }
}
