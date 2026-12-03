package dev.caecorthus.sparkdlc.item.rope;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * "不破盾" (owner 2026-11-11): the Rope's attack passes every shield and armour layer WITHOUT spending it. Since the mode
 * parity of 2026-12-03 this is written once, on the attack: the rope's one attack ({@code RopeStrangleService.strike},
 * through {@code Attacks.strike} in both damage modes) ignores shields, so the protection registry never offers it to a
 * shield (on the pool before the hit lands, in classic mode through {@code ClassicProtection} for every converted
 * shield hook), and the layers this mod does not own read the same flag from the attack running on the victim
 * ({@link #attackPassesShields}):
 * <ul>
 *   <li>NoellesRoles Iron Man buff and whiskey shield: {@code mixin/item/rope/NoellesRopeShieldPassMixin};</li>
 *   <li>Wathe psycho armour and, behind the same answer, the Specter's Otherworld shield, the Two-Faced curtain and the
 *       Bell Ringer's layer: a {@code ShouldPiercePsychoArmour} listener registered by {@code RopeStrangleService}.</li>
 * </ul>
 * {@link #passesShields} is the reading by death reason ({@code sparkdlc:strangled}), kept for the one protection that
 * steps aside for the rope although it is no shield: the Pig God's chase freeze, an immunity, which is asked about an
 * attack that ignores shields as every immunity is. Trait-type protections and role immunities are not shields and keep
 * stopping the rope (the
 * Ceremonial Sword's line): the traits Last Stand, Last Escape, Stands Firm and Depression, the Fiend's immunity, the
 * Charon's pardon, the faction-core affect vetoes, Tofana, Schrödinger's Cat, the Jester's stasis. Unlike
 * {@code CeremonialSwordProtectionPolicy}, nothing is consumed first.
 * 「不破盾」（所有者 2026-11-11）：绳索的攻击穿过所有护盾与护甲层且不消耗它们。自 2026-12-03 的模式互通起，这一点只写一次，写在
 * 攻击上：绳索唯一的攻击（{@code RopeStrangleService.strike}，两种伤害模式下都经由 {@code Attacks.strike}）无视护盾，因此保护登记表
 * 从不把它交给任何护盾（血量池在受击落下前；原模式下经 {@code ClassicProtection} 询问的每个已转换护盾钩子），而本模组并不拥有的
 * 护盾层从受害者身上正在进行的攻击读取同一标记（{@link #attackPassesShields}）：NoellesRoles 铁人与威士忌护盾由
 * {@code mixin/item/rope/NoellesRopeShieldPassMixin} 处理；Wathe 疯魔护甲以及依赖同一答案的幽魂里世界护盾、双面怜人谢幕护盾与
 * 敲钟人护盾层由 {@code RopeStrangleService} 注册的 {@code ShouldPiercePsychoArmour} 监听处理。{@link #passesShields} 是按死因
 * （{@code sparkdlc:strangled}）的读取，保留给唯一一项并非护盾却为绳索让路的保护：皮革噶的追杀定身，它是免疫，与每项免疫一样会就
 * 无视护盾的攻击被询问。词条类保护与职业免疫不是
 * 护盾，仍会挡下绳索（与仪礼剑同一条线）：词条背水一战、脱险、站得住与抑郁，魔人免疫，卡戎宽恕，阵营核心的影响否决，托法娜，
 * 薛定谔之猫，小丑禁锢。与 {@code CeremonialSwordProtectionPolicy} 不同，这里不会先消耗任何东西。
 */
public final class RopeShieldPolicy {
    private RopeShieldPolicy() {
    }

    /** The reading by death reason, for the Pig God; see the class comment. / 按死因的读取，供皮革噶使用；见类注释。 */
    public static boolean passesShields(@Nullable Identifier deathReason) {
        return SparkDlcDeathReasons.STRANGLED.equals(deathReason);
    }

    /**
     * Whether the attack running on {@code victim} right now (a classic kill call's attack, or the pool hit whose kill
     * runs) goes past every shield ({@code Attack.ignoresShields}, the rope's "不破盾"): for the layers this mod does not
     * own. False outside any attack.
     * 此刻在 {@code victim} 身上进行的攻击（原模式击杀调用的攻击，或正在执行其击杀的血量池受击）是否越过所有护盾
     * （{@code Attack.ignoresShields}，即绳索的「不破盾」）：供本模组并不拥有的护盾层使用。不在任何攻击之中时为 false。
     */
    public static boolean attackPassesShields(ServerPlayerEntity victim) {
        Attack attack = AttackScope.current(victim);
        return attack != null && attack.ignoresShields();
    }
}
