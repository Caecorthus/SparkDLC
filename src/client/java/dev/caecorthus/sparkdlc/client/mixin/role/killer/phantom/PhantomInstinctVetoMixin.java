package dev.caecorthus.sparkdlc.client.mixin.role.killer.phantom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.trait.instinct.KillerTeammateInstinct;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomInvisibilityRules;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Outermost instinct veto for an invisible Phantom outside the Final Moment (owner, 2026-12-04), above the Black Raven
 * veto (3000). {@code PhantomOutlineVetoMixin} already keeps the outline off; this keeps every other reader of the
 * instinct colour (Wathe's team-colour hook, a Magician puppet re-asking for the player it copies, the Judge, factor,
 * Black Raven and Partygoer re-queries) agreeing that the Phantom has none. The Final Moment's own answer still wins
 * because the rule lets it through. {@code remap = false}: Wathe is not a Minecraft class.
 * 终局时刻以外对隐身幽灵的最外层本能否决（所有者，2026-12-04），高于黑羽鸦否决（3000）。描边已由
 * {@code PhantomOutlineVetoMixin} 关闭；这里让其他读取本能颜色的地方（Wathe 的队伍颜色钩子、魔术师皮套按所复制的玩家重新查询、
 * 法官、因子、黑羽鸦与派对客的重新查询）一致认为幽灵没有颜色。规则在终局时刻放行，因此终局时刻的结果照常生效。
 * <p>Owner decision 2026-12-11: a living killer teammate with the instinct on (hold or toggle) still gets Wathe's
 * red teammate colour ({@link KillerTeammateInstinct}); every other viewer keeps the veto.
 * 所有者 2026-12-11 决定：存活的杀手队友本能键开启（按住或切换）时仍获得 Wathe 的杀手队友红色（{@link KillerTeammateInstinct}）；
 * 其他观察者保持否决。
 * {@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 3100)
public abstract class PhantomInstinctVetoMixin {
    @WrapMethod(method = "getInstinctHighlight")
    private static int sparkdlc$vetoInvisiblePhantomInstinct(Entity target, Operation<Integer> original) {
        if (PhantomInvisibilityRules.suppressesHighlight(target) && !KillerTeammateInstinct.revealsTeammate(target)) {
            return -1;
        }
        return original.call(target);
    }
}
