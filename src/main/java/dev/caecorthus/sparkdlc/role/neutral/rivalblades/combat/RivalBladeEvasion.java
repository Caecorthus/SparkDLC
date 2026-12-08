/*
 * Derived from StarRailExpress RivalBladeCombat.handleGunHit at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * The duellist's answer to a gun shot of its rival (spec §3.2, the gun-clash): inside the dodge i-frames the shot does
 * nothing (an immunity: {@code voided}, the shooter is told "dodged"); into an open parry with both off their clash
 * cooldown it starts a clash in the parrier's favour (-15 perfect, -8 otherwise) and the shot is held
 * ({@code blocked}: the parry window is spent on it). Only a shot by the victim's own DUELING rival with Wathe's gun
 * death reason is answered; every other attack passes, so no other player, role or weapon is touched. The blade's own
 * blows check the i-frames and parry before they strike and never reach this rule with anything to answer.
 * Registered as an immunity after the Pig God's chase freeze (its classic hook is a KillPlayer.BEFORE listener of the
 * roles' step registered after the Pig God's), with a two-mode parity fixture.
 *
 * <p>The size of a gun hit between the pair is unchanged here: the gun's own attack lands on the pool as it does for
 * anyone (classic: a kill the duel's shields answer).</p>
 *
 * 决斗者对宿敌枪击的应答（规格 §3.2，枪击拼刀）：处于闪避无敌帧内时这一枪无效（免疫：{@code voided}，告知射手“闪开了”）；
 * 打在打开的格挡上且双方都不在拼刀冷却中时，以格挡方占优（完美 -15，否则 -8）开始拼刀，这一枪被挡下（{@code blocked}：格挡窗口
 * 为它消耗）。只应答受害者自己的、决斗中的宿敌以 Wathe 枪械死因打出的一枪；其他攻击一律放行，因此不触及任何其他玩家、职业或武器。
 * 长刀自身的攻击在出手前就检查无敌帧与格挡，到达本规则时不会有需要应答的内容。注册为免疫，位于皮革噶的追杀定身之后（其原模式钩子
 * 是职业步骤中、在皮革噶的之后注册的 KillPlayer.BEFORE 监听），并有双模式对照夹具。
 *
 * <p>这里不改变两人之间枪击的伤害大小：枪械自身的攻击像对任何人一样落在血量池上（原模式下即一次击杀，由决斗护盾应答）。</p>
 */
public final class RivalBladeEvasion {
    /** The protection id. / 保护 id。 */
    public static final Identifier PROTECTION = SparkDLC.id("rival_blades_evasion");

    private RivalBladeEvasion() {
    }

    /** The rule (see the class comment). / 规则（见类注释）。 */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        ServerPlayerEntity shooter = attack.killer();
        if (shooter == null || !GameConstants.DeathReasons.GUN.equals(attack.deathReason())
                || !RivalDuelWorldComponent.isDuelPair(victim, shooter)) {
            return ProtectionAnswer.pass();
        }
        long now = victim.getServerWorld().getTime();
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(victim);
        if (state.inDodgeIFrames(now)) {
            shooter.sendMessage(Text.translatable(RivalBladeCombat.DODGED_KEY).formatted(Formatting.AQUA), true);
            return ProtectionAnswer.voided();
        }
        if (state.parrying(now)) {
            int favour = state.perfectParry(now) ? RivalBladesRules.CLASH_FAVOR_PERFECT_PARRY
                    : RivalBladesRules.CLASH_FAVOR_PARRY;
            if (RivalBladeClashes.start(shooter, victim, favour)) {
                return ProtectionAnswer.blocked();
            }
        }
        return ProtectionAnswer.pass();
    }
}
