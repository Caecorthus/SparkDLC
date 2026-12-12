package dev.caecorthus.sparkdlc.client.render;

import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaClientPresentation;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Shared wide Steve appearance for Wraiths, Vendettas and Lone Walker Moment watchers.
 * 冤魂、仇杀客和孤行者时刻观看者共用的宽臂史蒂夫外观。
 */
public final class WraithSteveProjection {
    private static final Identifier STEVE_TEXTURE =
            Identifier.ofVanilla("textures/entity/player/wide/steve.png");
    private static final SkinTextures STEVE_SKIN_TEXTURES = new SkinTextures(
            STEVE_TEXTURE,
            null,
            null,
            null,
            SkinTextures.Model.WIDE,
            true
    );

    private WraithSteveProjection() {
    }

    public static Identifier steveTexture() {
        return STEVE_TEXTURE;
    }

    public static SkinTextures steveSkinTextures() {
        return STEVE_SKIN_TEXTURES;
    }

    public static boolean shouldAnonymizePlayer(PlayerEntity target) {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        boolean localWraithProjection = viewer != null
                && target != null
                && (WraithClientState.isRestricted(viewer)
                        || VendettaClientPresentation.isActiveVendetta(viewer))
                && !viewer.getUuid().equals(target.getUuid());
        // A true spectator may see the invisible Vendetta, but never the bound killer's real-skin view.
        // 真旁观者可以看见隐身仇杀客，但不能获得绑定凶手专属的真实皮肤视角。
        return localWraithProjection
                || target != null && RefugeeComponent.hidesSkinAndBody(viewer, target.getUuid())
                || VendettaClientPresentation.shouldProjectSpectatorSteve(viewer, target);
    }

    public static boolean shouldAnonymizeCorpses() {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        return WraithClientState.isRestricted(viewer)
                || VendettaClientPresentation.isActiveVendetta(viewer);
    }
}
