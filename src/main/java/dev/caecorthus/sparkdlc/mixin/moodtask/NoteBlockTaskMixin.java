package dev.caecorthus.sparkdlc.mixin.moodtask;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import net.minecraft.block.BlockState;
import net.minecraft.block.NoteBlock;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every note a player plays on a note block (right-click, or a hit where breaking is allowed) counts towards their
 * note-block mood task. Vanilla's {@code playNote} only queues the note when the block above is free, exactly the case
 * a note sounds, so a muffled note block does not count.
 * 玩家在音符盒上弹奏的每个音符（右键，或允许破坏方块时的左键）都计入其音符盒理智任务。原版的 {@code playNote} 只在上方
 * 方块空出时才排入音符，正是会发出声音的情况，因此被堵住的音符盒不计数。
 */
@Mixin(NoteBlock.class)
public abstract class NoteBlockTaskMixin {
    @Inject(method = "playNote", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;addSyncedBlockEvent(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/Block;II)V"))
    private void sparkdlc$countNoteForTask(Entity entity, BlockState state, World world, BlockPos pos, CallbackInfo ci) {
        if (entity instanceof ServerPlayerEntity player) {
            ExtraMoodTasks.onNotePlayed(player);
        }
    }
}
