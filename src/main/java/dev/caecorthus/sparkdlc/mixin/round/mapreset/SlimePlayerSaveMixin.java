package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A discarded arena must never be the only durable login or respawn destination.
 * 仅把玩家存档的落点指向原图大厅；实时位置、背包和对局状态仍由原流程管理。
 *
 * <p>The player's own spawn point is theirs: a bed or {@code /spawnpoint} set outside the arenas is saved
 * as it is. The lobby is written only for a player who has none, or whose spawn point names a runtime copy,
 * which will not exist at the next login. A
 * vehicle the player rides inside the copy is not saved with them either: on login vanilla would recreate
 * it in the lobby world at its arena coordinates and seat the player on it there.
 * 玩家自己的重生点属于玩家：在场地之外用床或 {@code /spawnpoint} 设下的重生点原样保存；只有玩家没有重生点，
 * 或其重生点指向某个运行副本（下次登录时已不存在）时，才写入大厅。玩家在副本内骑乘的载具也不随玩家保存：否则登录时原版会在大厅世界按场地坐标
 * 重新生成它，并把玩家放上去。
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
        if (sparkdlc$needsLobbySpawn(tag)) {
            tag.putString("SpawnDimension", dimension);
            BlockPos spawnBlock = BlockPos.ofFloored(position);
            tag.putInt("SpawnX", spawnBlock.getX());
            tag.putInt("SpawnY", spawnBlock.getY());
            tag.putInt("SpawnZ", spawnBlock.getZ());
            tag.putFloat("SpawnAngle", yaw);
            tag.putBoolean("SpawnForced", true);
        }
        tag.remove("RootVehicle");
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

    /**
     * Vanilla writes the spawn tags only for a player who has a spawn point of their own. A player without
     * one, and a player whose spawn point lies inside a runtime copy, get the lobby; any other spawn point
     * is the player's and is saved untouched.
     * 原版只为拥有自己重生点的玩家写入重生点标签。没有重生点的玩家、以及重生点位于运行副本内的玩家落到大厅；
     * 其余重生点属于玩家本人，原样保存。
     */
    @Unique
    private static boolean sparkdlc$needsLobbySpawn(NbtCompound tag) {
        if (!tag.contains("SpawnX", NbtElement.NUMBER_TYPE)) return true;
        // Vanilla reads a missing or unparsable dimension as the overworld. / 原版把缺失或无法解析的维度当作主世界。
        Identifier spawnDimension = tag.contains("SpawnDimension", NbtElement.STRING_TYPE)
                ? Identifier.tryParse(tag.getString("SpawnDimension")) : null;
        return spawnDimension != null
                && NativeSlimeWorld.isRuntimeKey(RegistryKey.of(RegistryKeys.WORLD, spawnDimension));
    }
}
