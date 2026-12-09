package dev.caecorthus.sparkdlc.mixin.minecraft;

import com.mojang.brigadier.tree.CommandNode;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The mod's one accessor on Brigadier's {@link CommandNode}: the live {@code children} map. The only detaches the
 * mod ever performs are the ones of {@link dev.caecorthus.sparkdlc.command.WatheCommandTree}, which moves Wathe's
 * namespaced command roots under the one {@code /wathe} root and removes the stale per-map write branches; Brigadier
 * offers no public remove. Brigadier is a library outside the mappings, so the accessor is not remapped.
 * 本模组在 Brigadier {@link CommandNode} 上唯一的访问器：活跃的 {@code children} 映射。本模组执行的摘下操作只有
 * {@link dev.caecorthus.sparkdlc.command.WatheCommandTree} 中的那些——把 Wathe 的带命名空间命令根移到唯一
 * {@code /wathe} 根节点下并移除失效的每图写入分支；Brigadier 没有公开的移除手段。Brigadier 是映射表之外的库，
 * 因此访问器不做重映射。
 */
@Mixin(value = CommandNode.class, remap = false)
public interface CommandNodeChildrenAccessor {
    @Accessor("children")
    Map<String, ?> sparkdlc$children();

    /** The literal lookup index parsing reads. / 解析过程读取的字面量查找索引。 */
    @Accessor("literals")
    Map<String, ?> sparkdlc$literals();

    /** The argument lookup index parsing reads. / 解析过程读取的参数查找索引。 */
    @Accessor("arguments")
    Map<String, ?> sparkdlc$arguments();
}
