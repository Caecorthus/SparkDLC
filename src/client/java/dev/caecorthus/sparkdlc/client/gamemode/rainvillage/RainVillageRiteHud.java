package dev.caecorthus.sparkdlc.client.gamemode.rainvillage;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.hud.WitchManaHudRenderer;
import dev.caecorthus.sparkdlc.client.navigation.TaskNavigationHud;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmFx;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent.RelicView;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent.State;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.List;

/**
 * The keepsake row of a Rain-Prayer Village round with objectives, for every member of either side, the dead who wait
 * to come back included (owner 2026-12-15): the round's keepsakes as icons and how many are offered. Dim: still with
 * its dead one; plain: carried; pulsing: lying on the ground; with a gold mark: offered. It stands at the top right
 * under Wathe's money and the mana, the one corner the mode leaves free, and gives way to the task compass and the
 * Sack Ghost's realm panel where the screen is too narrow for both ({@link RainVillageRiteLayout}). Reads the states
 * alone, which every client has.
 * 有目标的祈雨村对局中的信物行，双方成员都能看到，包括等待归来的死者（所有者 2026-12-15）：以图标列出本局的信物，以及已供奉的数量。
 * 暗淡：仍在亡魂手中；正常：有人携带；闪烁：掉在地上；带金色标记：已供上祭坛。它位于右上角 Wathe 金币与魔力的下方，即本模式唯一空出
 * 的角落；屏幕太窄时为任务罗盘与布袋鬼里世界面板让位（{@link RainVillageRiteLayout}）。只读取每个客户端都有的状态。
 */
final class RainVillageRiteHud {
    private static final Identifier OFFERED = SparkDLC.id("textures/gui/rain_village/offered.png");
    private static final int TEXTURE = 32;
    private static final int OFFERED_TEXTURE = 16;
    private static final float BOUND_SHADE = 0.45F;
    private static final float BOUND_ALPHA = 0.6F;
    private static final float FALLEN_MIN_ALPHA = 0.25F;
    private static final int COUNT_COLOR = 0xFFE8E0D2;
    private static final int ALL_OFFERED_COLOR = 0xFFFFD35A;

    // The count of the list it was made from; that list is replaced whenever a state changes.
    // 由该列表得出的计数；状态一变，该列表就会被整体替换。
    private static List<RelicView> counted = List.of();
    private static String count = "";

    private RainVillageRiteHud() {
    }

    static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden || client.currentScreen != null) {
            return;
        }
        RainVillageRiteComponent rite = RainVillageRiteComponent.KEY.get(client.world);
        if (!rite.hasObjectives() || !RainVillageRoundComponent.KEY.get(client.world).isMember(player)
                || !shownInRound(GameWorldComponent.KEY.get(client.world))) {
            return;
        }
        List<RelicView> relics = rite.relics();
        if (relics != counted) {
            counted = relics;
            count = offered(relics) + "/" + relics.size();
        }
        TextRenderer font = client.textRenderer;
        int width = context.getScaledWindowWidth();
        int countWidth = font.getWidth(count);
        int left = RainVillageRiteLayout.rowLeft(width, relics.size(), countWidth);
        int top = RainVillageRiteLayout.rowTop(WitchManaHudRenderer.columnBottom(font, player));
        top = RainVillageRiteLayout.under(top, left, TaskNavigationHud.reachBottom(),
                width / 2 + RainVillageRiteLayout.COMPASS_REACH);
        top = RainVillageRiteLayout.under(top, left, SackGhostRealmFx.panelBottom(), SackGhostRealmFx.panelRight(width));

        float pulse = RainVillageRiteLayout.pulse(Util.getMeasuringTimeMs());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int i = 0; i < relics.size(); i++) {
            drawRelic(context, relics.get(i), RainVillageRiteLayout.iconX(left, i), top, pulse);
        }
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        context.drawTextWithShadow(font, count, RainVillageRiteLayout.countX(width, countWidth),
                top + (RainVillageRiteLayout.ICON - font.fontHeight) / 2 + 1,
                rite.allOffered() ? ALL_OFFERED_COLOR : COUNT_COLOR);
    }

    /** Like the mod's other round HUD: not under Wathe's fades, and not where the map hides its HUD. / 与本模组其他对局 HUD 相同：Wathe 淡入淡出时、地图隐藏其 HUD 时不显示。 */
    private static boolean shownInRound(GameWorldComponent game) {
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && game.getFade() <= 0
                && WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
    }

    private static int offered(List<RelicView> relics) {
        int offered = 0;
        for (RelicView view : relics) {
            if (view.state() == State.OFFERED) {
                offered++;
            }
        }
        return offered;
    }

    private static void drawRelic(DrawContext context, RelicView view, int x, int y, float pulse) {
        float shade = view.state() == State.BOUND ? BOUND_SHADE : 1.0F;
        float alpha = switch (view.state()) {
            case BOUND -> BOUND_ALPHA;
            case FALLEN -> FALLEN_MIN_ALPHA + (1.0F - FALLEN_MIN_ALPHA) * pulse;
            case CARRIED, OFFERED -> 1.0F;
        };
        int size = RainVillageRiteLayout.ICON;
        context.setShaderColor(shade, shade, shade, alpha);
        context.drawTexture(view.relic().texture(), x, y, size, size, 0, 0, TEXTURE, TEXTURE, TEXTURE, TEXTURE);
        if (view.state() == State.OFFERED) {
            int mark = RainVillageRiteLayout.OFFERED_MARK;
            context.drawTexture(OFFERED, x + size - mark, y + size - mark, mark, mark, 0, 0,
                    OFFERED_TEXTURE, OFFERED_TEXTURE, OFFERED_TEXTURE, OFFERED_TEXTURE);
        }
    }
}
