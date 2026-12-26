/*
 * Derived from StarRailExpress BounsRoles (AllowPlayerDeathWithKiller: a cat killer never kills the cat necromancer) at
 * commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A Cat Killer spares a Cat Necromancer (owner 2026-12-09, StarRailExpress {@code AllowPlayerDeathWithKiller}) unless
 * only the attacker has Conscience. The immunity reads real roles, never disguises, for every weapon in both modes.
 * Registered after the Rival Blades' gun evasion (its classic hook is a KillPlayer.BEFORE listener of the roles' step
 * registered after the Rival Blades', from {@code CatKillerFeatureService}), with a two-mode parity fixture.
 * 猫娘杀手伤不到猫娘召唤师（所有者 2026-12-09，StarRailExpress {@code AllowPlayerDeathWithKiller}），除非只有攻击者带善良。
 * 这项免疫按两人的真实职业（从不看伪装），不论武器与伤害模式。
 * 注册在对立双刃的枪击闪避之后（其原模式钩子是职业步骤中、在对立双刃之后由 {@code CatKillerFeatureService} 注册的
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
        if (!spares(game.getRole(attacker), game.getRole(victim))) {
            return ProtectionAnswer.pass();
        }
        if (SparkTraitsApi.hasActiveTrait(attacker, TraitIds.CONSCIENCE)
                && !SparkTraitsApi.hasActiveTrait(victim, TraitIds.CONSCIENCE)) {
            return ProtectionAnswer.pass();
        }
        return ProtectionAnswer.voided();
    }

    /** The protected role pair before Conscience is applied. / 计入善良之前受保护的职业组合。 */
    public static boolean spares(@Nullable Role attacker, @Nullable Role victim) {
        return CatKillerRules.isCatKiller(attacker) && CatNecromancerRules.isCatNecromancer(victim);
    }
}
