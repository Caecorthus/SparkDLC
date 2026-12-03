package dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.item.grenade.BlastBodyRays;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastContext;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastHit;
import dev.caecorthus.sparkdlc.util.hitscan.RangedOriginScope;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * TR: ordinary kill of everyone hit; survivors get the 3-second fallback.
 * The kill is Wathe's non-forced 4-argument {@code killPlayer}, so every protection runs normally (shields, psycho
 * armour, Tofana retaliation on the gunner, Last Stand, a dormant Fiend). Any target still alive and playing
 * afterwards gets Blindness + Slowness II and harmless burning (a BEAR Rys-T wearer may deflect that with the shell's
 * one ricochet roll: owner Q3's own roll, superseded 2026-11-13 by "one source, one roll"); a dormant Fiend is not one,
 * since the blocked kill puts it into its spectator feign death. The blast service runs this inside Judge attribution.
 * Health mode: a target the body-health pool covers is not killed outright. The rays that struck it land as one hit
 * of {@link PotionGunnerRules#TR_RAY_DAMAGE} vanilla points each on the parts they struck, through its armour, and
 * the same kill call runs only when that leaves the pool lethal ({@code BlastBodyRays.strike}, the one entry of a
 * blast's attack, with the shell's centre as the hit's origin). The fallback is unchanged and so reaches every struck target that is still alive
 * afterwards: a wounded one, one whose kill was prevented, and one whose hit an immunity voided or a shield absorbed
 * whole before it landed.
 * TR：对所有被波及者进行普通击杀；幸存者获得 3 秒的后备效果。
 * 击杀使用 Wathe 非强制的四参数 {@code killPlayer}，所有保护照常生效（护盾、疯魔护甲、托法娜反杀药炮手、
 * 最后的坚守、休眠魔人）。之后仍存活且在对局中的目标获得失明 + 缓慢 II 与无伤燃烧（BEAR 的 Rys-T 佩戴者可凭该炮弹唯一的一次跳弹
 * 掷骰弹开：所有者 Q3 的单独掷骰已于 2026-11-13 被“一个来源只掷一次骰”取代）；休眠魔人不在此列，因为被挡下的击杀
 * 会让它进入旁观假死。爆炸服务在审判官归因内调用本效果。
 * 血量模式：部位血量池覆盖的目标不会被直接击杀。击中它的射线作为一击落在各自击中的部位上，每条
 * {@link PotionGunnerRules#TR_RAY_DAMAGE} 点原版伤害，并经过其护甲；只有血量池因此进入致死状态才执行同一个击杀调用
 * （{@code BlastBodyRays.strike}，爆炸攻击唯一的入口，以炮弹中心作为这一击的来源位置）。后备效果未作改动，因此会作用于每个被击中且之后仍存活的
 * 目标：受伤者、击杀被挡下者，以及受击在落下之前就被免疫判为无效或被护盾整个吸收者。
 */
public final class TrShellEffect {
    private TrShellEffect() {
    }

    public static void apply(PotionBlastContext context) {
        ServerPlayerEntity gunner = context.gunner();
        // BEAR: this shell is one ricochet source for every target, its kill and its fallback alike.
        // BEAR：这发炮弹对每个目标都是同一个跳弹来源，击杀与后备效果皆然。
        Object shell = new Object();
        for (PotionBlastHit hit : TrShellEffectRules.killOrder(context.hits(),
                candidate -> PotionShellTargets.isSelf(context, candidate))) {
            ServerPlayerEntity target = hit.target();
            boolean livingBefore = PotionShellTargets.isLiving(target);
            if (!livingBefore) {
                continue;
            }
            ServerPlayerEntity killer = TrShellEffectRules.killer(gunner, PotionShellTargets.isSelf(context, hit));
            Runnable kill = () -> GameFunctions.killPlayer(target, true, killer, SparkDlcDeathReasons.POTION_SHELL);
            RangedOriginScope.run(context.center(), shell, () -> { // BEAR: blast-centre origin / 爆心来源
                // One attack through the blast's one entry (2026-12-03, mode parity): with rays (health mode, a body of
                // this shell) one hit of body damage inside the same scope, whose kill above runs only if it leaves the
                // pool lethal; without them the kill as it always was. A caught crow of a body still ends it outright,
                // like a crow hit alone: a second attack, struck once the owner substitution is armed.
                // 经爆炸唯一的入口出手的一次攻击（2026-12-03，模式互通）：有射线时（血量模式、本炮弹的身体）在同一作用域内作为一击
                // 部位伤害落下，只有血量池因此进入致死状态才执行上面的击杀；没有射线时就是一贯的击杀。身体被波及的乌鸦仍会让其直接
                // 死亡，与单独命中乌鸦时一样：在主人替身装好之后出手的第二次攻击。
                BlastBodyRays.strike(target, hit.bodyRays(), PotionGunnerRules.TR_RAY_DAMAGE, killer,
                        SparkDlcDeathReasons.POTION_SHELL, context.center(), kill);
                if (hit.bodyRays() != null && hit.crow() != null && PotionShellTargets.isLiving(target)) {
                    BlackRavenCrowTargets.substitute(hit.crow());
                    BlastBodyRays.strike(target, null, PotionGunnerRules.TR_RAY_DAMAGE, killer,
                            SparkDlcDeathReasons.POTION_SHELL, context.center(), kill);
                }
            });
            // BEAR (owner Q3, superseded 2026-11-13: one source, one roll): a worn Rys-T deflects the fallback only with
            // this shell's one roll; everyone else always gets it.
            // BEAR（所有者 Q3，2026-11-13 被取代：一个来源只掷一次骰）：佩戴的 Rys-T 只凭这发炮弹唯一的一次掷骰弹开后备效果；
            // 其他人照常获得。
            if (TrShellEffectRules.needsFallback(livingBefore, PotionShellTargets.isLiving(target))
                    && !BearRicochetService.deflectsAfterEffect(target, killer, SparkDlcDeathReasons.POTION_SHELL,
                    context.center(), shell)) {
                PotionShellDebuff.apply(target, PotionGunnerRules.TR_FALLBACK_TICKS, killer);
                PotionShellBurn.ignite(target, PotionGunnerRules.TR_FALLBACK_TICKS);
            }
        }
    }
}
