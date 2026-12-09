package dev.caecorthus.sparkdlc.client.mixin.role.killer.catkiller;

import dev.caecorthus.sparkdlc.client.role.killer.catkiller.CatKillerPsychoSkin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Re-applies the Cat Killer psycho skin to the local first-person arm after Wathe's psycho arm override.
 * 在 Wathe 的狂暴手臂覆盖之后，把本地第一人称手臂换成猫娘杀手的狂暴皮肤。
 *
 * <p>Wathe's arm override is a ModifyVariable on the same STORE in renderArm (priority 1000); several ModifyVariables
 * on one STORE run in ascending priority, so 1600 has the last word, after the Depression trait's arm (1500), matching
 * the body skin's order (a role's own skin over a trait's).
 * <p>Wathe 的手臂覆盖是 renderArm 中同一 STORE 上的 ModifyVariable（优先级 1000）；同一 STORE 上的多个 ModifyVariable 按优先级
 * 从低到高执行，因此 1600 最后生效，在抑郁词条的手臂（1500）之后，与身体皮肤的顺序一致（职业自己的皮肤优先于词条的）。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 1600)
public abstract class CatKillerPsychoArmSkinMixin {
    @ModifyVariable(method = "renderArm", at = @At("STORE"), ordinal = 0)
    private Identifier sparkdlc$catKillerPsychoArmTextureAfterWathe(Identifier skinTexture) {
        Identifier texture = CatKillerPsychoSkin.textureFor(MinecraftClient.getInstance().player);
        return texture != null ? texture : skinTexture;
    }
}
