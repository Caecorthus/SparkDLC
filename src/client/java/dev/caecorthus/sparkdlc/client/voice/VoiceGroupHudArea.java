package dev.caecorthus.sparkdlc.client.voice;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.OptionalModProbe;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Simple Voice Chat's status icon (avoided by the effect row) and group HUD (the column of group members' heads).
 * The heads are avoided by the spectator health HUD and the in-round top-left corner (body health
 * figure, mood flag, task list), which a living player in a voice group, such as a team's voice, would otherwise see
 * under the heads. Wathe puts every dead player into the spectators' voice group, so a spectator with Simple Voice Chat
 * always has that column, by default at (4, 4) going down, one 10-unit icon per member on an 11-unit pitch at the
 * icon scale (2.0 by default); its corner, orientation and scale are the player's own voice chat settings. Simple Voice
 * Chat is a real optional mod and its client settings have no API, so they are read by reflection
 * ({@code VoicechatClient.CLIENT_CONFIG}, {@code GroupChatManager.getGroupMembers}); without the mod there is no area,
 * and if the read fails the default column is assumed, the whole screen tall. Client render thread only.
 * 效果行避开 Simple Voice Chat 的状态图标；旁观者血量 HUD 与对局左上角（身体健康示意图、心情旗帜、任务清单）避开群组头像列。
 * 处于语音群组（例如团队语音）中的存活玩家原本会看到这些内容被头像压住。Wathe 把每名死亡
 * 玩家放入旁观者语音群组，因此装有 Simple Voice Chat 的旁观者总有这一列，默认从 (4, 4) 向下排列，每名成员一个 10 单位的图标、
 * 间距 11 单位，再乘以图标缩放（默认 2.0）；其角落、方向与缩放是玩家自己的语音设置。Simple Voice Chat 是真正的可选模组，其客户端设置没有 API，因此通过
 * 反射读取（{@code VoicechatClient.CLIENT_CONFIG}、{@code GroupChatManager.getGroupMembers}）；未安装该模组时没有区域；读取失败时
 * 假定为默认的那一列，高度为整个屏幕。仅限客户端渲染线程。
 */
public final class VoiceGroupHudArea {
    private static final String MOD_ID = "voicechat";
    /** SVC 2.6 RenderEvents.renderIcon, before scaling. / SVC 2.6 的状态图标缩放前边长。 */
    private static final int STATUS_ICON = 16;
    private static final int DEFAULT_STATUS_INSET = 16;
    /** Icon side and pitch, in icon units (scaled by the icon scale). / 图标边长与间距（图标单位，乘以图标缩放）。 */
    private static final int ICON = 10, PITCH = 11;
    private static final int DEFAULT_POS = 4;
    private static final double DEFAULT_SCALE = 2.0;

    private static final boolean OBSERVE_STATUS_ICON = canObserveStatusIcon();
    private static boolean statusIconDrawn;
    private static boolean resolved;
    private static @Nullable Field configField;
    private static @Nullable Method entryGet;
    private static @Nullable Method members;
    /** The setting fields of the config class, by name. / 设置类的各设置字段，按名字。 */
    private static final Map<String, Field> SETTINGS = new HashMap<>();

    private VoiceGroupHudArea() {
    }

    /** A screen rectangle in GUI pixels. / GUI 像素中的屏幕矩形。 */
    public record Area(int x, int y, int width, int height) {
        /** A column (taller than wide) rather than a row. / 是一列（高大于宽）而不是一行。 */
        public boolean upright() {
            return height >= width;
        }
    }

