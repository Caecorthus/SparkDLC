package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerDeviceKind;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerLifecycleService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCarEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCooldowns;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceSounds;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server actions of the scanning gadgets (owner 2026-12-16): setting a recon scanner on a block, throwing a detection
 * device, mounting one on a Search Car, and one being broken. They share the gate of the car and the cameras
 * ({@code SeekerTargeting.canUseDevice}), which reads no role: whoever holds the item uses it.
 * 探测道具的服务端行为（所有者 2026-12-16）：把侦查器放在方块上、投出探测装置、把它装到搜寻小车上，以及被打坏。它们与小车、
 * 摄像头共用同一道门槛（{@code SeekerTargeting.canUseDevice}），不读取职业：谁持有谁能用。
 */
public final class SeekerScanService {
    private static final String DEVICE_BLOCKED = "message.sparkdlc.seeker.device.blocked";
    private static final String CAR_OCCUPIED = "message.sparkdlc.seeker.scanner.car_occupied";

    private SeekerScanService() {
    }

    /** Sets a recon scanner on the clicked face; the item stays and cools down for 30 s. / 把侦查器放在所点的面上；物品保留并冷却 30 秒。 */
    static boolean place(ServerPlayerEntity holder, ItemUsageContext context) {
        if (!mayUse(holder, context.getStack())) {
            return false;
        }
        ServerWorld world = holder.getServerWorld();
        SeekerScannerEntity scanner = SeekerScannerEntity.placed(world, holder, context.getHitPos(),
                context.getSide());
        // The clicked point is the client's word: the scanner's middle must be open to the holder, so it is never set
        // inside a block. / 点击位置由客户端提供：侦查器的中心必须对持有者可见，因此绝不会被放进方块内部。
        if (!SeekerDamageRules.segmentClear(world, holder.getEyePos(), scanner.getBoundingBox().getCenter(), holder)) {
            holder.sendMessage(Text.translatable(DEVICE_BLOCKED), true);
            return false;
        }
        if (!world.spawnEntity(scanner)) {
            return false;
        }
        world.playSound(null, scanner.getX(), scanner.getY(), scanner.getZ(), SoundEvents.BLOCK_METAL_PLACE,
                SoundCategory.NEUTRAL, 0.8F, 1.2F);
        SeekerCooldowns.writeReconScannerFloorExact(holder, SeekerRules.RECON_SCANNER_USE_COOLDOWN_TICKS);
        recordUse(holder, SeekerRules.RECON_SCANNER_ID, SeekerRules.REPLAY_PLACE_ACTION);
        return true;
    }

    static boolean throwDevice(ServerPlayerEntity holder, ItemStack stack) {
        if (!mayUse(holder, stack)) {
            return false;
        }
        ServerWorld world = holder.getServerWorld();
        if (!world.spawnEntity(SeekerScannerEntity.thrown(world, holder))) {
            return false;
        }
        world.playSound(null, holder.getX(), holder.getY(), holder.getZ(), SoundEvents.ENTITY_SNOWBALL_THROW,
                SoundCategory.NEUTRAL, 0.5F, 0.8F);
        stack.decrementUnlessCreative(1, holder);
        recordUse(holder, SeekerRules.DETECTION_DEVICE_ID, SeekerRules.REPLAY_PLACE_ACTION);
        return true;
    }

    /**
     * Sneak + right-click on a Search Car, whoever owns it: the device scans for its holder and moves with the car. A
     * car carries one at a time; it goes when the car does.
     * 潜行右键搜寻小车，不论小车属于谁：装置为其持有者探测，并随小车移动。一辆小车同时只能装一个；小车消失时它也随之消失。
     */
    public static boolean mount(ServerPlayerEntity holder, SeekerCarEntity car, ItemStack stack) {
        if (!mayUse(holder, stack) || !SeekerDamageRules.hasLineOfSight(car.getWorld(), holder.getEyePos(),
                car.getBoundingBox(), holder)) {
            return false;
        }
        if (car.hasScanner()) {
            holder.sendMessage(Text.translatable(CAR_OCCUPIED), true);
            return false;
        }
        car.mountScanner(new SeekerScanRun(SeekerScanner.DETECTOR, holder.getUuid()));
        car.getWorld().playSound(null, car.getX(), car.getY(), car.getZ(), SoundEvents.BLOCK_METAL_PLACE,
                SoundCategory.NEUTRAL, 0.7F, 1.5F);
        stack.decrementUnlessCreative(1, holder);
        recordUse(holder, SeekerRules.DETECTION_DEVICE_ID, SeekerRules.REPLAY_MOUNT_ACTION);
        return true;
    }

    /** A broken gadget: sound, replay, the breaker marked and suspected like a car's, and word to the player who set it. / 道具被打坏：音效、回放，像打坏小车一样标记并列为嫌疑人，并告知放置者。 */
    static void onBroken(SeekerScannerEntity scanner, SeekerBreakSource source, @Nullable ServerPlayerEntity breaker) {
        SeekerDeviceKind kind = scanner.kind();
        ServerPlayerEntity owner = SeekerDeviceService.findOwner(scanner);
        SeekerDeviceSounds.playBreak(scanner);
        scanner.discard();
        if (owner != null) {
            tellBroken(owner, kind, source, breaker);
        }
    }

    /**
     * A broken car takes the mounted device with it. When somebody other than the car's owner mounted it, they get the
     * same mark and word as for a device broken on a block (owner 2026-12-16: every break marks the breaker).
     * 小车被打坏时，车载装置随之损坏。若安装者不是小车的拥有者，他会得到与方块上的装置被打坏时相同的标记与通知（所有者
     * 2026-12-16：每次打坏都标记损坏者）。
     */
    public static void onCarBroken(SeekerCarEntity car, ServerPlayerEntity carOwner, SeekerBreakSource source,
                                   @Nullable ServerPlayerEntity breaker) {
        ServerPlayerEntity mounter = SeekerScanRun.workingOwner(carOwner.getServerWorld(), car.scannerOwnerUuid());
        if (mounter != null && mounter != carOwner) {
            tellBroken(mounter, SeekerDeviceKind.DETECTION_DEVICE, source, breaker);
        }
    }

    private static void tellBroken(ServerPlayerEntity owner, SeekerDeviceKind kind, SeekerBreakSource source,
                                   @Nullable ServerPlayerEntity breaker) {
        SeekerDeviceService.recordBreak(owner, kind, source, breaker);
        owner.sendMessage(Text.translatable("message.sparkdlc.seeker." + kind.id() + ".broken"), false);
    }

    private static boolean mayUse(ServerPlayerEntity holder, ItemStack stack) {
        SeekerLifecycleService.bindToCurrentMatch(holder);
        if (holder.getItemCooldownManager().isCoolingDown(stack.getItem())
                || !SeekerTargeting.canUseDevice(holder, stack)) {
            holder.sendMessage(Text.translatable(DEVICE_BLOCKED), true);
            return false;
        }
        return true;
    }

    private static void recordUse(ServerPlayerEntity holder, Identifier item, String action) {
        NbtCompound extra = new NbtCompound();
        extra.putString(SeekerRules.REPLAY_ACTION_KEY, action);
        GameRecordManager.recordItemUse(holder, item, null, extra);
    }
}
