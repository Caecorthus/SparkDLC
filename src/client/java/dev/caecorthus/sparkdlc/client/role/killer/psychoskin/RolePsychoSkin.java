/*
 * Derived from StarRailExpress BounsRoles (the Cat Killer's getPsychoSkin) and THRemiliaRole (getPsychoSkin) at commit
 * eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.psychoskin;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A role's own psycho skin (StarRailExpress {@code getPsychoSkin}): a player of one of the roles in {@link #skinOf} in
 * Wathe's psycho mode wears that role's texture wherever Wathe would draw its psycho skin, for every viewer and on its
 * own first-person arm. Today the Cat Killer ({@link CatKillerRules#PSYCHO_SKIN}), Remilia
 * ({@link RemiliaRules#PSYCHO_SKIN}) and the Barbarian in its berserk form ({@link BarbarianRules#PSYCHO_SKIN}); it was the Cat Killer's alone until 2026-12-09, and what a Cat Killer shows is
 * unchanged. One texture for both arm models, as in StarRailExpress. Like the Depression trait's grey skin it is a
 * variant of Wathe's psycho skin, so it needs Wathe psycho, read through {@code getPsychoTicks()} rather than the
 * field: a Magician puppet that copied such a player resolves its look with that read masked to 0
 * ({@code MagicianPuppetPsychoMask}), so the puppet wears neither Wathe's psycho skin nor this one. The role is the
 * player's real synced role (Wathe's {@code getRole} is never a disguise). Render thread only.
 * 职业自己的狂暴皮肤（StarRailExpress {@code getPsychoSkin}）：{@link #skinOf} 所列职业的玩家处于 Wathe 狂暴中时，在 Wathe 本会
 * 画狂暴皮肤的每个地方都换成该职业的贴图，对所有观察者生效，也包括其自己的第一人称手臂。目前是猫娘杀手
 * （{@link CatKillerRules#PSYCHO_SKIN}）、蕾米莉亚（{@link RemiliaRules#PSYCHO_SKIN}）与魔了形态中的野人
 * （{@link BarbarianRules#PSYCHO_SKIN}）；2026-12-09 之前只属于猫娘杀手，猫娘杀手
 * 的表现没有变化。与 StarRailExpress 一样，两种手臂模型共用一张贴图。与抑郁词条的灰度皮肤一样，它是 Wathe 狂暴皮肤的变体，因此
 * 要求 Wathe 狂暴，且经 {@code getPsychoTicks()} 读取而非字段：复制了这类玩家的魔术师皮套在解析外观时，这次读取被屏蔽为 0
 * （{@code MagicianPuppetPsychoMask}），因此皮套既不穿 Wathe 狂暴皮肤，也不穿这一张。职业取玩家同步的真实职业（Wathe 的
 * {@code getRole} 从不是伪装）。仅限渲染线程。
 */
public final class RolePsychoSkin {
    private RolePsychoSkin() {
    }

    /** This player's own role psycho skin now, else {@code null}. / 该玩家此刻的职业狂暴皮肤，否则为 null。 */
    public static @Nullable Identifier textureFor(@Nullable PlayerEntity player) {
        if (player == null
                || !SparkDlcServerConnection.isConfirmedServer()
                || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0) {
            return null;
        }
        return skinOf(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /**
     * The psycho skin of {@code role}, else {@code null}: the one list of roles that have one. Pure.
     * {@code role} 的狂暴皮肤，否则为 null：拥有狂暴皮肤的职业的唯一清单。纯函数。
     */
    public static @Nullable Identifier skinOf(@Nullable Role role) {
        if (CatKillerRules.isCatKiller(role)) {
            return CatKillerRules.PSYCHO_SKIN;
        }
        if (RemiliaRules.isRemilia(role)) {
            return RemiliaRules.PSYCHO_SKIN;
        }
        // The Barbarian's berserk form is a Wathe psycho (2026-12-09). / 野人的魔了形态是一次 Wathe 疯魔（2026-12-09）。
        if (BarbarianRules.isBarbarian(role)) {
            return BarbarianRules.PSYCHO_SKIN;
        }
        return null;
    }
}
