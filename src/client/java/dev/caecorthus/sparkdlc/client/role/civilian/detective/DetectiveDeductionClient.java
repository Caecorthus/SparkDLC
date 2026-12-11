package dev.caecorthus.sparkdlc.client.role.civilian.detective;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.civilian.knight.KnightDuelPlayerButton;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveDeductionPackets;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class DetectiveDeductionClient {
    private static Set<UUID> marks = Set.of();

    private DetectiveDeductionClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DetectiveDeductionPackets.Menu.ID, (packet, ctx) ->
                ctx.client().setScreen(new DeductionScreen(packet)));
        ClientPlayNetworking.registerGlobalReceiver(DetectiveDeductionPackets.Marks.ID, (packet, ctx) ->
                marks = Set.copyOf(packet.targets()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> marks = Set.of());
        HudRenderCallback.EVENT.register((context, ticks) -> drawHint(context));
        // The magnifier's case readout is an equipment row of the bottom-right HUD portal (above every skill line).
        // 放大镜的命案读数是右下角 HUD 接口装备区中的一行（位于所有技能行之上）。
        CornerHudStack.register(SparkDLC.id("detective_magnifier"), CornerHudStack.Zone.EQUIPMENT, 10,
                DetectiveMagnifierHudRenderer::render);
        GetInstinctHighlight.EVENT.register(target -> {
            var viewer = MinecraftClient.getInstance().player;
            return viewer != null && DetectiveCombat.isDetective(viewer) && marks.contains(target.getUuid())
                    && viewer.canSee(target)
                    ? GetInstinctHighlight.HighlightResult.always(0xE45B86,
                        GetInstinctHighlight.HighlightResult.PRIORITY_DEFAULT + 10) : null;
        });
    }

    private static void drawHint(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        var player = client.player;
        if (!SparkDlcServerConnection.isConfirmedServer() || player == null || player.isSpectator()
                || client.currentScreen != null || client.options.hudHidden
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !player.getMainHandStack().isEmpty() || !DetectiveCombat.isDetective(player)
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        Text hint = Text.translatable("hud.sparkdlc.detective.deduction", client.options.useKey.getBoundKeyLocalizedText());
        var renderer = client.textRenderer;
        // NoellesRoles' DetectiveHudMixin always draws the detective's own line (cooldown / target tip) flush in the
        // bottom-right corner (x = w - textWidth, y = h - fontHeight), so the hint takes the row right above it, on
        // the same right edge; lifted above the hotbar (Fiend Dash layout) when it would reach it.
        // NoellesRoles 的 DetectiveHudMixin 总在右下角贴边绘制侦探自己的那行（冷却 / 目标提示，x = 宽 - 文字宽，
        // y = 高 - 字高），因此本提示占用其正上方一行，与之右缘对齐；会伸入快捷栏时（魔人疾驰布局）抬升到其上方。
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int textWidth = renderer.getWidth(hint);
        int x = Math.max(0, width - textWidth);
        int y = FiendDashHudRules.overlapsHotbar(width, x)
                ? height - FiendDashHudRules.LIFTED_BOTTOM_OFFSET - renderer.fontHeight
                : height - renderer.fontHeight - FiendDashHudRules.ROW_GAP - renderer.fontHeight;
        context.drawTextWithShadow(renderer, hint, x, y, 0xFFE45B86);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    private static final class DeductionScreen extends Screen {
        private static final int CELL = KnightDuelPlayerButton.SIZE + 6;
        private final UUID token;
        private final List<Candidate> candidates;
        private int page;
        private Candidate selected;

        private record Candidate(UUID id, String name) {}

        private DeductionScreen(DetectiveDeductionPackets.Menu packet) {
            super(Text.translatable("screen.sparkdlc.detective.deduction"));
            token = packet.token();
            candidates = packet.names().getKeys().stream()
                    .map(key -> new Candidate(UUID.fromString(key), packet.names().getString(key)))
                    .sorted(Comparator.comparing(Candidate::name, String.CASE_INSENSITIVE_ORDER)).toList();
        }

        @Override
        protected void init() {
            int columns = Math.clamp((width - 16) / CELL, 1, 6);
            int rows = Math.max(1, (height - 82) / CELL);
            int pageSize = columns * rows;
            int maxPage = Math.max(0, (candidates.size() - 1) / pageSize);
            page = Math.clamp(page, 0, maxPage);
            int first = page * pageSize;
            int count = Math.min(pageSize, candidates.size() - first);
            int gridWidth = Math.min(columns, count) * CELL - 6;
            int left = (width - gridWidth) / 2;
            for (int index = 0; index < count; index++) {
                Candidate candidate = candidates.get(first + index);
                var avatar = new KnightDuelPlayerButton(left + index % columns * CELL,
                        30 + index / columns * CELL, candidate.id(), candidate.name(), button -> {
                    selected = candidate;
                    clearAndInit();
                });
                avatar.setSelected(candidate.equals(selected));
                addDrawableChild(avatar);
            }
            int confirmWidth = Math.min(180, width - 16);
            int x = (width - confirmWidth) / 2;
            if (maxPage > 0) {
                addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> { page--; clearAndInit(); })
                        .dimensions(x, height - 48, 30, 20).build()).active = page > 0;
                addDrawableChild(ButtonWidget.builder(Text.literal(">"), button -> { page++; clearAndInit(); })
                        .dimensions(x + confirmWidth - 30, height - 48, 30, 20).build()).active = page < maxPage;
            }
            addDrawableChild(ButtonWidget.builder(Text.translatable("screen.sparkdlc.detective.confirm"), button -> {
                if (selected != null) {
                    ClientPlayNetworking.send(new DetectiveDeductionPackets.Submit(token, selected.id()));
                    close();
                }
            }).dimensions(x, height - 24, confirmWidth, 20).build()).active = selected != null;
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        }

        @Override public boolean shouldPause() { return false; }
    }
}
