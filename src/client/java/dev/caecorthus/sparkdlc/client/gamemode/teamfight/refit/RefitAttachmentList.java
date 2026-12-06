package dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit;

import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.RefitInstallC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The attachment list of TACZ's refit screen while the gun in hand is the preview gun of a team fight refit (owner
 * 2026-12-05: a loadout gun is refitted in TACZ's own refit screen, whose top-right list shows every available
 * attachment). TACZ fills that column from the attachment items in the player's inventory; for a preview gun
 * {@link #replace} fills it instead with everything the server's catalog offers that gun in the selected slot
 * ({@code GunCatalog.attachmentsFor}, explosive ammunition mods already left out), in catalog order and whether
 * installed or not, so the list does not shift when one is picked. Same place, same widgets, same paging as TACZ's
 * list ({@code GunRefitScreen.addInventoryAttachmentButtons}: the column at {@code width - 30}, from {@code y = 50},
 * 8 slots a page).
 *
 * <p>A click sends {@link RefitInstallC2SPayload}; the server installs the attachment on the preview gun and answers
 * with TACZ's own refresh message, which rebuilds the screen and this list with it. Taking an attachment off is
 * TACZ's own unload button. For any other gun {@link #replace} answers false before it reads anything else, and
 * TACZ's screen is exactly what it is without the mod. Called by {@code TaczGunRefitScreenMixin}; client thread.</p>
 *
 * 手持团队战改装预览枪时 TACZ 改枪界面的配件列表（所有者 2026-12-05：配装枪械在 TACZ 自己的改枪界面中改装，其右上角列表显示全部
 * 可用配件）。TACZ 用玩家物品栏里的配件物品填充这一列；对预览枪，{@link #replace} 改为列出服务端目录为这把枪在当前选中槽位提供的
 * 全部配件（{@code GunCatalog.attachmentsFor}，爆炸弹药改装已被剔除），按目录顺序，无论是否已安装，因此选中某个配件后列表不会
 * 移位。位置、控件与翻页都与 TACZ 的列表相同（{@code GunRefitScreen.addInventoryAttachmentButtons}：位于 {@code width - 30}
 * 的一列，自 {@code y = 50} 起，每页 8 格）。
 *
 * <p>点击会发送 {@link RefitInstallC2SPayload}；服务端把配件装到预览枪上，并以 TACZ 自己的刷新消息作答，该消息会重建界面，这个
 * 列表也随之重建。卸下配件用的是 TACZ 自己的卸载按钮。对其他任何枪，{@link #replace} 在读取别的内容之前就回答 false，TACZ 的界面
 * 与没有本模组时完全一致。由 {@code TaczGunRefitScreenMixin} 调用；客户端线程。</p>
 */
public final class RefitAttachmentList {
    // TACZ's own layout of the column. / TACZ 自己对这一列的布局。
    private static final int RIGHT_INSET = 30;
    private static final int START_Y = 50;
    private static final int SLOT_SIZE = 18;
    private static final int SLOTS_PER_PAGE = 8;
    private static final int PAGE_UP_RISE = 10;
    private static final int PAGE_DOWN_GAP = 2;

    // The page shown, and the gun and slot it belongs to: TACZ's own page index is not used for a preview gun.
    // 当前页，以及它所属的枪与槽位：对预览枪不使用 TACZ 自己的页码。
    private static int page;
    private static @Nullable Identifier pageGun;
    private static @Nullable GunSlot pageSlot;

    private RefitAttachmentList() {
    }

    /** One list entry. / 列表中的一项。 */
    private record Offer(Identifier id, ItemStack stack) {
    }

    /**
     * Builds the list for a preview gun in the local player's main hand and answers true: TACZ's own list must then
     * not be built. False for any other gun, and when a TACZ seam is missing (TACZ's list is then left alone).
     * {@code add} is the screen's {@code addDrawableChild}, {@code rebuild} its {@code init}.
     * 为本地玩家主手中的预览枪构建列表并回答 true：此时不得再构建 TACZ 自己的列表。对其他任何枪，以及 TACZ 接缝缺失时回答 false
     * （此时不动 TACZ 的列表）。{@code add} 是该界面的 {@code addDrawableChild}，{@code rebuild} 是它的 {@code init}。
     */
    public static boolean replace(int screenWidth, Consumer<ClickableWidget> add, Runnable rebuild) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return false;
        }
        ItemStack gun = player.getMainHandStack();
        if (!TaczGuns.isRefitPreview(gun) || !TaczRefitScreen.isAvailable()) {
            return false;
        }
        Identifier gunId = TaczGuns.gunIdOf(gun);
        GunSlot slot = TaczRefitScreen.selectedSlot();
        if (!Objects.equals(gunId, pageGun) || slot != pageSlot) {
            page = 0;
            pageGun = gunId;
            pageSlot = slot;
        }
        if (gunId == null || slot == null) {
            // The overview: TACZ lists nothing there either. / 总览视图：TACZ 在这里同样不列出任何配件。
            return true;
        }

        GunCatalog catalog = TeamFightRefitClient.catalog();
        GunCatalog.GunEntry entry = catalog.gun(gunId);
        List<Offer> offers = new ArrayList<>();
        if (entry != null) {
            for (GunCatalog.AttachmentEntry attachment : catalog.attachmentsFor(entry, slot)) {
                // Empty for an attachment this client's packs do not know. / 本客户端的枪包不认识该配件时为空。
                ItemStack stack = TaczGuns.attachmentStack(attachment.id());
                if (!stack.isEmpty()) {
                    offers.add(new Offer(attachment.id(), stack));
                }
            }
        }
        int lastPage = Math.max(0, (offers.size() - 1) / SLOTS_PER_PAGE);
        page = Math.max(0, Math.min(page, lastPage));

        // Everything is made before anything is added: if a seam fails halfway, TACZ's list is built untouched.
        // 先全部创建、再统一添加：中途若有接缝失败，TACZ 的列表会原样构建。
        List<ClickableWidget> widgets = new ArrayList<>();
        PlayerInventory inventory = player.getInventory();
        int x = screenWidth - RIGHT_INSET;
        int y = START_Y;
        int end = Math.min(offers.size(), (page + 1) * SLOTS_PER_PAGE);
        for (int index = page * SLOTS_PER_PAGE; index < end; index++) {
            Offer offer = offers.get(index);
            widgets.add(TaczRefitScreen.attachmentSlot(x, y, offer.stack(), inventory,
                    button -> install(slot, offer)));
            y += SLOT_SIZE;
        }
        if (page < lastPage) {
            widgets.add(TaczRefitScreen.turnPageButton(x, START_Y + SLOT_SIZE * SLOTS_PER_PAGE + PAGE_DOWN_GAP,
                    false, button -> turnPage(1, lastPage, rebuild)));
        }
        if (page > 0) {
            widgets.add(TaczRefitScreen.turnPageButton(x, START_Y - PAGE_UP_RISE, true,
                    button -> turnPage(-1, lastPage, rebuild)));
        }
        if (widgets.contains(null)) {
            return false;
        }
        widgets.forEach(add);
        return true;
    }

    /** Forgets the page; on disconnect. / 忘掉页码；断开连接时调用。 */
    static void reset() {
        page = 0;
        pageGun = null;
        pageSlot = null;
    }

    private static void turnPage(int step, int lastPage, Runnable rebuild) {
        int turned = page + step;
        if (turned >= 0 && turned <= lastPage) {
            page = turned;
            rebuild.run();
        }
    }

    private static void install(GunSlot slot, Offer offer) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !TaczGuns.isRefitPreview(player.getMainHandStack())
                || !ClientPlayNetworking.canSend(RefitInstallC2SPayload.ID)) {
            return;
        }
        TaczRefitScreen.playInstallSound(offer.stack(), player);
        ClientPlayNetworking.send(new RefitInstallC2SPayload(slot, offer.id()));
    }
}
