/*
 * Derived from StarRailExpress SackGhostEffigyRenderer (render, shouldRender, entitySkin) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.UUID;

/**
 * The Effigy's "split open and lunge": when a player other than its owner comes within 3.2 blocks the skin starts to
 * part down the middle, and by 1.4 blocks it hangs open with the ghost reaching out of it. Called from one line of
 * {@code SackGhostEffigyEntityRenderer#render}; while it answers true it has drawn the whole figure (or nothing, beyond
 * 48 blocks) and the renderer draws no plain skin. The client knows no factions, so the nearest living, non-spectating
 * player drives the animation whoever it is; it picks no target.
 * 草人的“裂开并扑出”：当主人以外的玩家进入 3.2 格时皮囊开始从中间裂开，到 1.4 格时完全敞开，厉鬼从中探出。由
 * {@code SackGhostEffigyEntityRenderer#render} 的一行调用；返回 true 时它已绘制整个人形（或在 48 格之外什么都不画），渲染器不再绘制
 * 普通皮肤。客户端不知道阵营，因此由最近的存活且非旁观的玩家驱动动画，不论是谁；它不选择目标。
 */
public final class SackGhostEffigyLunge {
    private SackGhostEffigyLunge() {
    }

    /**
     * Draws the split effigy in the renderer's frame (world-aligned, origin at the effigy's feet). True when the plain
     * skin must not be drawn.
     * 在渲染器的坐标系（世界对齐，原点为草人脚下）中绘制裂开的草人。返回 true 表示不应再绘制普通皮肤。
     */
    public static boolean render(SackGhostEffigyEntity entity, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light) {
        MinecraftClient client = MinecraftClient.getInstance();
        double range = SackGhostFxRules.EFFIGY_RENDER_RANGE;
        if (client.gameRenderer.getCamera().getPos().squaredDistanceTo(entity.getPos()) > range * range) {
            return true;
        }
        UUID owner = entity.ownerUuid();
        float nearest = 4.0F;
        for (PlayerEntity player : entity.getWorld().getPlayers()) {
            if (!player.getUuid().equals(owner) && player.isAlive() && !player.isSpectator()) {
                nearest = Math.min(nearest, entity.distanceTo(player));
            }
        }
        float split = SackGhostFxRules.effigySplit(nearest);
        if (split <= SackGhostFxRules.EFFIGY_SPLIT_VISIBLE) {
            return false;
        }
        float partial = SackGhostFxClock.partial(tickDelta);
        float yaw = MathHelper.lerpAngleDegrees(partial, entity.prevBodyYaw, entity.bodyYaw);
        float headYaw = MathHelper.wrapDegrees(MathHelper.lerpAngleDegrees(partial, entity.prevHeadYaw, entity.headYaw)
                - yaw);
        SackGhostSkinFigure.Pose pose = new SackGhostSkinFigure.Pose(skin(client, entity, owner), yaw, headYaw,
                entity.getPitch(partial), entity.limbAnimator.getPos(partial), entity.limbAnimator.getSpeed(partial),
                1.0F);
        SackGhostSkinFigure.render(pose, matrices, consumers, light, 1.0F, split);
        if (split > SackGhostFxRules.EFFIGY_GHOST_VISIBLE) {
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
            matrices.translate(0.0D, 0.1D, 0.55D * split);
            SackGhostInk.ghost(matrices, consumers, light, SackGhostFxClock.time(tickDelta), 0.0F, -15.0F,
                    0.85F + split * 0.15F, split, split * 0.8F, split);
            matrices.pop();
        }
        return true;
    }

    /** The owner's skin: the owner's entity, else its tab-list entry, else the default skin of its UUID. / 主人的皮肤：主人实体，否则玩家列表条目，否则其 UUID 的默认皮肤。 */
    private static SackGhostSkinFigure.Skin skin(MinecraftClient client, SackGhostEffigyEntity entity, UUID owner) {
        if (owner == null) {
            return SackGhostSkinFigure.Skin.of(DefaultSkinHelper.getSkinTextures(entity.getUuid()));
        }
        PlayerEntity player = entity.getWorld().getPlayerByUuid(owner);
        if (player != null) {
            return SackGhostSkinFigure.skin(player);
        }
        PlayerListEntry entry = client.getNetworkHandler() == null ? null
                : client.getNetworkHandler().getPlayerListEntry(owner);
        return SackGhostSkinFigure.Skin.of(entry != null ? entry.getSkinTextures()
                : DefaultSkinHelper.getSkinTextures(owner));
    }
}
