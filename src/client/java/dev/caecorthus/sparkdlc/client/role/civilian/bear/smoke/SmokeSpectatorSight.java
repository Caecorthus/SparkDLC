package dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke;

import dev.caecorthus.sparkdlc.client.render.LocalViewerSnapshot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Client-only: BEAR smoke hides nothing from a viewer who may see spectator information (Wathe's
 * {@code canSeeSpectatorInformation}: spectator or creative AND not a living participant, i.e. dead spectators,
 * spectating non-participants, creative admins). Such a viewer keeps Wathe's spectator instinct through smoke, as
 * through walls: no {@code hasOutline} veto ({@code SmokeEntityOcclusion}), no per-pixel outline mask
 * ({@code SmokeOutlineMask}), no body cull while the billboard fallback runs (a culled body draws no outline either),
 * and no label or hint filter ({@code SmokeLabelOcclusion}, so labels keep agreeing with outlines). The owner rule
 * "no faction sees instinct through smoke" (2026-11-05) still binds everyone playing, apart from teammates' outlines
 * ({@code SmokeCohortSight}, 2026-12-09): a living participant in spectator mode (a Rift Gate occupant, a feign-dead
 * Fiend) is not exempt. The smoke itself is still
 * drawn for everyone. Presentation only; nothing is sent.
 * 纯客户端：BEAR 烟雾对可查看旁观信息的观察者（Wathe 的 {@code canSeeSpectatorInformation}：旁观或创造模式，且不是存活
 * 参与者，即死亡旁观者、旁观中的非参与者、创造模式管理员）什么都不遮挡。这类观察者像穿墙一样透过烟保有 Wathe 的旁观本能：
 * 没有 {@code hasOutline} 否决（{@code SmokeEntityOcclusion}）、没有逐像素描边遮罩（{@code SmokeOutlineMask}）、公告板兜底
 * 运行时也不剔除身体（被剔除的身体同样画不出描边），标签与提示也不过滤（{@code SmokeLabelOcclusion}，使标签与描边保持一致）。
 * 所有者规则“任何阵营都不能透过烟用本能透视”（2026-11-05）对所有在局玩家依旧有效（队友的描边除外，
 * {@code SmokeCohortSight}，2026-12-09）：处于旁观模式的存活参与者
 * （隙行门内的玩家、假死的魔人）不豁免。烟本身对所有人照常绘制。仅为显示，不发送任何数据。
 */
public final class SmokeSpectatorSight {
    private SmokeSpectatorSight() {
    }

    /**
     * Whether the local player sees through BEAR smoke. Client or render thread; the viewer facts are memoized per
     * world pass by {@link LocalViewerSnapshot} and recomputed elsewhere.
     * 本地玩家是否能透过 BEAR 烟雾。客户端或渲染线程；观察者事实在世界 pass 内由 {@link LocalViewerSnapshot} 缓存，其余场合实时计算。
     */
    public static boolean seesThroughSmoke() {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        return viewer != null && seesThroughSmoke(LocalViewerSnapshot.spectatingOrCreative(viewer),
                LocalViewerSnapshot.playingAndAlive(viewer));
    }

    /** Pure rule: spectator or creative, and not a living participant. / 纯规则：旁观或创造模式，且不是存活参与者。 */
    public static boolean seesThroughSmoke(boolean viewerSpectatingOrCreative, boolean viewerPlayingAndAlive) {
        return viewerSpectatingOrCreative && !viewerPlayingAndAlive;
    }
}
