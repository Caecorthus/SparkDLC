/*
 * Derived from StarRailExpress BounsRoles (AllowPlayerDeathWithKiller: a cat killer never kills the cat necromancer) at
 * commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A Cat Killer can never kill a Cat Necromancer (owner 2026-12-09, StarRailExpress {@code AllowPlayerDeathWithKiller}):
 * an immunity that voids every attack a Cat Killer answers for on a Cat Necromancer, by their real roles (never a
 * disguise), whatever the weapon or the damage mode. Every other pair passes, so no other role, faction or weapon is
 * touched. Registered after the Rival Blades' gun evasion (its classic hook is a KillPlayer.BEFORE listener of the
 * roles' step registered after the Rival Blades', from {@code CatKillerFeatureService}), with a two-mode parity
 * fixture.
 * 猫娘杀手永远杀不死猫娘召唤师（所有者 2026-12-09，StarRailExpress {@code AllowPlayerDeathWithKiller}）：一项免疫，把猫娘杀手负责的、
 * 落在猫娘召唤师身上的每次攻击判为无效，按两人的真实职业（从不看伪装），不论武器与伤害模式。其余任何组合一律放行，因此不触及任何其他
 * 职业、阵营或武器。注册在对立双刃的枪击闪避之后（其原模式钩子是职业步骤中、在对立双刃之后由 {@code CatKillerFeatureService} 注册的
 * KillPlayer.BEFORE 监听），并有双模式对照夹具。
 */
public final class CatKillerProtection {
    /** The protection id; not saved, not on the wire. / 保护 id；不保存，也不上线路。 */
    public static final Identifier PROTECTION = SparkDLC.id("cat_killer_spares_necromancer");

    private CatKillerProtection() {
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

    /** True only for a Cat Killer attacking a Cat Necromancer. / 只有猫娘杀手攻击猫娘召唤师时为 true。 */
    public static boolean spares(@Nullable Role attacker, @Nullable Role victim) {
        return CatKillerRules.isCatKiller(attacker) && CatNecromancerRules.isCatNecromancer(victim);
    }
}
