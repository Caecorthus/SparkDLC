package dev.caecorthus.sparkdlc.client.mixin.role.civilian.decreemage;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeOutline;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The Decree Mage's domain outlines (the caster, and invisible players under 禁止隐身), as the innermost wrap of
 * Wathe's highlight. MixinExtras applies {@code @WrapMethod} after every {@code @Inject} and {@code @ModifyReturnValue}
 * on the method, and among wraps a higher priority encloses a lower one: priority 100 is below every other wrap here
 * (Remilia's Servant 350, the Undercover arbiter 400 and upwards), so this one sees what the method with all its
 * HEAD and RETURN hooks answered, the -1 of a cancelling HEAD inject included, and fills only that absence; every
 * hide and veto written as a wrap (Fear, blackout, Cooling Oil, the 2900+ vetoes, the Black Raven, the Phantom) still has the last word outside it. A colour another rule gave is never replaced.
 * {@code remap = false}: Wathe is not a Minecraft class.
 * 律令法师领域的描边（施法者，以及“禁止隐身”下的隐身玩家），作为 Wathe 高亮最内层的包装。MixinExtras 在该方法的全部 {@code @Inject} 与
 * {@code @ModifyReturnValue} 之后应用 {@code @WrapMethod}，包装之间高优先级包住低优先级：优先级 100 低于这里的其他所有包装
 * （大小姐的仆从 350、卧底裁决 400 及以上），因此它看到的是带有全部 HEAD 与 RETURN 钩子的方法的答案（包括取消式 HEAD 注入返回的 -1），
 * 并且只填补这一空缺；所有写成包装的隐藏与否决（恐惧、熄灯、风油精、2900 以上的否决、黑羽鸦、幽灵）仍在其外侧拥有最终决定权。
 * 其他规则给出的颜色从不被替换。{@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 100)
public abstract class WatheClientDecreeOutlineMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$decreeDomainOutline(Entity target, Operation<Integer> original) {
        return DecreeOutline.resolve(original.call(target), target);
    }
}
