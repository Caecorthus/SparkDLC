/*
 * Derived from StarRailExpress BounsRoles (the Cat Killer's getPsychoSkin) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.catkiller;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Cat Killer's own psycho skin (StarRailExpress {@code getPsychoSkin}): a Cat Killer in Wathe's psycho mode wears
 * {@link CatKillerRules#PSYCHO_SKIN} wherever Wathe would draw its psycho skin, for every viewer and on its own
 * first-person arm. One texture for both arm models, as in StarRailExpress. Like the Depression trait's grey skin it is
 * a variant of Wathe's psycho skin, so it needs Wathe psycho, read through {@code getPsychoTicks()} rather than the
 * field: a Magician puppet that copied a Cat Killer resolves its look with that read masked to 0
 * ({@code MagicianPuppetPsychoMask}), so the puppet wears neither Wathe's psycho skin nor this one. The role is the
 * player's real synced role (Wathe's {@code getRole} is never a disguise). Render thread only.
 * 猫娘杀手自己的狂暴皮肤（StarRailExpress {@code getPsychoSkin}）：处于 Wathe 狂暴中的猫娘杀手，在 Wathe 本会画狂暴皮肤的
 * 每个地方都换成 {@link CatKillerRules#PSYCHO_SKIN}，对所有观察者生效，也包括其自己的第一人称手臂。与 StarRailExpress 一样，
 * 两种手臂模型共用一张贴图。与抑郁词条的灰度皮肤一样，它是 Wathe 狂暴皮肤的变体，因此要求 Wathe 狂暴，且经
 * {@code getPsychoTicks()} 读取而非字段：复制了猫娘杀手的魔术师皮套在解析外观时，这次读取被屏蔽为 0
 * （{@code MagicianPuppetPsychoMask}），因此皮套既不穿 Wathe 狂暴皮肤，也不穿这一张。职业取玩家同步的真实职业（Wathe 的
 * {@code getRole} 从不是伪装）。仅限渲染线程。
 */
public final class CatKillerPsychoSkin {
    private CatKillerPsychoSkin() {
    }

    /** The Cat Killer psycho skin for this player now, else {@code null}. / 该玩家此刻的猫娘杀手狂暴皮肤，否则为 null。 */
    public static @Nullable Identifier textureFor(@Nullable PlayerEntity player) {
        if (player == null
                || !SparkDlcServerConnection.isConfirmedServer()
                || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0
                || !CatKillerRules.isCatKiller(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return null;
        }
        return CatKillerRules.PSYCHO_SKIN;
    }
}
