package dev.caecorthus.sparkdlc.client.role.killer.morphling;

import dev.caecorthus.sparkdlc.client.trait.instinct.KillerTeammateInstinct;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphlingCorpseRules;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;

import java.util.function.IntSupplier;

/**
 * Client side of {@link MorphlingCorpseRules}. For a corpse-mode Morphling the highlight is evaluated as if the
 * instinct key were released, like blackout sight: every key-gated answer (Wathe's killer path, the Impostor trait
 * and effective-killer colours, faction policies, add-on listeners) drops out and keyless ability outlines survive.
 * Owner decision 2026-12-11: a living killer teammate with the instinct on (hold or toggle) is not cloaked and gets
 * Wathe's red teammate outline ({@link KillerTeammateInstinct}); every other viewer keeps the cloak. Render thread only.
 * {@link MorphlingCorpseRules} 的客户端部分。对尸体模式的变形者，按“未按本能键”计算描边，与熄灯视野相同：所有需要按键的
 * 结果（Wathe 杀手路径、内鬼特质与有效杀手颜色、阵营策略、附属模组监听器）都会消失，无需按键的技能描边保留。
 * 所有者 2026-12-11 决定：存活的杀手队友本能键开启（按住或切换）时不做隐蔽，获得 Wathe 的杀手队友红色描边
 * （{@link KillerTeammateInstinct}）；其他观察者保持隐蔽。仅在渲染线程使用。
 */
public final class MorphlingCorpseInstinctClient {
    /** Key-less evaluations in progress (Magician stand-ins nest). / 正在进行的“松开按键”计算层数（魔术师替身会嵌套）。 */
    private static int keyReleasedDepth;

    private MorphlingCorpseInstinctClient() {
    }

    public static int highlight(Entity target, IntSupplier original) {
        if (keyReleasedDepth > 0 || !cloaks(target)) {
            return original.getAsInt();
        }
        keyReleasedDepth++;
        try {
            return original.getAsInt();
        } finally {
            keyReleasedDepth--;
        }
    }

    /** Whether Wathe's instinct gates must read false right now. / 此刻 Wathe 的本能入口是否必须返回 false。 */
    public static boolean releasesKey() {
        return keyReleasedDepth > 0;
    }

    /** Cheapest test first: nearly no target is in corpse mode. / 最便宜的判断在前：几乎没有目标处于尸体模式。 */
    private static boolean cloaks(Entity target) {
        if (!(target instanceof PlayerEntity player)) {
            return false;
        }
        MorphlingPlayerComponent morphling = MorphlingPlayerComponent.KEY.getNullable(player);
        if (morphling == null || !morphling.corpseMode) {
            return false;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null) {
            return false;
        }
        // Owner decision 2026-12-11: a living killer teammate with the instinct on (hold or toggle) still sees this
        // corpse as a red teammate outline, so friendly fire stays avoidable; everyone else is cloaked as before.
        // 所有者 2026-12-11 决定：存活的杀手队友本能键开启（按住或切换）时仍把这具尸体看成红色队友描边，避免误伤；其他人照旧被隐蔽。
        if (KillerTeammateInstinct.revealsTeammate(viewer, player)) {
            return false;
        }
        return MorphlingCorpseRules.hidesFromKeyedInstinct(
                true,
                viewer.getUuid().equals(player.getUuid()),
                MorphlingCorpseRules.exemptViewer(
                        GameFunctions.isPlayerPlayingAndAlive(viewer),
                        GameFunctions.isPlayerSpectatingOrCreative(viewer),
                        SparkRoleApi.isWraithActive(viewer)
                )
        );
    }
}
