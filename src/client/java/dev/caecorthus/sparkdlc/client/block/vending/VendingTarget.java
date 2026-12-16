package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Whose shop a {@link VendingShopScreen} or {@link VendingEditorScreen} shows: a vending machine
 * ({@link VendingMachineTarget}) or a merchant ({@code client.merchant.MerchantTarget}). Two equal targets are the
 * same shop.
 * {@link VendingShopScreen} 或 {@link VendingEditorScreen} 显示的是谁的商店：售货机（{@link VendingMachineTarget}）或商人
 * （{@code client.merchant.MerchantTarget}）。两个相等的目标就是同一家商店。
 */
public interface VendingTarget {
    /** Extra reach past the interaction range, the server's own slack. / 交互距离之外的额外距离，与服务端的余量相同。 */
    double REACH_SLACK = 1.0;

    Text shopTitle(MinecraftClient client);

    Text editorTitle();

    /** The editor's line while the player is out of reach. / 玩家够不到时编辑界面显示的提示。 */
    Text tooFar();

    /** The machine or the merchant is still there. / 售货机或商人仍在。 */
    boolean stands(MinecraftClient client);

    /** Within the reach the server checks a purchase or a save against. / 处于服务端校验购买或保存时使用的距离之内。 */
    boolean inReach(MinecraftClient client);

    /** The goods as the client's world knows them, or null when only a view packet tells. / 客户端世界所知的货品；只有视图数据包才会告知时为 null。 */
    @Nullable
    List<VendingOffer> liveGoods(MinecraftClient client);

    void sendPurchase(int slot, VendingOffer expected);

    void sendPage(int start, int total, List<VendingOffer> page);

    /**
     * The shop stays open only while its target stands, in reach of a living player who is not a spectator: a Wathe
     * kill switches the game mode instead of a vanilla death, so {@code isAlive()} alone would leave the shop over the
     * spectator view. The editor does not ask this (a creative operator; {@code VendingEditorScreen#tick}).
     * 只有商店的目标仍在、且存活的非旁观玩家在距离之内时，商店才保持打开：Wathe 的击杀是切换游戏模式而不是原版死亡，只看
     * {@code isAlive()} 会让商店留在旁观视角之上。编辑界面不询问这里（创造模式管理员；{@code VendingEditorScreen#tick}）。
     */
    default boolean isUsable(MinecraftClient client) {
        return client.player != null && client.player.isAlive() && !client.player.isSpectator()
                && stands(client) && inReach(client);
    }
}
