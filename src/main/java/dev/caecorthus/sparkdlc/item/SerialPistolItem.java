package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.net.SerialPistolShootC2SPayload;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerHitGeometry;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialKillerConstants;
import dev.doctor4t.wathe.item.RevolverItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import java.lang.reflect.Method;

/**
 * 连环杀手的疯魔手枪。继承 Wathe 左轮以复用第三人称枪械姿势和枪械模型，
 * 但开火包通过反射发送，保证 main 源集不硬依赖 Fabric client networking。
 *
 * <p>Whoever holds a pistol fires it (owner 2026-11-30: use never reads the role); the server re-validates the shot
 * in {@code SerialPistolShotService}.</p>
 * <p>谁持有手枪谁就能开火（负责人 2026-11-30：使用从不读取身份）；服务端在 {@code SerialPistolShotService} 中复核。</p>
 */
public final class SerialPistolItem extends RevolverItem {
    public SerialPistolItem(Settings settings) {
        super(settings);
    }

    /** The main pistol fires only from the main hand, the left pistol only from the off hand. / 主手枪只在主手、左持枪只在副手开火。 */
    public static boolean isPistolForHand(ItemStack stack, Hand hand) {
        return hand == Hand.MAIN_HAND
                ? stack.isOf(SparkDlcItems.serialPistol())
                : hand == Hand.OFF_HAND && stack.isOf(SparkDlcItems.serialLeftPistol());
    }

    /** Either serial pistol, regardless of slot. / 任一把连环手枪（不论所在槽位）。 */
    public static boolean isSerialPistol(ItemStack stack) {
        return stack.getItem() instanceof SerialPistolItem;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            // Same target pick as the revolver (Wathe's 30-block getGunTarget, sleeping players on beds included), so
            // client hooks on getGunTarget apply alike (the active-Wraith pass-through and the nearer Magician
            // puppet); the Seeker device step, which SeekerGunTargetMixin wraps inside RevolverItem#use, is added by
            // calling SparkRoleApi.preferNearerGunWorldTarget. The server re-validates everything.
            // 与左轮相同的选靶（Wathe 30 格 getGunTarget，包括床上睡觉的玩家），getGunTarget 上的客户端钩子同样生效（激活冤魂
            // 穿透与更近的魔术师皮套）；SeekerGunTargetMixin 包装在 RevolverItem#use 内的搜寻者设备一步由
            // SparkRoleApi.preferNearerGunWorldTarget 补上。服务端会全部复核。
            // A Partygoer strictly nearer than that pick takes the shot (the server re-validates and kills it).
            // 严格比该选择更近的派对客改为中枪（服务端复核并将其击杀）。
            HitResult aim = PartygoerHitGeometry.preferNearer(user,
                    SparkRoleApi.preferNearerGunWorldTarget(user, RevolverItem.getGunTarget(user),
                            SerialKillerConstants.PISTOL_RANGE_BLOCKS),
                    SerialKillerConstants.PISTOL_RANGE_BLOCKS);
            int targetId = RevolverItem.resolveTargetFromHitResult(world, aim);
            sendShootPacket(new SerialPistolShootC2SPayload(targetId, hand));
            user.setPitch(user.getPitch() - 4.0F);
            // Wathe 的粒子类只在客户端分支加载；调用方式与左轮一致。
            RevolverItem.spawnHandParticle();
        }
        return TypedActionResult.consume(stack);
    }

    /**
     * Crosshair helper: the player Wathe's revolver ray would hit, or null. {@code partygoersLoaded} false skips the
     * Partygoer step, which can only find nothing then.
     * 准心用：Wathe 左轮射线会命中的玩家，或 null。{@code partygoersLoaded} 为 false 时跳过派对客一步，那时它只会一无所获。
     */
    public static EntityHitResult findTarget(PlayerEntity user, boolean partygoersLoaded) {
        HitResult result = RevolverItem.getGunTarget(user);
        if (partygoersLoaded) {
            result = PartygoerHitGeometry.preferNearer(user, result, SerialKillerConstants.PISTOL_RANGE_BLOCKS);
        }
        return result instanceof EntityHitResult entityHitResult ? entityHitResult : null;
    }

    private static void sendShootPacket(SerialPistolShootC2SPayload payload) {
        try {
            Class<?> networking = Class.forName("net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking");
            Method send = networking.getMethod("send", net.minecraft.network.packet.CustomPayload.class);
            send.invoke(null, payload);
        } catch (ReflectiveOperationException ignored) {
            // Dedicated server /未加载 client 源集时不应因网络类缺失而崩溃。
        }
    }
}
