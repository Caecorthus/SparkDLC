package dev.caecorthus.sparkdlc.client.mixin.role.killer.psychoskin;

import dev.caecorthus.sparkdlc.client.role.killer.psychoskin.RolePsychoSkin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Re-applies a role's own psycho skin (the Cat Killer, Remilia: {@link RolePsychoSkin}) to the local first-person arm
 * after Wathe's psycho arm override. It was the Cat Killer's mixin until 2026-12-09 and keeps its place in the client
 * config.
 * 在 Wathe 的狂暴手臂覆盖之后，把本地第一人称手臂换成职业自己的狂暴皮肤（猫娘杀手、蕾米莉亚：{@link RolePsychoSkin}）。
 * 2026-12-09 之前它是猫娘杀手的 mixin，在客户端配置中的位置不变。
 *
 * <p>Wathe's arm override is a ModifyVariable on the same STORE in renderArm (priority 1000); several ModifyVariables
 * on one STORE run in ascending priority, so 1600 has the last word, after the Depression trait's arm (1500), matching
 * the body skin's order (a role's own skin over a trait's).
 * <p>Wathe 的手臂覆盖是 renderArm 中同一 STORE 上的 ModifyVariable（优先级 1000）；同一 STORE 上的多个 ModifyVariable 按优先级
 * 从低到高执行，因此 1600 最后生效，在抑郁词条的手臂（1500）之后，与身体皮肤的顺序一致（职业自己的皮肤优先于词条的）。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 1600)
public abstract class RolePsychoArmSkinMixin {
    @ModifyVariable(method = "renderArm", at = @At("STORE"), ordinal = 0)
    private Identifier sparkdlc$rolePsychoArmTextureAfterWathe(Identifier skinTexture) {
        Identifier texture = RolePsychoSkin.textureFor(MinecraftClient.getInstance().player);
        return texture != null ? texture : skinTexture;
    }
}
