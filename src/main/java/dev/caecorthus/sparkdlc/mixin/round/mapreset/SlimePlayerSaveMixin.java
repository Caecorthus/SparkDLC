package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A discarded arena must never be the only durable login or respawn destination.
 * 仅把玩家存档的落点指向原图大厅；实时位置、背包和对局状态仍由原流程管理。
 */
@Mixin(ServerPlayerEntity.class)
public abstract class SlimePlayerSaveMixin {
    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    private void sparkdlc$saveDurableLobby(NbtCompound tag, CallbackInfo ci) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
        NativeSlimeWorld arena = NativeSlimeWorld.find(player.getWorld());
        if (arena == null) return;
        var source = player.getServer().getOverworld();
        var spawn = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps.lobbySpawn(source);
        Vec3d position = spawn.pos;
        float yaw = spawn.yaw;
        float pitch = spawn.pitch;
        String dimension = source.getRegistryKey().getValue().toString();
        tag.putString("Dimension", dimension);
        tag.putString("SpawnDimension", dimension);
        BlockPos spawnBlock = BlockPos.ofFloored(position);
        tag.putInt("SpawnX", spawnBlock.getX());
        tag.putInt("SpawnY", spawnBlock.getY());
        tag.putInt("SpawnZ", spawnBlock.getZ());
        tag.putFloat("SpawnAngle", yaw);
        tag.putBoolean("SpawnForced", true);
        NbtList pos = new NbtList();
        pos.add(NbtDouble.of(position.x));
        pos.add(NbtDouble.of(position.y));
        pos.add(NbtDouble.of(position.z));
        tag.put("Pos", pos);
        NbtList rotation = new NbtList();
        rotation.add(NbtFloat.of(yaw));
        rotation.add(NbtFloat.of(pitch));
        tag.put("Rotation", rotation);
        NbtList motion = new NbtList();
        for (int axis = 0; axis < 3; axis++) motion.add(NbtDouble.of(0));
        tag.put("Motion", motion);
        tag.putFloat("FallDistance", 0);
    }
}
