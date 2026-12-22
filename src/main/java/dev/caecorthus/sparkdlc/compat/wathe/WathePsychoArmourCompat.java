package dev.caecorthus.sparkdlc.compat.wathe;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodChaseRuntime;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.api.event.ShouldPiercePsychoArmour;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * Wathe's psycho-mode armour, a native layer the mod does not own, and the step of Wathe's 5-argument
 * {@code killPlayer} (pinned 1.5.6) where it is spent. With psycho mode running, a kill that is neither forced nor
 * pierces ({@code ShouldPiercePsychoArmour}) takes one armour layer, syncs it, plays {@code ITEM_PSYCHO_ARMOUR} to the
 * victim only and records {@code shield_blocked} from {@code wathe:psycho_mode} with the armour left; with no layer left
 * the kill ends psycho mode and goes on. Three things here, each written once:
 * <ul>
 *     <li>the pool's answer for the armour ({@link #answerHit}), whose spend {@link #spendLayer} replays the first half
 *     through the component's public members (a hit never ends psycho mode, that is what a kill does), and which the
 *     Ceremonial Sword's and the classic pierce's kill-time steps spend through as well;</li>
 *     <li>the classic native step's pierce ({@link #pierceInClassicKill}): the armour stays Wathe's own in classic, and
 *     a classic attack with pierce left gets through one layer per pierce of its one budget;</li>
 *     <li>the step itself, for the other layers asked there in classic (the Otherworld shield, the Two-Faced curtain,
 *     the Bell Ringer's layer): {@link #passesStep} and {@link #answerAtStep}.</li>
 * </ul>
 *
 * <p>One ask per hit: inside the kill of a hit the shields have already answered ({@link AttackScope}) the listener
 * this class registers on {@code ShouldPiercePsychoArmour} answers true for that victim, so Wathe treats the kill like
 * one that pierces the armour: no second layer is spent, psycho mode ends and the death goes on, exactly as for any
 * piercing kill. Being a pierce answer, it also keeps the layers behind that same answer quiet there.</p>
 * Wathe 疯魔模式护甲：本模组并不拥有的原生护盾层，以及 Wathe 五参 {@code killPlayer}（固定版本 1.5.6）中消耗它的那一步。疯魔
 * 模式进行中，既非强制也不穿甲（{@code ShouldPiercePsychoArmour}）的击杀消耗一层护甲、同步、只对受害者播放
 * {@code ITEM_PSYCHO_ARMOUR}，并以来源 {@code wathe:psycho_mode} 记录 {@code shield_blocked} 及剩余护甲；没有剩余护甲时击杀会结束
 * 疯魔模式并继续。这里有三样东西，各只写一次：血量池上护甲的答复（{@link #answerHit}），其消耗 {@link #spendLayer} 通过组件的公开
 * 成员复现前一半（受击从不结束疯魔模式，那是击杀做的事），仪礼剑与原模式穿透在击杀时的步骤也经它消耗；原模式原生步骤的穿透
 * （{@link #pierceInClassicKill}）：原模式下护甲仍归 Wathe 自己，带剩余穿透的原模式攻击按其唯一额度的每次穿透击穿一层；该步骤本身，
 * 供原模式下在那里被询问的其他护盾层使用（里世界护盾、双面怜人谢幕护盾、敲钟人护盾层）：{@link #passesStep} 与
 * {@link #answerAtStep}。
 *
 * <p>每次受击只问一次：在护盾已作过答的受击的击杀中（{@link AttackScope}），本类注册在 {@code ShouldPiercePsychoArmour} 上的
 * 监听对该受害者回答 true，于是 Wathe 把这次击杀当作穿甲击杀处理：不再消耗第二层，疯魔模式结束，死亡继续，与任何穿甲击杀
 * 完全一致。作为穿甲答复，它也让位于同一答复之后的各护盾层在那里保持沉默。</p>
 */
public final class WathePsychoArmourCompat {
    /**
     * Wathe's psycho armour as a protection (a shield). Not saved, not on the wire.
     * Wathe 的疯魔护甲作为一项保护（护盾）。不保存，也不上线路。
     */
    public static final Identifier PSYCHO_ARMOUR_PROTECTION = SparkDLC.id("psycho_armour");

    /** The {@code shield_blocked} source of Wathe's own psycho-armour block. / Wathe 自身疯魔护甲格挡的记录来源。 */
    public static final String SOURCE = "wathe:psycho_mode";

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
     * The armour's answer on the pool, as Wathe's kill-time step answers a classic attack: {@code absorbed} after
     * spending one layer; {@code pass} for a reason that pierces the armour (voodoo, the rope, the Savior's weapons:
     * every {@code ShouldPiercePsychoArmour} listener) and with psycho mode off or no layer left. A piercing hit asks
     * again for each layer it pierces, as a classic attack's budget strips them one per pierce at kill time
     * ({@link #pierceInClassicKill}). The Ceremonial Sword ({@code CeremonialSwordProtectionPolicy}) costs one layer and
     * goes on, as its kill does ({@code GameFunctionsCeremonialSwordProtectionMixin}: one layer spent, then the kill
     * pierces): {@code spent}. In classic mode the armour stays Wathe's native step; this rule is not asked there.
     * 血量池上护甲的答复，与 Wathe 在击杀时对原模式攻击的答复一致：消耗一层后答复 {@code absorbed}；对穿甲的死因（巫毒、绳索、
     * 救世主的武器：所有 {@code ShouldPiercePsychoArmour} 监听）以及疯魔模式未开启或没有剩余护甲时答复 {@code pass}。带穿透的受击
     * 每击穿一层就再询问一次，与击杀时原模式攻击的额度按每次穿透逐层剥去护甲一致（{@link #pierceInClassicKill}）。仪礼剑
     * （{@code CeremonialSwordProtectionPolicy}）消耗一层后继续，与其击杀一致（{@code GameFunctionsCeremonialSwordProtectionMixin}：
     * 消耗一层，然后击杀穿甲）：答复 {@code spent}。原模式下护甲仍是 Wathe 的原生步骤，那里不询问本规则。
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        if (CeremonialSwordProtectionPolicy.pierces(hit.deathReason())) {
            return spendLayer(victim, hit.killer(), hit.deathReason(), SOURCE) ? ProtectionAnswer.spent()
                    : ProtectionAnswer.pass();
        }
        if (ShouldPiercePsychoArmour.EVENT.invoker().pierces(victim, hit.deathReason())) {
            return ProtectionAnswer.pass();
        }
        return spendLayer(victim, hit.killer(), hit.deathReason(), SOURCE) ? ProtectionAnswer.absorbed()
                : ProtectionAnswer.pass();
    }

    /**
     * Spends one psycho armour layer exactly as Wathe's {@code killPlayer} does when it absorbs a kill, recorded from
     * {@code source} ({@link #SOURCE} for the armour's own block; a pierce records what pierced it); false, with nothing
     * done, when psycho mode is off or no layer is left. The one copy of that spend: the pool's rule, the Ceremonial
     * Sword's kill and the classic pierce all spend through it. Pierce and force are the caller's.
     * 与 Wathe 的 {@code killPlayer} 吸收一次击杀时完全相同地消耗一层疯魔护甲，以 {@code source} 记录（护甲自身的格挡为
     * {@link #SOURCE}；被击穿时记录击穿它的东西）；疯魔模式未开启或没有剩余护甲时什么都不做，返回 false。这是该消耗唯一的一份：
     * 血量池规则、仪礼剑的击杀与原模式穿透都经它消耗。穿甲与强制由调用方判断。
     */
    public static boolean spendLayer(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                     Identifier deathReason, String source) {
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        if (psycho.getPsychoTicks() <= 0 || psycho.getArmour() <= 0) {
            return false;
        }
        psycho.setArmour(psycho.getArmour() - 1);
        psycho.sync();
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5.0F, 1.0F);
        var event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED)
                .actor(victim)
                .put("source", source)
                .put("death_reason", deathReason.toString())
                .putInt("armour_remaining", psycho.getArmour());
        if (killer != null) {
            event.target(killer);
        }
        event.record();
        return true;
    }

    /**
     * The classic native step's pierce, called by {@code GameFunctionsUsecPsychoArmourMixin} where Wathe reads the
     * armour to decide whether it absorbs ({@code armour}, the value read): that read is reached only for a non-forced,
     * non-piercing kill in psycho mode, after every layer Wathe asks before its own (the Otherworld shield, the curtain,
     * the Bell Ringer's layer), so the armour is spent last, in the order the pool asks it. While a layer is left and
     * the running classic attack has a pierce left ({@code ClassicProtection.pierceNativeLayer}: the attack's one
     * budget), one layer is stripped, recorded from {@code source}. Returns the armour left,
     * which Wathe then reads: above zero it absorbs the kill with its next layer, and this records that the armour took
     * the attack whole ({@code ClassicProtection.nativeLayerHeld}: the repeats are asked as after any shield); at zero
     * it ends psycho mode and the death goes on. Outside a classic attack nothing is pierced and the read is unchanged.
     * 原模式原生步骤的穿透，由 {@code GameFunctionsUsecPsychoArmourMixin} 在 Wathe 读取护甲以决定是否吸收之处调用（{@code armour}
     * 即读到的值）：只有疯魔模式中非强制、非穿甲的击杀才会走到这次读取，且在 Wathe 于自身护甲之前询问的每一层（里世界护盾、
     * 谢幕护盾、敲钟人护盾层）之后，因此护甲最后被消耗，与血量池询问它的顺序一致。只要还剩一层且正在执行的原模式攻击还有穿透
     * （{@code ClassicProtection.pierceNativeLayer}：攻击唯一的额度），就剥去一层，以 {@code source} 记录。返回
     * 剩余护甲，随后由 Wathe 读取：大于零时以下一层吸收击杀，并在此记录护甲整个接下了这次攻击
     * （{@code ClassicProtection.nativeLayerHeld}：与任何护盾之后一样询问重复规则）；为零时结束疯魔模式，死亡继续。不在原模式攻击
     * 之中时不击穿任何东西，读取值不变。
     */
    public static int pierceInClassicKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                          Identifier deathReason, int armour, String source) {
        // Tofana retaliates via this kill in both modes. Skip only the chase layer, not the Stowaway reward before it.
        // 仙液反噬在两种模式下都走这次击杀。只跳过追杀自带的一层，不跳过此前的偷渡客奖励盾。
        if (armour == 1 && TofanaRules.DEATH_REASON_ID.equals(deathReason)
                && PigGodChaseRuntime.ownsPsychoShield(victim)) {
            return 0;
        }
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        int left = armour;
        while (left > 0 && ClassicProtection.pierceNativeLayer(victim)) {
            spendLayer(victim, killer, deathReason, source);
            left = psycho.getArmour();
        }
        if (left > 0) {
            ClassicProtection.nativeLayerHeld(PSYCHO_ARMOUR_PROTECTION, victim);
        }
        return left;
    }

    /**
     * Whether Wathe's {@code killPlayer} passes its psycho-armour step for {@code attack} without asking any layer
     * there: a forced attack, the Ceremonial Sword (its kill turns the step's answer to "pierces",
     * {@code GameFunctionsCeremonialSwordProtectionMixin}), and every reason a {@code ShouldPiercePsychoArmour} listener
     * pierces (the rope, the Savior's weapons, voodoo). The layers asked at that step pass such an attack unspent in
     * both modes: in classic their hooks are never reached, on the pool their rules say so through this.
     * Wathe 的 {@code killPlayer} 是否在不询问其疯魔护甲结算点上任何护盾层的情况下让 {@code attack} 通过该结算点：强制攻击、仪礼剑
     * （其击杀把该结算点的答复改为“穿甲”，{@code GameFunctionsCeremonialSwordProtectionMixin}），以及任何
     * {@code ShouldPiercePsychoArmour} 监听判为穿甲的死因（绳索、救世主的武器、巫毒）。在该结算点被询问的护盾层在两种模式下都让这样的
     * 攻击不消耗地通过：原模式下其钩子根本不会被走到，血量池上其规则经由本方法这样回答。
     */
    public static boolean passesStep(Attack attack) {
        return attack.forced() || CeremonialSwordProtectionPolicy.pierces(attack.deathReason())
                || ShouldPiercePsychoArmour.EVENT.invoker().pierces(attack.victim(), attack.deathReason());
    }

    /**
     * The answer of a layer asked at Wathe's psycho-armour step (the Otherworld shield, the Two-Faced curtain, the Bell
     * Ringer's layer), the same in both modes, any attack whatever its size (owner 2026-11-30: a shield takes one whole
     * attack): {@code pass} when the attack passes the step ({@link #passesStep}) or {@code spend} finds no layer to
     * spend; otherwise the layer is spent and the answer is {@code absorbed}, which a piercing attack gets through (the
     * Dream's brewed strength, owner ruling 4 of 2026-12-03), except that a layer that is a {@code barrierToRounds}
     * answers {@code blocked} to the AXMC's round (O3: its kill hook never asked the round's pierce budget;
     * {@code SparkRoleApi.piercingShotAmmoId} names the round being settled).
     * 在 Wathe 疯魔护甲结算点被询问的护盾层（里世界护盾、双面怜人谢幕护盾、敲钟人护盾层）的答复，两种模式相同，任何攻击，无论大小
     * （所有者 2026-11-30：护盾承受一整次攻击）：攻击通过该结算点（{@link #passesStep}）或 {@code spend} 没有可消耗的层时答复
     * {@code pass}；否则该层被消耗，答复 {@code absorbed}，带穿透的攻击可以穿过它（巨幕的药水力量，所有者 2026-12-03 裁决 4）；
     * 但作为 {@code barrierToRounds} 的护盾层对 AXMC 子弹答复 {@code blocked}（O3：其击杀钩子从不询问子弹的穿透额度；
     * {@code SparkRoleApi.piercingShotAmmoId} 指明正在结算的子弹）。
     */
    public static ProtectionAnswer answerAtStep(Attack attack, BooleanSupplier spend, boolean barrierToRounds) {
        if (passesStep(attack) || !spend.getAsBoolean()) {
            return ProtectionAnswer.pass();
        }
        ServerPlayerEntity killer = attack.killer();
        return barrierToRounds && killer != null
                && SparkRoleApi.piercingShotAmmoId(attack.victim(), killer, attack.deathReason()) != null
                ? ProtectionAnswer.blocked() : ProtectionAnswer.absorbed();
    }
}
