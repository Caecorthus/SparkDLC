package dev.caecorthus.sparkdlc.client.role.civilian.xiake;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe;
import dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKePackets;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.item.RevolverItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class XiaKeClient {
    private XiaKeClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(XiaKePackets.Menu.ID, (menu, context) ->
                context.client().execute(() -> context.client().setScreen(new InquestScreen(menu))));
        ClientPlayNetworking.registerGlobalReceiver(XiaKePackets.GunFired.ID, (packet, context) -> {
            var player = context.player();
            if (player.getMainHandStack().isOf(SparkDlcItems.gunOfBenevolence())) {
                player.setPitch(player.getPitch() - 4.0F);
                RevolverItem.spawnHandParticle();
            }
        });
        HudRenderCallback.EVENT.register((context, tick) -> renderHint(context));
    }

    private static void renderHint(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        var player = client.player;
        if (!SparkDlcServerConnection.isConfirmedServer() || client.options.hudHidden
                || client.currentScreen != null || player == null || player.isSpectator()
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        var role = game.getRole(player);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !XiaKe.isRole(role)
                || !GameFunctions.isPlayerPlayingAndAlive(player)) return;
        Text hint = Text.translatable("hud.sparkdlc.xia_ke.inquest", SparkDLCClient.abilityKeyText());
        var renderer = client.textRenderer;
        // The shared bottom-right row (Fiend Dash layout): lifted above the hotbar when it would reach it.
        // 共享的右下角行（魔人疾驰布局）：会伸入快捷栏时抬升到其上方。
        int width = context.getScaledWindowWidth();
        int textWidth = renderer.getWidth(hint);
        int y = FiendDashHudRules.rowY(width, context.getScaledWindowHeight(), textWidth, renderer.fontHeight, false);
        context.drawTextWithShadow(renderer, hint, FiendDashHudRules.rowX(width, textWidth), y, role.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    public static void request() {
        if (ClientPlayNetworking.canSend(XiaKePackets.Request.ID)) ClientPlayNetworking.send(new XiaKePackets.Request());
    }

    private record Choice(String id, Text label) {}

    private static List<Choice> reasons(MinecraftClient client) {
        String language = client.getLanguageManager().getLanguage();
        var files = client.getResourceManager().findAllResources("lang", id ->
                id.getPath().equals("lang/en_us.json") || id.getPath().equals("lang/" + language + ".json"));
        String prefix = "death_reason.";
        var keys = new HashSet<String>();
        for (var resources : files.values()) {
            for (var resource : resources) {
                try (var reader = resource.getReader()) {
                    JsonElement json = JsonParser.parseReader(reader);
                    if (json.isJsonObject()) {
                        for (String key : json.getAsJsonObject().keySet()) {
                            if (key.startsWith(prefix)) keys.add(key);
                        }
                    }
                } catch (IOException | com.google.gson.JsonParseException error) {
                    SparkDLC.LOGGER.debug("Could not read death-reason language options", error);
                }
            }
        }
        var choices = new ArrayList<Choice>();
        for (String key : keys) {
            String raw = key.substring(prefix.length());
            int dot = raw.indexOf('.');
            if (dot <= 0) continue;
            var id = Identifier.tryParse(raw.substring(0, dot) + ":" + raw.substring(dot + 1));
            if (id == null) continue;
            // Public death notices hide the pistol. The inquest charges for an exact cause ID, so label it here only.
            // 公开死因隐藏了手枪种类。侠客按死因 ID 收费判定，只在猜测面板里区分两种枪击。
            String label = SaviorRules.PISTOL_DEATH_REASON.equals(id) ? "screen.sparkdlc.xia_ke.savior_shot" : key;
            choices.add(new Choice(id.toString(), Text.translatable(label)));
        }
        return sorted(choices);
    }

    private static List<Choice> sorted(List<Choice> choices) {
        return choices.stream().sorted(Comparator.comparing(choice -> choice.label().getString())).toList();
    }

    private static final class InquestScreen extends Screen {
        private static final int ROW_HEIGHT = 22;
        private final UUID token;
        private final List<List<Choice>> options;
        private final Choice[] selected = new Choice[3];
        private final List<Text> fields = List.of(Text.translatable("screen.sparkdlc.xia_ke.cause"),
                Text.translatable("screen.sparkdlc.xia_ke.suspect"), Text.translatable("screen.sparkdlc.xia_ke.role"));
        private final List<ButtonWidget> results = new ArrayList<>();
        private int field = -1;
        private int page;
        private ButtonWidget previous;
        private ButtonWidget next;
        private TextFieldWidget search;

        private InquestScreen(XiaKePackets.Menu menu) {
            super(Text.translatable("screen.sparkdlc.xia_ke"));
            token = menu.token();
            var suspects = new ArrayList<Choice>();
            for (NbtElement entry : menu.choices().getList("suspects", NbtElement.COMPOUND_TYPE)) {
                if (entry instanceof NbtCompound row && row.containsUuid("id")) {
                    suspects.add(new Choice(row.getUuid("id").toString(), Text.literal(row.getString("name"))));
                }
            }
            var roles = WatheRoles.ROLES.stream().filter(role -> role != WatheRoles.NO_ROLE).map(role ->
                    new Choice(role.identifier().toString(), Text.translatable("announcement.role." + role.identifier().getPath())))
                    .distinct().toList();
            options = List.of(reasons(MinecraftClient.getInstance()), sorted(suspects), sorted(roles));
        }

        @Override
        protected void init() {
            int left = width / 2 - 123;
            if (field < 0) {
                for (int row = 0; row < fields.size(); row++) {
                    int index = row;
                    Text label = selected[row] == null ? fields.get(row)
                            : fields.get(row).copy().append("  ").append(selected[row].label());
                    addDrawableChild(ButtonWidget.builder(label, button -> {
                        field = index;
                        page = 0;
                        clearAndInit();
                    }).dimensions(left, 30 + row * ROW_HEIGHT, 246, 20).build());
                }
                var confirm = addDrawableChild(ButtonWidget.builder(Text.translatable("screen.sparkdlc.xia_ke.confirm"),
                        button -> submit()).dimensions(left, 102, 246, 20).build());
                confirm.active = selected[0] != null && selected[1] != null && selected[2] != null;
                return;
            }
            search = addDrawableChild(new TextFieldWidget(textRenderer, left, 26, 246, 20,
                    Text.translatable("screen.sparkdlc.xia_ke.filter")));
            search.setPlaceholder(Text.translatable("screen.sparkdlc.xia_ke.filter"));
            setInitialFocus(search);
            results.clear();
            int rows = Math.max(1, (height - 80) / ROW_HEIGHT);
            for (int row = 0; row < rows; row++) {
                int index = row;
                results.add(addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
                    var matches = matches();
                    int choice = page * results.size() + index;
                    if (choice < matches.size()) {
                        selected[field] = matches.get(choice);
                        returnToForm();
                    }
                }).dimensions(left, 50 + row * ROW_HEIGHT, 246, 20).build()));
            }
            previous = addDrawableChild(ButtonWidget.builder(Text.literal("‹"), button -> { page--; showPage(); })
                    .dimensions(left, height - 26, 58, 20).build());
            next = addDrawableChild(ButtonWidget.builder(Text.literal("›"), button -> { page++; showPage(); })
                    .dimensions(left + 188, height - 26, 58, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), button -> returnToForm())
                    .dimensions(left + 62, height - 26, 122, 20).build());
            search.setChangedListener(value -> { page = 0; showPage(); });
            showPage();
        }

        private List<Choice> matches() {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            return options.get(field).stream().filter(choice ->
                    choice.label().getString().toLowerCase(Locale.ROOT).contains(query)
                            || choice.id().toLowerCase(Locale.ROOT).contains(query)).toList();
        }

        private void showPage() {
            var matches = matches();
            int first = page * results.size();
            for (int i = 0; i < results.size(); i++) {
                var button = results.get(i);
                button.visible = first + i < matches.size();
                if (button.visible) button.setMessage(matches.get(first + i).label());
            }
            previous.active = page > 0;
            next.active = first + results.size() < matches.size();
        }

        private void returnToForm() {
            field = -1;
            clearAndInit();
        }

        private void submit() {
            if (ClientPlayNetworking.canSend(XiaKePackets.Submit.ID)) {
                ClientPlayNetworking.send(new XiaKePackets.Submit(token, Identifier.of(selected[0].id()),
                        UUID.fromString(selected[1].id()), Identifier.of(selected[2].id())));
            }
            close();
        }

        @Override
        public void render(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(textRenderer, field < 0 ? getTitle() : fields.get(field), width / 2, 11, 0xFFFFFF);
        }

        @Override public boolean shouldPause() { return false; }
    }
}
