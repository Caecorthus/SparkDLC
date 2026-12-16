package dev.caecorthus.sparkdlc.client.health.spectator;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitPainter;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;
import dev.caecorthus.sparkdlc.client.health.HealthReading;
import dev.caecorthus.sparkdlc.client.health.vitality.VitalityHudPainter;
import dev.caecorthus.sparkdlc.client.health.ward.WardHudPainter;
import dev.caecorthus.sparkdlc.client.health.ward.WardHudRules;
import dev.caecorthus.sparkdlc.client.voice.VoiceGroupHudArea;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The spectator health HUD (owner 2026-12-03, "在 health Mode 已出局的旁观者允许查看存活玩家的 HP"): what a spectator of
 * a running round sees of the living players' body health, drawn from what the server syncs to spectators
 * ({@code health.BodyHealthSpectators}: every living player's {@link BodyHealthComponent} and fractures; the bleeding is
 * synced to everyone). Two panels in the mod's Harpy Express look ({@link InventoryCardPaint}), placed where a
 * spectator's screen is empty ({@link SpectatorHealthRules}):
 * <ul>
 * <li>the focus card (top-left): the face and name of the player in focus ({@link SpectatorHealthFocus}), the whole
 * pool as a bar with its numbers, their skin portrait washed by damage with the bleeding and fracture marks
 * ({@link BodyPortraitPainter}), and each part's health in a body-shaped grid beside it, each with a thin bar; it
 * slides in from the left edge and back out;</li>
 * <li>the roster (right edge): every living participant by name, with their face, a blood drop while any part bleeds,
 * a bar of the whole pool and its number; the player in focus is highlighted. A participant this client does not
 * track (too far away, so their health is not synced here) is listed with a dash.</li>
 * </ul>
 * Both panels also show the tracked player's ward as a talisman and a separate point count. A player whose life is
 * one number ({@link HealthReading#vitality}) has no parts: the card ends under its header with a second bar for the
 * shield, and the roster row has the shield as a thin bar on top of the HP's.
 * Both step around Simple Voice Chat's group heads ({@link VoiceGroupHudArea}): Wathe puts every dead player into the
 * spectators' voice group, whose column of heads sits at the top-left by default. With the server's health mode off
 * the HUD shows only while some living participant this client tracks is on the pool anyway (a coverage rule,
 * {@code health.BodyPoolCoverage}), and then lists and focuses only those players.
 * Drawn by the main-HUD TAIL layer {@code RoleHudDispatcher.renderSpectatorHealth}, so hidden with F1 like the rest of
 * the main HUD; every gate of its own is {@link #active}. Display only: it predicts nothing.
 * 旁观者血量 HUD（所有者 2026-12-03，“在 health Mode 已出局的旁观者允许查看存活玩家的 HP”）：进行中对局的旁观者所看到的存活玩家
 * 部位血量，绘制的是服务端同步给旁观者的内容（{@code health.BodyHealthSpectators}：每名存活玩家的 {@link BodyHealthComponent}
 * 与骨折；出血同步给所有人）。两个面板采用本模组的哈比特快外观（{@link InventoryCardPaint}），放在旁观者屏幕上空着的位置
 * （{@link SpectatorHealthRules}）：
 * <ul>
 * <li>焦点卡（左上角）：焦点玩家（{@link SpectatorHealthFocus}）的头像与名字、整个血量池的血量条与数值、按受损程度着色并带有出血与
 * 骨折标记的皮肤正面像（{@link BodyPortraitPainter}），以及旁边按身体形状排列、各带一根细条的各部位血量；从左边缘滑入、再滑出；</li>
 * <li>存活名单（右侧边缘）：按名字列出每名存活参与者，带头像、任一部位出血时的血滴、整个血量池的条及其数值；焦点玩家高亮。本客户端
 * 未追踪的参与者（距离过远，其血量不会同步到这里）以短横线列出。</li>
 * </ul>
 * 两处均以纸符及独立点数显示已追踪玩家的灵障。生命是单一数值的玩家（{@link HealthReading#vitality}）没有部位：其卡片只有标题，
 * 并在下方多一根护盾条；名单行则在血量条上方多一根细的护盾条。
 * 两者都会避开 Simple Voice Chat 的群组头像（{@link VoiceGroupHudArea}）：Wathe 把每名死亡玩家放入旁观者语音群组，其头像列默认位于
 * 左上角。服务器的血量模式关闭时，只有本客户端追踪的某名存活参与者仍处于血量池上（覆盖规则，{@code health.BodyPoolCoverage}）时
 * 才显示，并且只列出、只聚焦这些玩家。
 * 由主 HUD TAIL 层 {@code RoleHudDispatcher.renderSpectatorHealth} 绘制，因此与主 HUD 其余部分一样在 F1 时隐藏；自身的全部门槛
 * 在 {@link #active} 中。仅用于展示：不做任何预测。
 */
public final class SpectatorHealthHud {
    private static final String ALIVE_KEY = "hud.sparkdlc.spectator_health.alive";
    private static final String MORE_KEY = "hud.sparkdlc.spectator_health.more";
    /** A participant whose health this client does not know. / 本客户端不知道其血量的参与者。 */
    private static final String UNKNOWN = "-";
    /** Wash over the focused roster row. / 名单中焦点行的底色。 */
    private static final int FOCUS_ROW = 0x2EFFBF49;
    /** Blood drop drawn on a bleeding player's roster row. / 出血玩家名单行上的血滴。 */
    private static final int DROP = 0xFFE0303A;
    private static final int DROP_WIDTH = 3;
    private static boolean registered;

    private SpectatorHealthHud() {
    }

    /**
     * Registers the focus tick and its reset on disconnect and join (from {@code SparkDLCClient}).
     * 注册焦点刻处理及其在断开连接与加入时的重置（由 {@code SparkDLCClient} 调用）。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> SpectatorHealthFocus.tick(client, active(client)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SpectatorHealthFocus.reset());
        // Also on JOIN: a proxy backend switch re-joins without a disconnect. / JOIN 时同样重置：代理切换后端时不会断线而是重新加入。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> SpectatorHealthFocus.reset());
    }

    /**
     * Every gate of the HUD ({@link SpectatorHealthRules#shows}); each value is read only once the cheaper ones before
     * it hold, the world-wide mode flag before any round state. Health mode counts as on when the world-wide flag is,
     * or when a living participant this client tracks is on the pool by a coverage rule ({@link #anyCovered}).
     * HUD 的全部门槛（{@link SpectatorHealthRules#shows}）；每个值只在其前面开销更小的值成立后才读取，先读全局模式开关，再读回合
     * 状态。全局开关开启，或本客户端追踪的某名存活参与者因覆盖规则处于血量池上（{@link #anyCovered}）时，视为血量模式开启。
     */
    static boolean active(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            return false;
        }
        boolean hudHidden = client.options.hudHidden;
        boolean confirmed = !hudHidden && SparkDlcServerConnection.isConfirmedServer();
        boolean healthMode = confirmed && (HealthModeComponent.isEnabled(client.world) || anyCovered(client.world));
        boolean trainHudActive = healthMode && WatheClient.trainComponent != null
                && WatheClient.trainComponent.hasHud();
        boolean watching = trainHudActive && BodyHealthSpectators.watches(client.player);
        return SpectatorHealthRules.shows(confirmed, healthMode, hudHidden, trainHudActive, watching);
    }

    /**
     * Whether a living participant this client tracks is on the pool by a coverage rule
     * ({@link SpectatorHealthFocus#isLivingParticipant}, which with the flag off admits only those).
     * 本客户端追踪的某名存活参与者是否因覆盖规则处于血量池上（{@link SpectatorHealthFocus#isLivingParticipant}，开关关闭时只接纳
     * 这些玩家）。
     */
    private static boolean anyCovered(ClientWorld world) {
        for (PlayerEntity player : world.getPlayers()) {
            if (SpectatorHealthFocus.isLivingParticipant(player)) {
                return true;
            }
        }
        return false;
    }

    /** Draws both panels (main-HUD TAIL). / 绘制两个面板（主 HUD TAIL）。 */
    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!active(client)) {
            return;
        }
        TextRenderer font = client.textRenderer;
        float tickDelta = client.getRenderTickCounter().getTickDelta(false);
        PlayerEntity shown = SpectatorHealthFocus.shown(client.world);
        if (shown != null) {
            renderCard(context, font, shown, SpectatorHealthFocus.slideIn(tickDelta));
        }
        renderRoster(context, font, client);
    }

    // ---- focus card ----

    private static void renderCard(DrawContext context, TextRenderer font, PlayerEntity player, float slideIn) {
        if (slideIn <= 0.0F) {
            return;
        }
        HealthReading life = HealthReading.of(player);
        BodyHealthComponent health = BodyHealthComponent.KEY.get(player);
        int labelWidth = 0;
        int valueWidth = 0;
        for (BodyPart part : BodyPart.values()) {
            labelWidth = Math.max(labelWidth, font.getWidth(Text.translatable(SpectatorHealthRules.gridLabelKey(part))));
            // The widest of the base and this player's own maximum: a scaled pool has three digits, and a round may
            // set a part's base above its own (team fight: chest 180).
            // 取基础上限与该玩家自身上限中较宽者：缩放后的血量池有三位数，对局也可能把部位的基础上限设得高于其自身数值
            // （团队战：胸部 180）。
            valueWidth = Math.max(valueWidth,
                    font.getWidth(String.valueOf(Math.max(part.maxHealth(), health.maxHealth(part)))));
        }
        int inset = ExpressUi.INSET;
        int portraitWidth = BodyPortraitRules.WIDTH * SpectatorHealthRules.PORTRAIT_SCALE;
        int portraitHeight = BodyPortraitRules.HEIGHT * SpectatorHealthRules.PORTRAIT_SCALE;
        WardHudRules.Frame ward = WardHudPainter.frame(player);
        int headerHeight = SpectatorHealthRules.CARD_FACE_WELL + (life.vitality() ? SpectatorHealthRules.ROSTER_ROW : 0)
                + (ward.visible() ? SpectatorHealthRules.ROSTER_ROW : 0);
        int bodyTop = 6 + headerHeight + 8;
        int height = life.vitality() ? 6 + headerHeight + 6 : bodyTop + portraitHeight + inset;
        int screenWidth = context.getScaledWindowWidth();
        SpectatorHealthRules.Obstacle obstacle = voiceGroupHud(context);

        // With labels when they fit left of Wathe's timer; otherwise numbers only, as wide as the room left.
        // 标签放得下（在 Wathe 计时的左侧）时带标签；否则只有数字，宽度取剩余空间。
        int cellWidth = labelWidth + 4 + valueWidth;
        int width = cardWidth(inset, portraitWidth, cellWidth);
        SpectatorHealthRules.Point rest = SpectatorHealthRules.cardOrigin(width, height, obstacle);
        boolean labels = SpectatorHealthRules.cardLabelsFit(screenWidth, rest.x(), width);
        if (!labels) {
            int room = SpectatorHealthRules.cardRightLimit(screenWidth) - rest.x()
                    - cardWidth(inset, portraitWidth, 0);
            cellWidth = Math.max(valueWidth, room / SpectatorHealthRules.GRID_COLUMNS);
            width = cardWidth(inset, portraitWidth, cellWidth);
            rest = SpectatorHealthRules.cardOrigin(width, height, obstacle);
        }

        int x = Math.round(rest.x() - (rest.x() + width + 4) * (1.0F - slideIn));
        int y = rest.y();

        InventoryCardPaint.panel(context, x, y, width, height);

        // Header: face, name, the whole pool. / 标题：头像、名字、整个血量池。
        int wellX = x + 6;
        int wellY = y + 6;
        ExpressUi.wideWell(context, wellX, wellY);
        PlayerSkinDrawer.draw(context, skinOf(player), wellX + 2, wellY + 2, SpectatorHealthRules.CARD_FACE);
        int textX = wellX + SpectatorHealthRules.CARD_FACE_WELL + 5;
        int right = x + width - inset;
        String name = InventoryCardPaint.ellipsize(font, player.getGameProfile().getName(), right - textX);
        context.drawText(font, name, textX, wellY + 1, InventoryCardPaint.TEXT_HI, true);

        int rowY = wellY + 11;
        amount(context, font, textX, right, rowY, life.hp(), life.maxHp(), textColor(life.hp(), life.maxHp()),
                healthColor(life.hp(), life.maxHp()));
        if (life.vitality()) {
            rowY += SpectatorHealthRules.ROSTER_ROW;
            context.drawText(font, VitalityHudPainter.SHIELD_NAME, wellX, rowY, InventoryCardPaint.MUTED, false);
            amount(context, font, Math.max(textX, wellX + font.getWidth(VitalityHudPainter.SHIELD_NAME) + 5), right,
                    rowY, life.shield(), life.maxShield(),
                    life.shield() > 0 ? VitalityHudPainter.SHIELD_TEXT : InventoryCardPaint.FAINT,
                    VitalityHudPainter.SHIELD_FILL);
        }
        if (ward.visible()) {
            int badgeX = right - WardHudPainter.badgeWidth(font, ward);
            rowY += SpectatorHealthRules.ROSTER_ROW;
            if (wellX + font.getWidth(WardHudPainter.NAME) + 2 <= badgeX) {
                context.drawText(font, WardHudPainter.NAME, wellX, rowY, InventoryCardPaint.MUTED, false);
            }
            WardHudPainter.drawBadge(context, font, ward, badgeX, rowY);
        }

        if (life.vitality()) {
            return;
        }
        ExpressUi.rule(context, x + inset, right, y + bodyTop - 5);

        // Body: the portrait, then the grid. / 身体：正面像，然后是网格。
        int portraitX = x + inset;
        int portraitY = y + bodyTop;
        BodyPortraitPainter.paint(context, portraitX, portraitY, SpectatorHealthRules.PORTRAIT_SCALE,
                BodyPortraitPainter.Portrait.of(player, true));
        int gridX = portraitX + portraitWidth + 8;
        int gridY = portraitY + (portraitHeight - SpectatorHealthRules.GRID_ROWS * SpectatorHealthRules.GRID_ROW_PITCH) / 2;
        for (BodyPart part : BodyPart.values()) {
            SpectatorHealthRules.GridCell cell = SpectatorHealthRules.gridCell(part);
            int cellX = gridX + cell.column() * (cellWidth + SpectatorHealthRules.GRID_GAP);
            int cellY = gridY + cell.row() * SpectatorHealthRules.GRID_ROW_PITCH;
            int partHealth = health.health(part);
            int partMax = health.maxHealth(part);
            if (labels) {
                context.drawText(font, Text.translatable(SpectatorHealthRules.gridLabelKey(part)), cellX, cellY,
                        InventoryCardPaint.MUTED, false);
            }
            String value = String.valueOf(partHealth);
            context.drawText(font, value, cellX + cellWidth - font.getWidth(value), cellY,
                    textColor(partHealth, partMax), true);
            bar(context, cellX, cellY + 9, cellWidth, 2, partHealth, partMax, healthColor(partHealth, partMax), false);
        }
    }

    /**
     * {@code current/max} ending at {@code right}, and a bar from {@code left} to it when there is room for one.
     * 右端对齐 {@code right} 的 {@code 当前/上限}，以及放得下时从 {@code left} 到数字之间的条。
     */
    private static void amount(DrawContext context, TextRenderer font, int left, int right, int y, int current, int max,
                               int textColor, int barColor) {
        String currentText = String.valueOf(current);
        String maxText = "/" + max;
        int numbersX = right - font.getWidth(currentText) - font.getWidth(maxText);
        context.drawText(font, currentText, numbersX, y, textColor, true);
        context.drawText(font, maxText, numbersX + font.getWidth(currentText), y, InventoryCardPaint.MUTED, true);
        int barRight = numbersX - 4;
        if (barRight - left >= 12) {
            bar(context, left, y + 2, barRight - left, 4, current, max, barColor, true);
        }
    }

    /** The card's width for a grid cell width. / 给定网格单元宽度时卡片的宽度。 */
    private static int cardWidth(int inset, int portraitWidth, int cellWidth) {
        int gridWidth = SpectatorHealthRules.GRID_COLUMNS * cellWidth
                + (SpectatorHealthRules.GRID_COLUMNS - 1) * SpectatorHealthRules.GRID_GAP;
        return inset + portraitWidth + 8 + gridWidth + inset;
    }

    // ---- roster ----

    private static void renderRoster(DrawContext context, TextRenderer font, MinecraftClient client) {
        ClientWorld world = client.world;
        List<Row> rows = rows(client, world, font);
        if (rows.isEmpty()) {
            return;
        }
        int inset = ExpressUi.INSET;
        // Three digits, or more for a pool scaled past 999. / 三位数；缩放后超过 999 的血量池更宽。
        int widestTotal = 0;
        int widestWard = 0;
        for (Row row : rows) {
            if (row.player() != null) {
                widestTotal = Math.max(widestTotal, HealthReading.of(row.player()).maxHp());
            }
            widestWard = Math.max(widestWard, row.wardWidth());
        }
        int valueWidth = Math.max(font.getWidth("000"), font.getWidth(String.valueOf(widestTotal)));
        int fixedWidth = inset + 8 + 4 + 4 + DROP_WIDTH + 3 + 4 + valueWidth + inset;
        int screenWidth = context.getScaledWindowWidth();
        int room = SpectatorHealthRules.rosterWidthLimit(screenWidth) - fixedWidth
                - SpectatorHealthRules.ROSTER_NAME_MIN_WIDTH;
        int columnWidth = Math.max(SpectatorHealthRules.ROSTER_BAR_WIDTH, Math.min(widestWard, room));
        int nameWidth = SpectatorHealthRules.rosterNameWidth(screenWidth, fixedWidth + columnWidth);
        int width = fixedWidth + columnWidth + nameWidth;
        int screenHeight = context.getScaledWindowHeight();
        int fit = SpectatorHealthRules.rosterFit(screenHeight, ExpressUi.CONTENT_TOP, ExpressUi.CONTENT_BOTTOM);
        // Wrap only a badge that would crowd the name or crosshair. The footer still counts people, not lines.
        // 只有挤占名字或准星的纸符才换行；末行仍显示省略的人数。
        int playerLines = 0;
        for (Row row : rows) {
            playerLines += row.lines(columnWidth);
        }
        int lineLimit = SpectatorHealthRules.rosterPlayerRows(playerLines, fit);
        int playerRows = rows.size();
        while (playerRows > 1 && playerLines > lineLimit) {
            playerRows--;
            playerLines -= rows.get(playerRows).lines(columnWidth);
        }
        int drawnLines = playerLines + (playerRows < rows.size() ? 1 : 0);
        int height = ExpressUi.CONTENT_TOP + drawnLines * SpectatorHealthRules.ROSTER_ROW + ExpressUi.CONTENT_BOTTOM - 1;
        SpectatorHealthRules.Point origin = SpectatorHealthRules.rosterOrigin(
                screenWidth - SpectatorHealthRules.ROSTER_MARGIN - width,
                SpectatorHealthRules.rosterTop(screenHeight, height), width, height, voiceGroupHud(context));
        int x = origin.x();
        int y = origin.y();

        ExpressUi.panel(context, font, x, y, width, height, Text.translatable(ALIVE_KEY).getString(),
                Text.literal(String.valueOf(rows.size())));
        UUID focused = SpectatorHealthFocus.focused();
        int right = x + width - inset;
        int nextY = y + ExpressUi.CONTENT_TOP;
        for (int i = 0; i < playerRows; i++) {
            Row row = rows.get(i);
            int rowY = nextY;
            int rowHeight = row.lines(columnWidth) * SpectatorHealthRules.ROSTER_ROW;
            nextY += rowHeight;
            boolean isFocus = row.uuid().equals(focused);
            if (isFocus) {
                InventoryCardPaint.batch(context, () -> {
                    context.fill(x + 3, rowY - 1, x + width - 3, rowY + rowHeight - 1, FOCUS_ROW);
                    context.fill(x + 3, rowY - 1, x + 4, rowY + rowHeight - 1,
                            InventoryCardPaint.POLISHED);
                });
            }
            int faceX = x + inset;
            PlayerSkinDrawer.draw(context, row.skin(), faceX, rowY, 8);
            int nameX = faceX + 8 + 4;
            int nameColor = row.player() == null ? InventoryCardPaint.FAINT
                    : isFocus ? InventoryCardPaint.TEXT_HI : InventoryCardPaint.TEXT;
            context.drawText(font, InventoryCardPaint.ellipsize(font, row.name(), nameWidth),
                    nameX, rowY, nameColor, true);
            int valueRight = right;
            int columnRight = valueRight - valueWidth - 4;
            int barX = columnRight - SpectatorHealthRules.ROSTER_BAR_WIDTH;
            int dropX = columnRight - columnWidth - 3 - DROP_WIDTH;
            if (row.player() == null) {
                context.drawText(font, UNKNOWN, valueRight - font.getWidth(UNKNOWN), rowY, InventoryCardPaint.FAINT,
                        false);
                bar(context, barX, rowY + 2, SpectatorHealthRules.ROSTER_BAR_WIDTH, 3, 0, 1,
                        InventoryCardPaint.WELL, false);
                continue;
            }
            HealthReading life = HealthReading.of(row.player());
            int total = life.hp();
            int totalMax = life.maxHp();
            int healthColor = healthColor(total, totalMax);
            if (BodyConditions.bleedingTier(row.player()) > 0) {
                InventoryCardPaint.bitmap(context, dropX, rowY + 1, DROP, ".#.", ".#.", "###", "###", ".#.");
            }
            if (row.wardWidth() > 0 && row.wardWidth() <= columnWidth) {
                WardHudPainter.drawBadge(context, font, row.ward(), columnRight - row.wardWidth(), rowY);
                bar(context, valueRight - valueWidth, rowY + 9, valueWidth, 1, total, totalMax, healthColor, false);
            } else {
                if (life.vitality()) {
                    bar(context, barX, rowY, SpectatorHealthRules.ROSTER_BAR_WIDTH, 2, life.shield(), life.maxShield(),
                            VitalityHudPainter.SHIELD_FILL, false);
                }
                bar(context, barX, rowY + (life.vitality() ? 3 : 2), SpectatorHealthRules.ROSTER_BAR_WIDTH, 3, total,
                        totalMax, healthColor, false);
                if (row.wardWidth() > columnWidth) {
                    WardHudPainter.drawBadge(context, font, row.ward(), nameX, rowY + SpectatorHealthRules.ROSTER_ROW);
                }
            }
            String value = String.valueOf(total);
            context.drawText(font, value, valueRight - font.getWidth(value), rowY, textColor(total, totalMax), true);
        }
        if (playerRows < rows.size()) {
            Text more = Text.translatable(MORE_KEY, rows.size() - playerRows);
            context.drawText(font, more, x + inset, nextY, InventoryCardPaint.MUTED, false);
        }
    }

    /** One roster row: the player when this client tracks them. / 名单的一行：本客户端追踪该玩家时含玩家实体。 */
    private record Row(UUID uuid, String name, SkinTextures skin, @Nullable PlayerEntity player,
                       WardHudRules.@Nullable Frame ward, int wardWidth) {
        int lines(int columnWidth) {
            return wardWidth > columnWidth ? 2 : 1;
        }
    }

    /**
     * Every living participant of the round by Wathe's list ({@code getAllAlivePlayers}, synced to every client), but
     * the local player, sorted by name; a participant with no tab-list entry (gone) is left out. With the world-wide
     * health mode off only the tracked participants a coverage rule puts on the pool are listed.
     * 按 Wathe 的名单（{@code getAllAlivePlayers}，同步给所有客户端）列出本局除本地玩家外的每名存活参与者，按名字排序；没有玩家列表
     * 条目（已离开）的参与者不列出。全局血量模式关闭时，只列出被覆盖规则放上血量池、且本客户端追踪的参与者。
     */
    private static List<Row> rows(MinecraftClient client, ClientWorld world, TextRenderer font) {
        ClientPlayNetworkHandler network = client.getNetworkHandler();
        if (network == null) {
            return List.of();
        }
        List<Row> rows = new ArrayList<>();
        boolean healthMode = HealthModeComponent.isEnabled(world);
        for (UUID uuid : GameWorldComponent.KEY.get(world).getAllAlivePlayers()) {
            if (uuid.equals(client.player.getUuid())) {
                continue;
            }
            PlayerListEntry entry = network.getPlayerListEntry(uuid);
            if (entry == null) {
                continue;
            }
            // Wathe's own liveness only: a player feigning death sits in spectator mode but is alive and synced.
            // 只看 Wathe 自身的存活判定：假死的玩家处于旁观模式，但仍存活且会同步。
            PlayerEntity tracked = world.getPlayerByUuid(uuid);
            PlayerEntity player = tracked != null && GameFunctions.isPlayerPlayingAndAlive(tracked) ? tracked : null;
            if (!healthMode && (player == null || !BodyPoolCoverage.healthModeFor(player))) {
                continue;
            }
            WardHudRules.Frame ward = player == null ? null : WardHudPainter.frame(player);
            int wardWidth = ward == null ? 0 : WardHudPainter.badgeWidth(font, ward);
            rows.add(new Row(uuid, entry.getProfile().getName(), entry.getSkinTextures(), player, ward, wardWidth));
        }
        rows.sort((a, b) -> SpectatorHealthRules.ROSTER_ORDER.compare(a.name(), b.name()));
        return rows;
    }

    // ---- shared ----

    /**
     * Simple Voice Chat's group heads ({@link VoiceGroupHudArea}), which every dead player's client may draw, as an
     * obstacle both panels step around; null when there are none.
     * Simple Voice Chat 的群组头像（{@link VoiceGroupHudArea}），每名死亡玩家的客户端都可能绘制，作为两个面板都要避开的障碍；没有时为
     * null。
     */
    private static SpectatorHealthRules.@Nullable Obstacle voiceGroupHud(DrawContext context) {
        VoiceGroupHudArea.Area area = VoiceGroupHudArea.area(context.getScaledWindowWidth(),
                context.getScaledWindowHeight());
        return area == null ? null
                : new SpectatorHealthRules.Obstacle(area.x(), area.y(), area.width(), area.height());
    }

    private static SkinTextures skinOf(PlayerEntity player) {
        return player instanceof AbstractClientPlayerEntity client ? client.getSkinTextures()
                : DefaultSkinHelper.getSkinTextures(player.getUuid());
    }

    /**
     * Colour of a health number on the dark panel: the HUD figure's green-to-red hue, {@code FAINT} at zero (the
     * figure's black would vanish). / 深色面板上血量数字的颜色：HUD 示意图的绿到红色相，归零时为 FAINT（示意图的黑色会看不见）。
     */
    private static int textColor(int current, int max) {
        return current <= 0 ? InventoryCardPaint.FAINT : BodyHealthHudRules.frameColor(current, max);
    }

    /** The fill of a health bar: the HUD figure's hue. / 血量条的填充色：HUD 示意图的色相。 */
    private static int healthColor(int current, int max) {
        return BodyHealthHudRules.frameColor(Math.max(1, current), max);
    }

    /**
     * A sunken bar: the well colour, the fill in {@code color}, and on a {@code fancy} bar a highlight on top, a
     * shade at the bottom and a notch every tenth. / 下沉的条：凹槽底色、{@code color} 色的填充；{@code fancy} 条另有顶部高光、底部
     * 阴影与每十分之一一道刻痕。
     */
    private static void bar(DrawContext context, int x, int y, int width, int height, int current, int max,
                            int color, boolean fancy) {
        int fill = SpectatorHealthRules.barFill(current, max, width);
        InventoryCardPaint.batch(context, () -> {
            context.fill(x - 1, y - 1, x + width + 1, y + height + 1, InventoryCardPaint.EDGE);
            context.fill(x, y, x + width, y + height, InventoryCardPaint.WELL);
            if (fill > 0) {
                context.fill(x, y, x + fill, y + height, color);
                if (fancy && height >= 3) {
                    context.fill(x, y, x + fill, y + 1, InventoryCardPaint.mix(color, 0xFFFFFFFF, 0.35));
                    context.fill(x, y + height - 1, x + fill, y + height, InventoryCardPaint.mix(color, 0xFF000000, 0.35));
                }
            }
            if (fancy) {
                for (int notch = 1; notch < 10; notch++) {
                    int notchX = x + Math.round(width * notch / 10.0F);
                    context.fill(notchX, y, notchX + 1, y + height, 0x55000000);
                }
            }
        });
    }
}