    private static boolean canObserveStatusIcon() {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
            return false;
        }
        String descriptor = "(" + DrawContext.class.descriptorString() + Identifier.class.descriptorString() + ")V";
        String missing = OptionalModProbe.firstMissing(VoiceGroupHudArea.class.getClassLoader(), List.of(
                OptionalModProbe.Need.method("de.maxhenkel.voicechat.voice.client.RenderEvents", "renderIcon", descriptor)));
        if (missing != null) {
            SparkDLC.LOGGER.warn("Simple Voice Chat is missing {}; microphone avoidance is off.", missing);
        }
        return missing == null;
    }

    /** Called only after SVC draws a status icon. / 仅在 SVC 画出状态图标后调用。 */
    public static void markStatusIcon() {
        statusIconDrawn = OBSERVE_STATUS_ICON;
    }

    /** Consume before any early return in the effect layer. / 在效果层提前返回前取走本帧标记。 */
    public static @Nullable Area takeStatusIcon(int screenWidth, int screenHeight) {
        if (!statusIconDrawn) {
            return null;
        }
        statusIconDrawn = false;
        try {
            resolve();
            Object config = configField == null ? null : configField.get(null);
            if (config != null && entryGet != null) {
                int posX = ((Number) setting(config, "hudIconPosX")).intValue();
                int posY = ((Number) setting(config, "hudIconPosY")).intValue();
                float scale = ((Number) setting(config, "hudIconScale")).floatValue();
                int size = (int) Math.ceil(STATUS_ICON * scale);
                return anchored(screenWidth, screenHeight, posX, posY, size, size);
            }
        } catch (ReflectiveOperationException | ClassCastException failure) {
            // Unknown SVC settings: reserve its default slot. / SVC 设置不可读时按默认位置留空。
        }
        return anchored(screenWidth, screenHeight, DEFAULT_STATUS_INSET, -DEFAULT_STATUS_INSET, STATUS_ICON, STATUS_ICON);
    }

    private static boolean iconsHidden(Object config) throws ReflectiveOperationException {
        return (Boolean) setting(config, "hideIcons") || !(Boolean) setting(config, "showHudIcons");
    }

    /**
     * The group HUD's rectangle on a screen of {@code screenWidth} x {@code screenHeight}, or null when Simple Voice
     * Chat is absent, its HUD icons or its group HUD are off (the switches its own HUD render checks), or it draws no
     * member.
     * 在 {@code screenWidth} x {@code screenHeight} 的屏幕上群组 HUD 的矩形；未安装 Simple Voice Chat、其 HUD 图标或群组 HUD 关闭
     * （即其自身 HUD 绘制所检查的开关）或没有绘制任何成员时为 null。
     */
    public static @Nullable Area area(int screenWidth, int screenHeight) {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
            return null;
        }
        try {
            resolve();
            // Read each time: Simple Voice Chat fills it in its own client initializer. / 每次读取：由其客户端初始化填入。
            Object config = configField == null ? null : configField.get(null);
            if (config == null || entryGet == null || members == null) {
                return fallback(screenHeight);
            }
            if (iconsHidden(config) || !(Boolean) setting(config, "showGroupHud")) {
                return null;
            }
            boolean own = (Boolean) setting(config, "showOwnGroupIcon");
            int count = ((List<?>) members.invoke(null, own)).size();
            if (count == 0) {
                return null;
            }
            int posX = ((Number) setting(config, "groupPlayerIconPosX")).intValue();
            int posY = ((Number) setting(config, "groupPlayerIconPosY")).intValue();
            double scale = ((Number) setting(config, "groupHudIconScale")).doubleValue();
            boolean vertical = "VERTICAL".equals(((Enum<?>) setting(config, "groupPlayerIconOrientation")).name());
            return area(screenWidth, screenHeight, posX, posY, scale, vertical, count);
        } catch (Throwable failure) {
            return fallback(screenHeight);
        }
    }

    /**
     * Pure form: the rectangle Simple Voice Chat 2.6 draws {@code count} icons in, anchored at the left / top edge for a
     * non-negative position and at the right / bottom edge for a negative one, growing away from that edge.
     * 纯函数形式：Simple Voice Chat 2.6 绘制 {@code count} 个图标所占的矩形；位置非负时锚定在左/上边缘，为负时锚定在右/下边缘，并向
     * 远离该边缘的方向延伸。
     */
    public static Area area(int screenWidth, int screenHeight, int posX, int posY, double scale, boolean vertical,
                            int count) {
        int icon = (int) Math.ceil(ICON * scale);
        int run = (int) Math.ceil((PITCH * count - 1) * scale);
        return anchored(screenWidth, screenHeight, posX, posY, vertical ? icon : run, vertical ? run : icon);
    }

    private static Area anchored(int screenWidth, int screenHeight, int posX, int posY, int width, int height) {
        int x = posX >= 0 ? posX : screenWidth + posX - width;
        int y = posY >= 0 ? posY : screenHeight + posY - height;
        return new Area(x, y, width, height);
    }

    /** The default column, the whole screen tall. / 默认的那一列，高度为整个屏幕。 */
    private static Area fallback(int screenHeight) {
        return new Area(DEFAULT_POS, DEFAULT_POS, (int) Math.ceil(ICON * DEFAULT_SCALE), screenHeight);
    }

    private static Object setting(Object config, String name) throws ReflectiveOperationException {
        Field field = SETTINGS.get(name);
        if (field == null) {
            field = config.getClass().getField(name);
            SETTINGS.put(name, field);
        }
        return entryGet.invoke(field.get(config));
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            configField = Class.forName("de.maxhenkel.voicechat.VoicechatClient").getField("CLIENT_CONFIG");
            entryGet = Class.forName("de.maxhenkel.voicechat.configbuilder.entry.ConfigEntry").getMethod("get");
            members = Class.forName("de.maxhenkel.voicechat.voice.client.GroupChatManager")
                    .getMethod("getGroupMembers", boolean.class);
        } catch (Throwable failure) {
            configField = null;
        }
    }
}
