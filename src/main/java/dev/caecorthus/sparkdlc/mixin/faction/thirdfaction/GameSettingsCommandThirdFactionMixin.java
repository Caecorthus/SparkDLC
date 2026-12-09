package dev.caecorthus.sparkdlc.mixin.faction.thirdfaction;

import com.mojang.brigadier.CommandDispatcher;
import dev.caecorthus.sparkdlc.command.WatheGhostDividendCommand;
import dev.caecorthus.sparkdlc.command.settings.ThirdFactionDividendCommand;
import dev.doctor4t.wathe.command.GameSettingsCommand;
import net.minecraft.server.command.ServerCommandSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe seam: once Wathe 1.5.6 {@code GameSettingsCommand.register} has built its settings tree, adds the
 * {@code set roleDividend third_faction <dividend>} and {@code set roleDividend ghost <dividend>} options to that same
 * tree (the root keeps Wathe's {@code Permissions.require}). The tree is later also reached under the one
 * {@code /wathe} root, like everything Wathe registers ({@code WatheCommandTree} shares the nodes, so the branches
 * are under both spellings); this injection hooking the registration itself means the branches exist no matter which
 * listener order the registration callbacks run in. The descriptor holds no
 * Minecraft class, so it is not remapped.
 * Wathe 接缝：在 Wathe 1.5.6 {@code GameSettingsCommand.register} 建好自己的设置树之后，把
 * {@code set roleDividend third_faction <dividend>} 与 {@code set roleDividend ghost <dividend>} 选项加入同一棵命令树
 * （根节点保留 Wathe 的 {@code Permissions.require}）。这棵树随后与 Wathe 注册的所有命令一样，也能从唯一 {@code /wathe}
 * 根节点下到达（{@code WatheCommandTree} 共用节点，因此两种写法下都有这些分支）；本注入钩在注册方法上，因此无论注册回调按什么监听顺序执行，分支都已存在。
 * 描述符不含 Minecraft 类，因此不做重映射。
 */
@Mixin(value = GameSettingsCommand.class, remap = false)
public abstract class GameSettingsCommandThirdFactionMixin {
    @Inject(
            method = "register(Lcom/mojang/brigadier/CommandDispatcher;)V",
            at = @At("TAIL"),
            require = 1
    )
    private static void sparkdlc$attachDividends(
            CommandDispatcher<ServerCommandSource> dispatcher,
            CallbackInfo ci
    ) {
        ThirdFactionDividendCommand.attach(dispatcher);
        WatheGhostDividendCommand.attach(dispatcher);
    }
}
