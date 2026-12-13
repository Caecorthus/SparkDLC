package dev.caecorthus.sparkdlc.mixin.role.neutral.stowaway;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayBody;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A camouflaged Stowaway's box is half as wide in every pose, both sides ({@link StowawayBody}). RETURN, so a form that
 * replaces the whole box at HEAD (the Tomato Head's tomato, the Pig trait, which the Stowaway never rolls) still wins.
 * 已变色偷渡客的碰撞箱在任何姿势下宽度减半，两端生效（{@link StowawayBody}）。在 RETURN 处修改，因此在 HEAD 处整体替换碰撞箱
 * 的形态（特码头的西红柿、偷渡客抽不到的猪词条）仍然优先。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityStowawayBodyMixin {
    @ModifyReturnValue(method = "getBaseDimensions", at = @At("RETURN"))
    private EntityDimensions sparkdlc$thinCamouflagedStowaway(EntityDimensions original) {
        return StowawayBody.isThin((PlayerEntity) (Object) this) ? StowawayBody.thin(original) : original;
    }
}
