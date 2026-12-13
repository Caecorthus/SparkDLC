package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterAccess;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterService;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;
import java.util.UUID;

/**
 * The Pathogen's Virus on a platter (owner 2026-12-12), next to Wathe's own poisoner and never in it. The server keeps
 * who laced the platter and in which match (saved; a Virus of another match is dropped when read); the client NBT
 * carries only a "laced" bit, drawn by the Toxicologist's client alone, the way Wathe sends its own poisoner to every
 * client and lets {@code CanSeePoison} decide who sees it.
 * 病原体放进餐盘的病毒（所有者 2026-12-12），与 Wathe 自己的下毒者并列而不写入其中。服务端保存放病毒的玩家与对局（随存档保存；
 * 读取时丢弃其他对局的病毒）；客户端 NBT 只带一位“已放病毒”标记，只有毒理学家的客户端会把它画出来，与 Wathe 把自己的下毒者
 * 发给所有客户端、由 {@code CanSeePoison} 决定谁能看到的做法相同。
 */
@Mixin(BeveragePlateBlockEntity.class)
public abstract class BeveragePlateBlockEntityVirusMixin implements VirusPlatterAccess {
    @Unique
    private static final String STATE_KEY = "sparkdlc:virus";
    @Unique
    private static final String LACED_KEY = "sparkdlc:virus_laced";
    @Unique
    private static final String LACER_KEY = "Lacer";
    @Unique
    private static final String MATCH_KEY = "Match";

    @Unique
    private @Nullable UUID sparkdlc$virusLacer;
    @Unique
    private @Nullable UUID sparkdlc$virusMatch;
    @Unique
    private boolean sparkdlc$clientVirusLaced;

    @Override
    public boolean sparkdlc$isVirusLaced() {
        return sparkdlc$virusLacer != null || sparkdlc$clientVirusLaced;
    }

    @Override
    public boolean sparkdlc$laceVirus(UUID lacerUuid, UUID matchUuid) {
        if (sparkdlc$virusLacer != null && !Objects.equals(sparkdlc$virusMatch, matchUuid)) {
            sparkdlc$clearVirus();
        }
        if (sparkdlc$isVirusLaced()) {
            return false;
        }
        sparkdlc$virusLacer = lacerUuid;
        sparkdlc$virusMatch = matchUuid;
        sparkdlc$clientVirusLaced = true;
        VirusPlatterService.track(this);
        sparkdlc$syncVisibleState();
        return true;
    }

    @Override
    public @Nullable UUID sparkdlc$takeVirus(@Nullable UUID matchUuid) {
        if (sparkdlc$virusLacer == null) {
            return null;
        }
        UUID lacer = matchUuid != null && matchUuid.equals(sparkdlc$virusMatch) ? sparkdlc$virusLacer : null;
        sparkdlc$clearVirus();
        return lacer;
    }

    @Override
    public void sparkdlc$clearVirus() {
        VirusPlatterService.untrack(this);
        if (!sparkdlc$isVirusLaced()) {
            return;
        }
        sparkdlc$virusLacer = null;
        sparkdlc$virusMatch = null;
        sparkdlc$clientVirusLaced = false;
        sparkdlc$syncVisibleState();
    }

    @Inject(method = "writeNbt", at = @At("TAIL"))
    private void sparkdlc$writeVirus(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup, CallbackInfo ci) {
        nbt.remove(STATE_KEY);
        if (sparkdlc$virusLacer != null && sparkdlc$virusMatch != null) {
            NbtCompound state = new NbtCompound();
            state.putUuid(LACER_KEY, sparkdlc$virusLacer);
            state.putUuid(MATCH_KEY, sparkdlc$virusMatch);
            nbt.put(STATE_KEY, state);
        }
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void sparkdlc$readVirus(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup, CallbackInfo ci) {
        UUID lacer = null;
        UUID match = null;
        if (nbt.contains(STATE_KEY, NbtElement.COMPOUND_TYPE)) {
            NbtCompound state = nbt.getCompound(STATE_KEY);
            if (state.containsUuid(LACER_KEY) && state.containsUuid(MATCH_KEY)) {
                lacer = state.getUuid(LACER_KEY);
                match = state.getUuid(MATCH_KEY);
            }
        }
        // A Virus saved in another match is dropped. / 其他对局保存的病毒被丢弃。
        boolean stale = lacer != null && !match.equals(VirusPlatterService.activeMatchId());
        sparkdlc$virusLacer = stale ? null : lacer;
        sparkdlc$virusMatch = stale ? null : match;
        // Server NBT never holds the bit; the client NBT holds only the bit. / 服务端 NBT 从不带标记位；客户端 NBT 只带标记位。
        sparkdlc$clientVirusLaced = sparkdlc$virusLacer != null || nbt.getBoolean(LACED_KEY);
        if (stale) {
            ((BlockEntity) (Object) this).markDirty();
        }
        if (sparkdlc$virusLacer != null) {
            VirusPlatterService.track(this);
        } else {
            VirusPlatterService.untrack(this);
        }
    }

    /*
     * Wathe builds both the initial chunk data and the update packet from this method, and every client tracking the
     * chunk gets it: the lacer and the match never leave the server, only the bit does.
     * Wathe 的初始区块数据与更新包都由此方法生成，并会发给所有追踪该区块的客户端：放病毒的玩家与对局绝不离开服务端，只发标记位。
     */
    @Inject(method = "toInitialChunkDataNbt", at = @At("RETURN"))
    private void sparkdlc$sendOnlyTheVirusBit(
            RegistryWrapper.WrapperLookup registryLookup,
            CallbackInfoReturnable<NbtCompound> cir
    ) {
        NbtCompound nbt = cir.getReturnValue();
        if (nbt == null) {
            return;
        }
        nbt.remove(STATE_KEY);
        if (sparkdlc$isVirusLaced()) {
            nbt.putBoolean(LACED_KEY, true);
        } else {
            nbt.remove(LACED_KEY);
        }
    }

    @Unique
    private void sparkdlc$syncVisibleState() {
        BlockEntity plate = (BlockEntity) (Object) this;
        plate.markDirty();
        World world = plate.getWorld();
        if (world != null && !world.isClient) {
            world.updateListeners(plate.getPos(), plate.getCachedState(), plate.getCachedState(), 3);
        }
    }
}
