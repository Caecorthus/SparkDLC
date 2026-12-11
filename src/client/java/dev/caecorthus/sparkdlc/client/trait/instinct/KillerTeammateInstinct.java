package dev.caecorthus.sparkdlc.client.trait.instinct;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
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
        return revealsTeammate(MinecraftClient.getInstance().player, target);
    }

    /**
     * Viewer-explicit form. Both sides must be living effective killers without Conscience, the local instinct must be
     * on (held or toggled), and the server must be confirmed, so an unsynced client never reveals anything.
     * 显式观察者版本。双方都必须是存活的、没有善良的有效杀手，本地本能键必须开启（按住或切换），且服务端已确认，因此未同步的客户端绝不暴露任何东西。
     */
    public static boolean revealsTeammate(@Nullable PlayerEntity viewer, @Nullable Entity target) {
        if (viewer == null || !(target instanceof PlayerEntity targetPlayer) || viewer == targetPlayer) {
            return false;
        }
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        // The outline is the keyed teammate colour; while the instinct is off Wathe itself draws nothing.
        // 描边是本能键开启（按住或切换）时的队友颜色；本能关闭时 Wathe 自己也不会绘制。
        if (!WatheClient.isInstinctEnabled()) {
            return false;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(viewer) || !GameFunctions.isPlayerPlayingAndAlive(targetPlayer)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
        // Teammates only: a Conscience killer is effectively a good player and must not see these.
        // 仅限队友：善良杀手实际上属于好人阵营，绝不能看到这些。
        return EffectiveTraitService.isEffectiveKiller(viewer, game)
                && !EffectiveTraitService.hasConscience(viewer)
                && EffectiveTraitService.isEffectiveKiller(targetPlayer, game)
                && !EffectiveTraitService.hasConscience(targetPlayer);
    }
}
