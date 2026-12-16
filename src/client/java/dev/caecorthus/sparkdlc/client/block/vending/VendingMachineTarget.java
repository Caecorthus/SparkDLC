package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlock;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlockEntity;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.net.BuyFromVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.SaveVendingMachineC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The vending machine whose lower half is at {@code lower}. / 下半部分位于 {@code lower} 的售货机。 */
record VendingMachineTarget(BlockPos lower) implements VendingTarget {
    @Override
    public Text shopTitle(MinecraftClient client) {
        return SparkDlcBlocks.vendingMachine().getName();
    }

    @Override
    public Text editorTitle() {
        return Text.translatable(VendingGui.KEY + "editor.title");
    }

    @Override
    public Text tooFar() {
        return Text.translatable(VendingGui.KEY + "editor.too_far");
    }

    @Override
    public boolean stands(MinecraftClient client) {
        if (client.world == null) {
            return false;
        }
        BlockState state = client.world.getBlockState(lower);
        return state.isOf(SparkDlcBlocks.vendingMachine())
                && state.get(VendingMachineBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /** Either half of the machine will do. / 售货机的任意一半均可。 */
    @Override
    public boolean inReach(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return player != null && (player.canInteractWithBlockAt(lower, REACH_SLACK)
                || player.canInteractWithBlockAt(lower.up(), REACH_SLACK));
    }

    @Override
    @Nullable
    public List<VendingOffer> liveGoods(MinecraftClient client) {
        return client.world != null && client.world.getBlockEntity(lower) instanceof VendingMachineBlockEntity machine
                ? machine.offers() : null;
    }

    @Override
    public void sendPurchase(int slot, VendingOffer expected) {
        ClientPlayNetworking.send(new BuyFromVendingMachineC2SPacket(lower, slot, expected));
    }

    @Override
    public void sendPage(int start, int total, List<VendingOffer> page) {
        ClientPlayNetworking.send(new SaveVendingMachineC2SPacket(lower, start, total, page));
    }
}
