package dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect;

import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastContext;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastHit;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * GW-MR: gold theft scaled by falloff, clamped at a zero balance. Since owner 2026-12-12 ("偷经济") the coins taken
 * are stolen for the gunner: {@link #apply} returns their total and the blast service pays it with the hit reward,
 * under the same eligibility (no posthumous pay; coins a dead or replaced gunner cannot take are simply gone, as all
 * of them were under D7 until then). It acts on the target's live Wathe wallet, so a disguised Black Raven loses
 * from its current disguise wallet.
 * GW-MR：按衰减偷取金币，余额不低于 0。自所有者 2026-12-12（“偷经济”）起，拿走的金币归药炮手：{@link #apply} 返回总数，
 * 由爆炸服务与命中奖励一起、按同样的资格发放（没有身后奖励；药炮手已死或已不是药炮手时，这些钱直接消失——此前按 D7
 * 一律如此）。作用于目标当前的 Wathe 钱包，因此伪装中的黑羽鸦扣的是其当前伪装身份的钱包。
 */
public final class MrShellEffect {
    static final String STOLEN_MESSAGE = "message.sparkdlc.potion_gunner.mr_stolen";

    private MrShellEffect() {
    }

    /** Applies the theft and returns the coins taken in all. / 执行偷取，返回拿走的金币总数。 */
    public static int apply(PotionBlastContext context) {
        int stolen = 0;
        for (PotionBlastHit hit : context.hits()) {
            ServerPlayerEntity target = hit.target();
            // The resolver already dropped allies and the gunner; both flags are re-checked fail-closed.
            // 判定器已剔除队友与药炮手本人；此处再按失败即关闭的原则复查两项标记。
            if (hit.ally() || PotionShellTargets.isSelf(context, hit) || !PotionShellTargets.isLiving(target)) {
                continue;
            }
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(target);
            int balance = shop.getBalance();
            int taken = MrShellEffectRules.amount(hit.factor(), balance);
            if (taken <= 0) {
                continue;
            }
            // setBalance syncs the owner's shop component. / setBalance 会同步持有者的商店组件。
            shop.setBalance(balance - taken);
            stolen += taken;
            target.sendMessage(Text.translatable(STOLEN_MESSAGE, taken), true);
        }
        return stolen;
    }
}
