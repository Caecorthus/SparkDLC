package dev.caecorthus.sparkdlc.block.vending;

import dev.caecorthus.sparkdlc.net.BuyFromVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.SaveVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * The vending machine's payloads, registered from {@code net.SparkDlcPackets}: the shop / editor view, a purchase and
 * the editor's save. No listener, so the hub's order is untouched.
 * 售货机的数据包，由 {@code net.SparkDlcPackets} 调用注册：商店 / 编辑视图、购买与编辑保存。不注册监听器，因此不影响注册中心的顺序。
 */
public final class VendingMachinePackets {
    private VendingMachinePackets() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(VendingMachineViewS2CPacket.ID, VendingMachineViewS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BuyFromVendingMachineC2SPacket.ID, BuyFromVendingMachineC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveVendingMachineC2SPacket.ID, SaveVendingMachineC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BuyFromVendingMachineC2SPacket.ID,
                (payload, context) -> VendingMachineService.buy(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(SaveVendingMachineC2SPacket.ID,
                (payload, context) -> VendingMachineService.save(context.player(), payload));
    }
}
