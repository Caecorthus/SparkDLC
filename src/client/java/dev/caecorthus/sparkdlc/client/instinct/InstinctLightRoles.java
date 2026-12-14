package dev.caecorthus.sparkdlc.client.instinct;

import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.barbarian.BarbarianInstinct;
import dev.caecorthus.sparkdlc.client.role.jiahao.corruptcop.CorruptCopClientHooks;
import dev.caecorthus.sparkdlc.client.role.neutral.furandoru.FurandoruInstinct;

/**
 * The mod's roles that get Wathe's killer-style instinct light without killer rights, asked in this order: the
 * Corrupt Cop, the roles of {@link WitchInstinctClientHooks}, the Devil's Sister ({@link FurandoruInstinct},
 * 2026-12-09), the Barbarian in its berserk form ({@link BarbarianInstinct}, 2026-12-09). Each answer already reads
 * the instinct key through Wathe's gates. One list for {@code InstinctLightGateMixin} and {@link InstinctMoodles}.
 * 无杀手权限也获得 Wathe 杀手式本能亮度的本模组角色，按此顺序询问：黑警、{@link WitchInstinctClientHooks} 的角色、恶魔之妹
 * （{@link FurandoruInstinct}，2026-12-09）、魔了形态中的野人（{@link BarbarianInstinct}，2026-12-09）。每个回答都已经通过
 * Wathe 的入口读取本能键。{@code InstinctLightGateMixin} 与 {@link InstinctMoodles} 共用这一份名单。
 */
public final class InstinctLightRoles {
    private InstinctLightRoles() {
    }

    /** Whether one of these roles lights the local player's instinct now. / 此刻是否有上述角色点亮本地玩家的本能。 */
    public static boolean lightsInstinct() {
        return CorruptCopClientHooks.usesKillerStyleInstinctLight()
                || WitchInstinctClientHooks.usesKillerStyleInstinctLight()
                || FurandoruInstinct.usesKillerStyleInstinctLight()
                || BarbarianInstinct.usesKillerStyleInstinctLight();
    }
}
