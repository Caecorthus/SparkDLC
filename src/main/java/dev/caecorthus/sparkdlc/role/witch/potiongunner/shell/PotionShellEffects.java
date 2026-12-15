package dev.caecorthus.sparkdlc.role.witch.potiongunner.shell;

import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.AcShellEffect;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.DkShellEffect;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.MrShellEffect;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.TrShellEffect;

/**
 * Dispatches a resolved blast to its shell effect. Effects run on the server thread after targeting is final.
 * 把已判定的爆炸分派给对应炮弹效果。效果在目标确定后于服务端线程执行。
 */
public final class PotionShellEffects {
    private PotionShellEffects() {
    }

    /** Runs the effect; returns the coins a GW-MR shell stole for the gunner, 0 otherwise. / 执行效果；返回 GW-MR 为药炮手偷到的金币，其余为 0。 */
    public static int apply(PotionBlastContext context) {
        switch (context.type()) {
            case DK -> DkShellEffect.apply(context);
            case AC -> AcShellEffect.apply(context);
            case MR -> {
                return MrShellEffect.apply(context);
            }
            case TR -> TrShellEffect.apply(context);
        }
        return 0;
    }
}
