package dev.caecorthus.sparkdlc.compat.noellesroles;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Sword-only equivalent of the applicable branches in NoellesRoles 1.7.6's BEFORE listener.
 * Its internal early returns cannot merely be changed to allow(): iron man would hide whiskey.
 * The layers are spent by the one replay of NoellesRoles' branch, {@link NoellesShieldLayersCompat}, which the
 * body-health pool's hit rule uses too; the sword and the Savior's weapons spend both (consume and pass), on a kill
 * here and on the pool in that rule, any other hit only one.
 * 仅复现 NoellesRoles 1.7.6 监听中适用于仪礼剑的分支；仅替换返回值会漏掉铁人之后的威士忌。
 * 护盾层由对 NoellesRoles 分支的唯一一份复现 {@link NoellesShieldLayersCompat} 消耗，部位血量池的受击规则也使用它；
 * 仪礼剑与救世主的武器两者都消耗（消耗并穿过），击杀时在这里、血量池上在那条规则里；其他受击只消耗其一。
 */
public final class NoellesCeremonialSwordProtectionCompat {
    private NoellesCeremonialSwordProtectionCompat() {
    }

    public static void consumeProtections(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                          Identifier reason) {
        // Stasis has no consumable, but retains its activation record. Other early branches require
        // ASSASSINATED/GUN/DEMON_HUNTER/KNIFE and cannot apply to CEREMONIAL_BLADE.
        // 禁锢无消耗品但保留触发记录；其余前置分支限定其他死因，不适用于仪礼剑。
        if (GameWorldComponent.KEY.get(victim.getWorld()).isRole(victim, Noellesroles.JESTER)
                && JesterPlayerComponent.KEY.get(victim).inStasis) {
            NoellesShieldLayersCompat.recordBlocked(victim, killer, reason, "jester_stasis");
        }
        NoellesShieldLayersCompat.spendIronMan(victim, killer, reason);
        NoellesShieldLayersCompat.spendWhiskey(victim, killer, reason);
    }
}
