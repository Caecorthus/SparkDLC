package dev.caecorthus.sparkdlc.compat.wathe;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.doctor4t.wathe.api.event.ShouldPiercePsychoArmour;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Wathe's psycho-mode armour as a shield on the body-health pool. Wathe spends it inline in its 5-argument
 * {@code killPlayer} (pinned 1.5.6): with psycho mode running, a kill that is neither forced nor pierces
 * ({@code ShouldPiercePsychoArmour}) takes one armour layer, syncs it, plays {@code ITEM_PSYCHO_ARMOUR} to the victim
 * only and records {@code shield_blocked} from {@code wathe:psycho_mode} with the armour left; with no layer left the
 * kill ends psycho mode and goes on. {@link #absorb} replays the first half through the component's public members; a
 * hit never ends psycho mode (that is what a kill does), it only finds no layer and passes.
 *
 * <p>One ask per hit: inside the kill of a hit the shields have already answered ({@link AttackScope}) the listener
 * this class registers on {@code ShouldPiercePsychoArmour} answers true for that victim, so Wathe treats the kill like
 * one that pierces the armour: no second layer is spent, psycho mode ends and the death goes on, exactly as for any
 * piercing kill. Being a pierce answer, it also keeps the Otherworld shield (behind the same answer) quiet there.</p>
 * Wathe 疯魔模式护甲，作为部位血量池上的护盾。Wathe 在其五参 {@code killPlayer}（固定版本 1.5.6）中内联消耗它：疯魔模式进行中，
 * 既非强制也不穿甲（{@code ShouldPiercePsychoArmour}）的击杀消耗一层护甲、同步、只对受害者播放 {@code ITEM_PSYCHO_ARMOUR}，
 * 并以来源 {@code wathe:psycho_mode} 记录 {@code shield_blocked} 及剩余护甲；没有剩余护甲时击杀会结束疯魔模式并继续。
 * {@link #absorb} 通过组件的公开成员复现前一半；受击从不结束疯魔模式（那是击杀做的事），只会发现没有护甲而放行。
 *
 * <p>每次受击只问一次：在护盾已作过答的受击的击杀中（{@link AttackScope}），本类注册在 {@code ShouldPiercePsychoArmour} 上的
 * 监听对该受害者回答 true，于是 Wathe 把这次击杀当作穿甲击杀处理：不再消耗第二层，疯魔模式结束，死亡继续，与任何穿甲击杀
 * 完全一致。作为穿甲答复，它也让位于同一答复之后的里世界护盾在那里保持沉默。</p>
 */
public final class WathePsychoArmourCompat {
    /**
     * Wathe's psycho armour as a protection (a shield). Not saved, not on the wire.
     * Wathe 的疯魔护甲作为一项保护（护盾）。不保存，也不上线路。
     */
    public static final Identifier PSYCHO_ARMOUR_PROTECTION = SparkDLC.id("psycho_armour");

    private static final String SOURCE = "wathe:psycho_mode";

    private WathePsychoArmourCompat() {
    }

    /**
     * Registers the psycho armour as a shield on the body-health pool ({@link #answerHit}), and the
     * {@code ShouldPiercePsychoArmour} listener that keeps the kill of an answered hit from spending it again. Called
     * once, from {@code SparkDLC#registerProtections}, which decides its place in the order; the listener's place
     * among the others does not matter, Wathe's invoker answers true if any listener does.
     * 把疯魔护甲注册为部位血量池上的护盾（{@link #answerHit}），并注册 {@code ShouldPiercePsychoArmour} 监听，使已作答受击的击杀
     * 不再消耗它。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在顺序中的位置；该监听在其他监听中的位置无关
     * 紧要，Wathe 的调用器只要有一个监听回答 true 即为 true。
     */
    public static void registerHitShield() {
        ShouldPiercePsychoArmour.EVENT.register((victim, deathReason) -> AttackScope.answered(victim, AttackScope.Stage.SHIELDS));
        Protections.registerShield(PSYCHO_ARMOUR_PROTECTION, WathePsychoArmourCompat::answerHit);
    }

    /**
     * {@code absorbed} after spending one layer, as a kill would; {@code pass} for a reason that pierces the armour
     * (voodoo, the rope, the Savior's weapons: every {@code ShouldPiercePsychoArmour} listener) and with psycho mode
     * off or no layer left. A piercing hit asks again for each layer it pierces, as the AXMC strips them one per
     * pierce at kill time ({@code GameFunctionsUsecPsychoArmourMixin}). The Ceremonial Sword
     * ({@code CeremonialSwordProtectionPolicy}) costs one layer and goes on, as its kill does
     * ({@code GameFunctionsCeremonialSwordProtectionMixin}: one layer spent, then the kill pierces): {@code spent}.
     * 像击杀那样消耗一层后答复 {@code absorbed}；对穿甲的死因（巫毒、绳索、救世主的武器：所有 {@code ShouldPiercePsychoArmour}
     * 监听）以及疯魔模式未开启或没有剩余护甲时答复 {@code pass}。带穿透的受击每击穿一层就再询问一次，与击杀时 AXMC 按穿透次数
     * 逐层剥去护甲一致（{@code GameFunctionsUsecPsychoArmourMixin}）。仪礼剑（{@code CeremonialSwordProtectionPolicy}）消耗一层后
     * 继续，与其击杀一致（{@code GameFunctionsCeremonialSwordProtectionMixin}：消耗一层，然后击杀穿甲）：答复 {@code spent}。
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        if (CeremonialSwordProtectionPolicy.pierces(hit.deathReason())) {
            return absorb(victim, hit.killer(), hit.deathReason()) ? ProtectionAnswer.spent() : ProtectionAnswer.pass();
        }
        if (ShouldPiercePsychoArmour.EVENT.invoker().pierces(victim, hit.deathReason())) {
            return ProtectionAnswer.pass();
        }
        return absorb(victim, hit.killer(), hit.deathReason()) ? ProtectionAnswer.absorbed() : ProtectionAnswer.pass();
    }

    /**
     * Spends one psycho armour layer exactly as Wathe's {@code killPlayer} does when it absorbs a kill; false, with
     * nothing done, when psycho mode is off or no layer is left. Pierce and force are the caller's.
     * 与 Wathe 的 {@code killPlayer} 吸收一次击杀时完全相同地消耗一层疯魔护甲；疯魔模式未开启或没有剩余护甲时什么都不做，返回
     * false。穿甲与强制由调用方判断。
     */
    static boolean absorb(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        if (psycho.getPsychoTicks() <= 0 || psycho.getArmour() <= 0) {
            return false;
        }
        psycho.setArmour(psycho.getArmour() - 1);
        psycho.sync();
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5.0F, 1.0F);
        var event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED)
                .actor(victim)
                .put("source", SOURCE)
                .put("death_reason", deathReason.toString())
                .putInt("armour_remaining", psycho.getArmour());
        if (killer != null) {
            event.target(killer);
        }
        event.record();
        return true;
    }
}
