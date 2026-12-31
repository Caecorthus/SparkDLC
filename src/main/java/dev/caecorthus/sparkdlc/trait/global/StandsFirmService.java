package dev.caecorthus.sparkdlc.trait.global;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanMomentWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.lifecycle.TerminalDeathRules;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Blocks same-faction kills for 立场坚定 holders.
 * <p>Wathe resolves gun shots, knives and most scripted deaths through {@code GameFunctions.killPlayer(...)} rather
 * than {@code LivingEntity#damage}, so the {@link KillPlayer#BEFORE} hook is the only reliable interception point.
 * <p>Voodoo and falling out of the train are both invoked with a {@code null} killer, so the "killer must be a real
 * player" rule exempts them without hard-coding any death reason.
 * 立场坚定的持有者不会被同阵营杀死。Wathe 的枪击、刀刃与多数脚本致死都走 {@code killPlayer} 而非 {@code damage}，
 * 因此只有 {@link KillPlayer#BEFORE} 能可靠拦截。巫毒与坠落列车的 killer 均为 null，"必须存在真实凶手"这一条
 * 天然豁免了它们，无需硬编码死亡原因。
 */
public final class StandsFirmService {
    /** Stands Firm as a protection (an immunity). Not saved, not on the wire. / 立场坚定作为一项保护（免疫）。不保存，也不上线路。 */
    public static final Identifier PROTECTION = SparkDLC.id("stands_firm");


    private StandsFirmService() {
    }

    public static void register() {
        // The immunity's classic kill hook, in its old place among the BEFORE listeners (the traits' step): the rule
        // below, asked through the classic adapter, which answers cancel or null. Null defers to the next listener;
        // KillResult.allow() would end the BEFORE chain here and skip every later protection (Last Stand, Depression,
        // Jester, other mods' shields).
        // 该免疫在原模式下的击杀钩子，位于 BEFORE 监听中原来的位置（词条步骤）：经原模式适配器询问下方的规则，答复取消或 null。
        // 返回 null 才是“交给下一个监听器”；返回 KillResult.allow() 会直接终止 BEFORE 链，让后面的保护（背水一战、抑郁、小丑、
        // 其他模组的护盾）全部失效。
        KillPlayer.BEFORE.register(ClassicProtection.before(PROTECTION));
    }

    /**
     * Whether a same-faction attempt on a Stands Firm holder is refused: the test of the immunity ({@link #answer}).
     * 对立场坚定持有者的同阵营尝试是否被拒绝：即该免疫的判定（{@link #answer}）。
     */
    public static boolean blocksKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                     Identifier deathReason) {
        // Terminal penalties are not combat attempts, so no kill protection applies to them.
        // 终结惩罚不是战斗攻击，任何击杀保护都不对其生效。
        if (killer == null || killer == victim || TerminalDeathRules.contains(deathReason)) {
            return false;
        }
        if (!TraitPlayerComponent.KEY.get(victim).hasActiveTrait(StandsFirmTrait.ID)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        // NEUTRAL includes opponents of the Charon. Only the active Soul Moment defines this team.
        // 中立阵营也包含卡戎的敌人，只有本次亡魂时刻的成员才是队友。
        Role role = game.getRole(victim);
        if (FerrymanRules.isFerryman(role) || FerrymanRules.isLostSoul(role)) {
            FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(victim.getWorld());
            return moment.isCurrentMember(victim.getUuid(), role)
                    && moment.isCurrentMember(killer.getUuid(), game.getRole(killer));
        }
        // Faction after the traits' alignment flips: an Impostor plays for the killers and a Conscience killer for
        // the civilians, so the role's own faction would protect them from the wrong side.
        // 天赋阵营翻转后的阵营：内鬼属于杀手方、善良杀手属于好人方，直接用身份原始阵营会保护错对象。
        Faction victimFaction = EffectiveTraitService.effectiveFaction(game, victim);
        return victimFaction != Faction.NONE && victimFaction == EffectiveTraitService.effectiveFaction(game, killer);
    }

    /**
     * Stands Firm as an immunity, the same in both damage modes ({@code SparkDLC#registerProtections}): a same-faction
     * attack on a holder is voided ({@link #blocksKill}). On the pool the landing asks it before the hit lands; in
     * classic mode its {@code KillPlayer.BEFORE} hook ({@link #register}) asks it through {@code ClassicProtection}.
     * 立场坚定作为一项免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}）：落在持有者身上的同阵营攻击判为无效
     * （{@link #blocksKill}）。血量池在受击落下前询问它；原模式下其 {@code KillPlayer.BEFORE} 钩子（{@link #register}）经
     * {@code ClassicProtection} 询问它。
     */
    public static ProtectionAnswer answer(Attack attack) {
        return blocksKill(attack.victim(), attack.killer(), attack.deathReason())
                ? ProtectionAnswer.voided()
                : ProtectionAnswer.pass();
    }
}
