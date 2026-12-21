package dev.caecorthus.sparkdlc.mixin.faction.nativefaction;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Wathe uses 6 for all three factions. Only replace the neutral default on creation and NBT fallback, never a saved 6.
 * Wathe 三个阵营的默认除数都是 6。只改新建和读档兜底时的中立默认值，存档写明的 6 仍然有效。
 */
@Mixin(value = GameWorldComponent.class, remap = false)
public abstract class GameWorldComponentNeutralDividendMixin {
    @ModifyConstant(method = {"<init>", "readFromNbt"}, constant = @Constant(intValue = 6),
            slice = @Slice(
                    from = @At(value = "FIELD", target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;vigilanteDividend:I"),
                    to = @At(value = "FIELD", target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;neutralDividend:I")),
            require = 2, allow = 2)
    private int sparkdlc$defaultPlayersPerNeutral(int original) {
        return 12;
    }
}
