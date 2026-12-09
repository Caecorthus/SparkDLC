package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Default edit mode freezes creature AI on the shared editing copy: goal/target selectors,
 * navigation and the despawn counter never run while the map author is editing, and the full
 * simulation switch restores them. Bodies keep their physics — items, projectiles and gravity are
 * ordinary entity movement, not AI. Prepared match copies and real arenas are untouched: only an
 * editing copy whose simulation switch is off is gated.
 * 默认编辑模式冻结共享编辑副本上的生物 AI：目标选择器、导航与消失计数在地图作者编辑时不运行，完整
 * 模拟开关恢复它们。躯体保留物理——物品、弹射物与重力属于普通实体运动，不是 AI。预热比赛副本与真实
 * 对局不受影响：只有模拟开关关闭的编辑副本被门控。
 */
@Mixin(MobEntity.class)
public abstract class SlimeEditorMobAiMixin {
    @Inject(method = "tickNewAi", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$freezeEditorMobAi(CallbackInfo ci) {
        World world = ((MobEntity) (Object) this).getWorld();
        if (!(world instanceof ServerWorld)) return;
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance != null && instance.editor() && !instance.simulating()) {
            ci.cancel();
        }
    }
}
