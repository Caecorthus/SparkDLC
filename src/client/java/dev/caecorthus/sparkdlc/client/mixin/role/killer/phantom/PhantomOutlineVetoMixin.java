package dev.caecorthus.sparkdlc.client.mixin.role.killer.phantom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.trait.instinct.KillerTeammateInstinct;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomInvisibilityRules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * No outline of any kind on an invisible Phantom outside the Final Moment (owner, 2026-12-04; rule in
 * {@link PhantomInvisibilityRules#suppressesHighlight}). Vanilla draws an invisible entity whose outline is on as a full
 * silhouette, and every outline reaches the screen through this method: instinct colours, vanilla Glowing (Noisemaker,
 * Conscience bomb, Saint shot and the rest) and the spectator "highlight players" key. It only turns an outline off,
 * so it sits outermost, above the Undercover veto (2500).
 * <p>Owner decision 2026-12-11: a living killer teammate with the instinct on (hold or toggle) is let through, so
 * Wathe draws its red teammate outline ({@link KillerTeammateInstinct}); every other viewer keeps the veto.
 * 终局时刻以外，隐身的幽灵不显示任何描边（所有者，2026-12-04；规则见
 * {@link PhantomInvisibilityRules#suppressesHighlight}）。原版会把开着描边的隐身实体画成完整轮廓，而所有描边都经由本方法上屏：
 * 本能颜色、原版发光（噪音制造者、良心炸弹、圣人枪击等）以及旁观者的“高亮玩家”键。它只会关闭描边，因此放在最外层，
 * 高于卧底否决（2500）。
 * <p>所有者 2026-12-11 决定：存活的杀手队友本能键开启（按住或切换）时放行，由 Wathe 绘制杀手队友红色描边
 * （{@link KillerTeammateInstinct}）；其他观察者保持否决。
 */
@Mixin(value = MinecraftClient.class, priority = 3000)
public abstract class PhantomOutlineVetoMixin {
    @WrapMethod(method = "hasOutline")
    private boolean sparkdlc$noOutlineOnInvisiblePhantom(Entity entity, Operation<Boolean> original) {
        return !(PhantomInvisibilityRules.suppressesHighlight(entity)
                && !KillerTeammateInstinct.revealsTeammate(entity)) && original.call(entity);
    }
}
