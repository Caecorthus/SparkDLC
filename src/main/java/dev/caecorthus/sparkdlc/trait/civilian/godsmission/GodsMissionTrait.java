/*
 * Derived from StarRailExpress NRModifiers (GODS_MISSION) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.trait.civilian.godsmission;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.role.SparkDlcRoleRegistry;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAudience;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.trait.civilian.impostor.ImpostorTrait;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Hidden trait 神的使命 God's Mission (StarRailExpress's {@code gods_mission} modifier; owner 2026-12-09: "改为计时员刷新的
 * 词条"): only the NoellesRoles Time Keeper can hold it, and a living Time Keeper holding it becomes the Priest when
 * the round is down to that Time Keeper and exactly one other living civilian ({@code role.civilian.priest}). Never
 * told to its holder, unique per game, and never held while the Priest role is switched off in the role list: that
 * toggle is the switch of the whole feature.
 *
 * <p>It is not a slot trait. Its roll weight is zero, so the three slot rolls and the mid-round replacement draws never
 * pick it; {@code TraitAssignmentService#rollGodsMission} rolls it once per round instead, with StarRailExpress's
 * numbers: {@link #ROLL_CHANCE} for an eligible Time Keeper, only with at least {@link #MIN_STARTING_PLAYERS}
 * starting players. An admin lock is not a random roll and skips both numbers, like Depression's player minimum.</p>
 *
 * 隐藏词条“神的使命”（StarRailExpress 的 {@code gods_mission} 修饰符；所有者 2026-12-09：“改为计时员刷新的词条”）：只有
 * NoellesRoles 的计时员能持有；当对局只剩这名计时员与恰好一名其他存活平民时，持有它的存活计时员会变成神父
 * （{@code role.civilian.priest}）。从不告知持有者，每局唯一；神父职业在职业列表中被关闭时也不会持有：那个开关就是整个功能的开关。
 *
 * <p>它不是槽位词条。抽取权重为零，三个槽位的抽取与局中补抽都不会抽到它；改由
 * {@code TraitAssignmentService#rollGodsMission} 每局掷一次，沿用 StarRailExpress 的数值：符合条件的计时员有
 * {@link #ROLL_CHANCE} 的概率，且开局至少 {@link #MIN_STARTING_PLAYERS} 人。管理员锁定不是随机抽取，不受这两个数值限制，
 * 与抑郁的人数下限相同。</p>
 */
public final class GodsMissionTrait implements Trait {
    public static final Identifier ID = SparkDLC.id("gods_mission");
    /** StarRailExpress's modifier colour. / StarRailExpress 修饰符的颜色。 */
    public static final int COLOR = 0xF4E4A6;
    /** StarRailExpress {@code setDefaultEnableChance(3000)}: 30 %. / 30 %。 */
    public static final float ROLL_CHANCE = 0.30F;
    /** StarRailExpress {@code setDefaultEnableNeededPlayerCount(12)}. / 开局至少 12 人。 */
    public static final int MIN_STARTING_PLAYERS = 12;

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int color() {
        return COLOR;
    }

    /** Never a slot candidate; see the class comment. / 从不作为槽位候选；见类注释。 */
    @Override
    public int weight() {
        return 0;
    }

    @Override
    public double rollWeight() {
        return 0.0D;
    }

    @Override
    public boolean uniquePerGame() {
        return true;
    }

    @Override
    public boolean hiddenFromOwnerAtStart() {
        return true;
    }

    @Override
    public TraitAudience audience() {
        return TraitAudience.INNOCENT_ONLY;
    }

    @Override
    public Set<Identifier> incompatibleTraits() {
        return Set.of(LastStandTrait.ID, ImpostorTrait.ID);
    }

    @Override
    public boolean canApply(TraitSelectionContext context) {
        return Trait.super.canApply(context) && canHold(context.role(), context.gameComponent());
    }

    /**
     * The real role is the Time Keeper (exact id, never a disguise) and the Priest is enabled in the role list.
     * 真实职业是计时员（按 id 精确判断，从不看伪装），且神父在职业列表中已启用。
     */
    public static boolean canHold(@Nullable Role role, @Nullable GameWorldComponent gameComponent) {
        return gameComponent != null
                && NoellesRoleIds.isTimekeeper(role)
                && gameComponent.isRoleEnabled(SparkDlcRoleRegistry.priest());
    }

    /** Whether a round that started with this many players rolls the trait at all. / 以该人数开局的对局是否会掷这个词条。 */
    public static boolean rollsWith(int startingPlayerCount) {
        return startingPlayerCount >= MIN_STARTING_PLAYERS;
    }
}
