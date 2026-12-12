package dev.caecorthus.sparkdlc.client.instinct;

import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Owner decision 2026-12-11: a hidden killer teammate — an invisible Phantom (whatever gave the invisibility) or a
 * corpse-mode Morphling — still shows Wathe's red teammate instinct outline to living killer teammates with the
 * instinct on (hold or toggle). Viewers outside the killer team keep the old behaviour, Conscience killers included:
 * they see nothing on such a target.
 * 所有者 2026-12-11 决定：隐身的杀手队友——隐身的幽灵（无论隐身来源）或尸体模式的变形者——在存活的杀手队友本能键开启（按住或切换）时，
 * 仍显示 Wathe 的杀手队友红色本能描边。杀手队伍之外的观察者保持原样（包括善良杀手）：他们对这类目标什么都看不到。
 */
public final class KillerTeammateInstinct {
    private KillerTeammateInstinct() {
    }

    /**
     * Whether the local viewer may see {@code target} through the killer instinct right now.
     * 本地观察者此刻是否可以通过杀手本能看到 {@code target}。
     */
    public static boolean revealsTeammate(@Nullable Entity target) {
        if (!(target instanceof PlayerEntity player) || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        InstinctViewer viewer = InstinctViewer.current();
        if (viewer == null || viewer.player().getUuid().equals(player.getUuid())
                || !viewer.playingAndAlive() || !viewer.effectiveKiller()
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || GameFunctions.isPlayerSpectatingOrCreative(viewer.player())
                || GameFunctions.isPlayerSpectatingOrCreative(player)
                || !WatheClient.isInstinctEnabled()) {
            return false;
        }
        // Obscure and swallowing hide the highlight without releasing the key. Keep vanilla Glowing hidden too.
        // 障眼和吞噬会隐藏描边，但不会松开本能键。此时也不能放行原版发光。
        if (WitchInstinctSuppressionClientHooks.shouldSuppressInstinctHighlight()
                || WitchInstinctSuppressionClientHooks.shouldSuppressSwallowedInstinctHighlight(player)) {
            return false;
        }
        // A remote player's active traits are private. Use the synced Conscience flag even for a native killer.
        // 其他玩家的完整词条不会同步。即使目标是原生杀手，也要检查同步的善良本能标记。
        return !SparkTraitsApi.isConscienceVisibleToInstinct(viewer.player())
                && !SparkTraitsApi.isConscienceVisibleToInstinct(player)
                && FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(viewer.player(), viewer.game()))
                && FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(player, viewer.game()));
    }
}
