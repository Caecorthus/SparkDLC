package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.KillPlayer;

import java.util.Set;

/**
 * Cat Killer registration hub: the single line in RoleEvents. The role's parts are its listRoles category, the death
 * when its psycho mode ends ({@link CatKillerExpiryService}), the lockpick-only shop ({@link CatKillerShopService}) and
 * the classic hook of {@link CatKillerProtection} and the mute of {@link CatKillerSpeech}. A Cat Killer is made only by the Cat Necromancer's revival
 * ({@code role.killer.catnecromancer}), which also starts its psycho mode.
 * 猫娘杀手注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、狂暴结束即死亡（{@link CatKillerExpiryService}）、
 * 只卖开锁器的商店（{@link CatKillerShopService}）、{@link CatKillerProtection} 的原模式钩子以及 {@link CatKillerSpeech} 的禁言。猫娘杀手只能由猫娘召唤师的复活产生
 * （{@code role.killer.catnecromancer}），复活同时开启其狂暴。
 */
public final class CatKillerFeatureService {
    private static boolean registered;

    private CatKillerFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under the killers (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是杀手之下（所有者 2026-12-09）。
        RoleListCategories.assign(CatKillerRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Owner 2026-12-11, 2026-12-15: Conscience conflicts with every 【联动-残月】 role but the Cat Necromancer and
        // Remilia, who pass theirs to the Cat Killers and servants they make. / 所有者 2026-12-11、2026-12-15：善良与
        // 【联动-残月】职业冲突，只有猫娘召唤师与蕾米莉亚可以持有，并传给她们造出的猫娘杀手与仆从。
        SparkTraitsApi.registerRoleExcludedTraits(CatKillerRules::isCatKiller, Set.of(TraitIds.CONSCIENCE));
        CatKillerExpiryService.register();
        CatKillerShopService.register();
        // Owner 2026-12-12: a living Cat Killer cannot speak (text here; voice and tablet ask CatKillerSpeech).
        // 所有者 2026-12-12：存活的猫娘杀手不能说话（文字在此；语音与平板询问 CatKillerSpeech）。
        CatKillerSpeech.register();
        // The protection's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the Rival Blades' gun
        // evasion (immunity 17 in SparkDLC.registerProtections). / 保护的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在
        // 对立双刃的枪击闪避之后（SparkDLC.registerProtections 中的第 17 项免疫）。
        KillPlayer.BEFORE.register(ClassicProtection.before(CatKillerProtection.PROTECTION));
    }
}
