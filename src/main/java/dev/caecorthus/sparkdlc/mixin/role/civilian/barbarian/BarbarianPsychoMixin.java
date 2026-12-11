package dev.caecorthus.sparkdlc.mixin.role.civilian.barbarian;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The berserk form reuses Wathe's psycho timer, skin and hotbar lock without the bat: while
 * {@link BarbarianBerserkService} starts its own psycho ({@link BarbarianBerserkService#isStartingBatless}, a scope it
 * opens around that one call) the bat insertion is skipped and reported as done, so the start never fails on a full
 * hotbar. Every other psycho start gets its bat as before. Wathe's client only re-selects a bat that is in the
 * hotbar and its {@code stopPsycho} only removes bats, so with no bat neither needs a wrap.
 * 魔了形态复用 Wathe 的疯魔计时、皮肤与快捷栏锁，但没有球棒：当 {@link BarbarianBerserkService} 开始它自己的疯魔时
 * （{@link BarbarianBerserkService#isStartingBatless}，它只围绕那一次调用打开的作用域），跳过球棒发放并按已完成上报，因此快捷栏
 * 已满时也不会启动失败。其他任何疯魔照常获得球棒。Wathe 的客户端只会重新选中快捷栏里的球棒，其 {@code stopPsycho} 只会移除球棒，
 * 因此没有球棒时二者都无需包装。
 */
@Mixin(value = PlayerPsychoComponent.class, remap = false)
public abstract class BarbarianPsychoMixin {
    @WrapOperation(method = "startPsycho(Ldev/doctor4t/wathe/api/event/PsychoType;)Z",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/util/ShopEntry;insertStackInFreeSlot(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/item/ItemStack;)Z"))
    private boolean sparkdlc$skipBerserkBat(PlayerEntity owner, ItemStack stack, Operation<Boolean> original) {
        return BarbarianBerserkService.isStartingBatless(owner) || original.call(owner, stack);
    }
}
