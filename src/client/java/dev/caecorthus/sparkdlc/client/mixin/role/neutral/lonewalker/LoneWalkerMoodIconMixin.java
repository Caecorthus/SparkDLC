package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerRules;
import dev.doctor4t.wathe.client.gui.MoodRenderer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Lone Walker wears the madman mood face instead of the killer's. Wathe picks the killer icon for every role
 * whose mood is faked, so the switch has to happen where that icon is chosen.
 * 孤行者戴疯魔心情脸，而不是杀手脸。Wathe 会给所有假心情身份选杀手图标，所以只能在选图标的地方改。
 */
@Mixin(MoodRenderer.class)
public class LoneWalkerMoodIconMixin {
    @Inject(method = "getKillerMoodIcon", at = @At("RETURN"), cancellable = true)
    private static void loneWalkerPsychoFace(CallbackInfoReturnable<Identifier> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(client.world);
        if (LoneWalkerRules.isLoneWalker(gameWorld.getRole(client.player))) {
            cir.setReturnValue(MoodRenderer.MOOD_PSYCHO);
        }
    }
}
