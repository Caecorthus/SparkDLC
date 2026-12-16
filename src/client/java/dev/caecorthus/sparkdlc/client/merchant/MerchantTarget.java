package dev.caecorthus.sparkdlc.client.merchant;

import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.client.block.vending.VendingTarget;
import dev.caecorthus.sparkdlc.merchant.MerchantComponent;
import dev.caecorthus.sparkdlc.net.BuyFromMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.SaveMerchantC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The merchant with the network id {@code entityId}. Its shop is named after the mob's custom name, if it has one.
 * 网络 id 为 {@code entityId} 的商人。生物有自定义名称时，商店以它命名。
 */
record MerchantTarget(int entityId) implements VendingTarget {
    private static final String KEY = "screen.sparkdlc.merchant.";

    @Nullable
    private Entity merchant(MinecraftClient client) {
        Entity entity = client.world == null ? null : client.world.getEntityById(entityId);
        return MerchantComponent.isMerchant(entity) && entity.isAlive() ? entity : null;
    }

    @Override
    public Text shopTitle(MinecraftClient client) {
        Entity merchant = merchant(client);
        return merchant != null && merchant.hasCustomName() ? merchant.getCustomName() : Text.translatable(KEY + "title");
    }

    @Override
    public Text editorTitle() {
        return Text.translatable(KEY + "editor.title");
    }

    @Override
    public Text tooFar() {
        return Text.translatable(KEY + "editor.too_far");
    }

    @Override
    public boolean stands(MinecraftClient client) {
        return merchant(client) != null;
    }

    @Override
    public boolean inReach(MinecraftClient client) {
        Entity merchant = merchant(client);
        return merchant != null && client.player != null && client.player.canInteractWithEntity(merchant, REACH_SLACK);
    }

    @Override
    @Nullable
    public List<VendingOffer> liveGoods(MinecraftClient client) {
        return null;
    }

    @Override
    public void sendPurchase(int slot, VendingOffer expected) {
        ClientPlayNetworking.send(new BuyFromMerchantC2SPacket(entityId, slot, expected));
    }

    @Override
    public void sendPage(int start, int total, List<VendingOffer> page) {
        ClientPlayNetworking.send(new SaveMerchantC2SPacket(entityId, start, total, page));
    }
}
