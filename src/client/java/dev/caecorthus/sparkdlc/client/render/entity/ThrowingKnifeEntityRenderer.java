/*
 * Derived from StarRailExpress ThrowingKnifeRenderer at commit 398b503c46e278a11b310343c47264121cebacea
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.render.entity;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ProjectileEntityRenderer;
import net.minecraft.util.Identifier;

/**
 * The Throwing Knife in flight (2026-12-11): vanilla's arrow shape with StarRailExpress's knife texture
 * ({@code textures/entity/throwing_knife.png}, the arrow layout), as StarRailExpress draws it. The one texture serves
 * the plain knife and the Maid Sakuya's look alike, as upstream; the item sprite is not drawn in flight.
 * 飞行中的飞刀（2026-12-11）：原版箭的形状配 StarRailExpress 的飞刀贴图（{@code textures/entity/throwing_knife.png}，箭的
 * 布局），与 StarRailExpress 的画法一致。普通飞刀与女仆长咲夜外观共用这一张贴图，与上游相同；飞行中不绘制物品图片。
 */
public final class ThrowingKnifeEntityRenderer extends ProjectileEntityRenderer<ThrowingKnifeEntity> {
    private static final Identifier TEXTURE = SparkDLC.id("textures/entity/throwing_knife.png");

    public ThrowingKnifeEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public Identifier getTexture(ThrowingKnifeEntity entity) {
        return TEXTURE;
    }
}
