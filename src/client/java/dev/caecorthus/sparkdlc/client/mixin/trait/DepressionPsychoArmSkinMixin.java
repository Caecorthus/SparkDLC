package dev.caecorthus.sparkdlc.client.mixin.trait;

import dev.caecorthus.sparkdlc.client.trait.render.DepressionPsychoTextures;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Re-applies the Depression arm texture after Wathe's default psycho arm override.
 * 在 wathe 默认疯魔手臂覆盖之后，再把抑郁手臂贴图切回抑郁词条自己的贴图。
 *
 * <p>Wathe's arm override is a ModifyVariable on the same STORE in renderArm (priority 1000). Several ModifyVariables
 * on one STORE run in ascending priority, so this one needs a priority above 1000 to have the last word.
 * <p>Wathe 的手臂覆盖是 renderArm 中同一 STORE 上的 ModifyVariable（优先级 1000）。同一 STORE 上的多个 ModifyVariable
 * 按优先级从低到高执行，因此这里的优先级必须高于 1000 才能最后生效。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 1500)
public abstract class DepressionPsychoArmSkinMixin {
    @ModifyVariable(method = "renderArm", at = @At("STORE"), ordinal = 0)
    private Identifier sparkdlc$depressionPsychoArmTextureAfterWathe(Identifier skinTexture) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        // Same rule as the body skin: Depression grey also needs Wathe psycho (getter, not field).
        // 与身体皮肤同一规则：抑郁灰度同样要求 Wathe 疯魔（读取方法而非字段）。
        if (!SparkDlcServerConnection.isConfirmedServer()
                || player == null
                || !TraitPlayerComponent.KEY.get(player).isDepressionPsychoActive()
                || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0) {
            return skinTexture;
        }
        return DepressionPsychoTextures.forModel(player.getSkinTextures().model());
    }
}
