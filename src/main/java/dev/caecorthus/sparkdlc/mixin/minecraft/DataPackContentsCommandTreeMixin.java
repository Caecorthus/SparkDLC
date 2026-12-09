package dev.caecorthus.sparkdlc.mixin.minecraft;

import dev.caecorthus.sparkdlc.command.WatheCommandTree;
import net.minecraft.server.DataPackContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The seam that makes the one {@code /wathe} root reliable. Wathe registers its commands from a
 * {@code CommandRegistrationCallback} listener, and listener order is a mod-load-order fact the mod cannot pin down
 * exactly; hooking the end of the constructor of {@link DataPackContents} is stronger: the command manager is created
 * inside it, mod listeners have all run by the time the constructor returns, and {@code /reload} (or any datapack
 * reload) creates a new {@link DataPackContents}, so {@link WatheCommandTree#reshape} runs exactly once per
 * dispatcher, initial load and every reload alike. The functions of the data packs are parsed against this
 * dispatcher only later, during the reload the new {@link DataPackContents} is handed to, so a function may use
 * {@code wathe gameSettings ...} as well as {@code wathe:gameSettings ...}. The rewrite itself is idempotent, so a
 * repeated call is a no-op.
 * 使唯一 {@code /wathe} 根节点可靠的接缝。Wathe 通过 {@code CommandRegistrationCallback} 监听器注册命令，而监听器顺序
 * 取决于模组加载顺序，本模组无法精确固定；钩在 {@link DataPackContents} 构造器末尾则更可靠：命令管理器在该构造器内创建，
 * 构造器返回时模组的监听器都已运行完毕，而 {@code /reload}（或任何数据包重载）都会创建新的 {@link DataPackContents}，
 * 因此 {@link WatheCommandTree#reshape} 对每个分发器恰好运行一次，初次加载与每次重载都一样。数据包中的函数要到之后——新的
 * {@link DataPackContents} 被交给重载流程时——才针对这个分发器解析，因此函数既可以写 {@code wathe gameSettings ...}，
 * 也可以写 {@code wathe:gameSettings ...}。改写本身幂等，重复调用无副作用。
 */
@Mixin(DataPackContents.class)
public abstract class DataPackContentsCommandTreeMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void sparkdlc$reshapeWatheCommandTree(CallbackInfo ci) {
        WatheCommandTree.reshape(((DataPackContents) (Object) this).getCommandManager().getDispatcher());
    }
}
