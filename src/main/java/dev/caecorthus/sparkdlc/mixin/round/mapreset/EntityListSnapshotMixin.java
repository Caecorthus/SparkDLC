package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.entity.Entity;
import net.minecraft.world.EntityList;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.function.Consumer;

/**
 * Vanilla swaps the live map on the first mutation during iteration. Its old snapshot can pin a player and a
 * retired arena until the next swap. Leave the snapshot intact for the entire outer pass, including other hooks.
 * 原版在遍历期间首次增删实体时交换两张表。旧快照可能通过玩家留住已卸载的副本，直到下次交换。
 * 外层遍历（包括其他钩子）结束前必须保留快照。
 */
@Mixin(EntityList.class)
public abstract class EntityListSnapshotMixin {
    @Shadow private Int2ObjectMap<Entity> entities;
    @Shadow private Int2ObjectMap<Entity> temp;
    @Shadow private @Nullable Int2ObjectMap<Entity> iterating;

    @WrapMethod(method = "forEach")
    private void sparkdlc$releaseSnapshot(Consumer<Entity> consumer, Operation<Void> original) {
        Int2ObjectMap<Entity> snapshot = entities;
        try {
            original.call(consumer);
        } finally {
            if (iterating == null && temp == snapshot && entities != snapshot) {
                snapshot.clear();
            }
        }
    }
}
