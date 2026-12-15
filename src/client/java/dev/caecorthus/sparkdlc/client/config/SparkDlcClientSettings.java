package dev.caecorthus.sparkdlc.client.config;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.input.InstinctKeyController;
import dev.caecorthus.sparkdlc.client.settings.SettingsStore;
import dev.caecorthus.sparkdlc.client.sound.EventSoundVolumeController;
import dev.caecorthus.sparkdlc.config.BloodAppearance;
import dev.caecorthus.sparkdlc.config.ChargeIndicatorStyle;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.GuidebookDecor;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.GuidebookTextSize;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.GunFireButton;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.InstinctKeyMode;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.SmokeRendering;
import dev.caecorthus.sparkdlc.sound.EventSoundGroup;

/**
 * Client settings Adapter that keeps screen Modules shallow. Setters apply live and leave the file alone; the settings
 * screen writes {@link #STORE} once per change it commits (a slider writes when released, not on every step).
 * 客户端设置适配器，用于保持界面 Module 的浅层职责。setter 立即生效但不写盘；设置界面每次提交改动时写入 {@link #STORE}
 * 一次（滑块在松手时写，而不是每动一格写一次）。
 */
public final class SparkDlcClientSettings {
    /**
     * {@code config/sparkdlc.json}, the one client settings file: the scope rows write into it too.
     * 唯一的客户端设置文件 {@code config/sparkdlc.json}：开镜设置行也写入该文件。
     */
    public static final SettingsStore STORE = new SettingsStore("sparkdlc", SparkDlcClientSettings::save);

    private SparkDlcClientSettings() {
    }

    public static void save() {
        SparkDLCClient.configManager().save();
    }

    public static ChargeIndicatorStyle chargeIndicatorStyle() {
        return config().chargeIndicatorStyle();
    }

    public static void setChargeIndicatorStyle(ChargeIndicatorStyle style) {
        config().setChargeIndicatorStyle(style);
    }

    public static boolean noellesCreativeEntries() {
        return config().noellesCreativeEntries();
    }

    public static void setNoellesCreativeEntries(boolean enabled) {
        config().setNoellesCreativeEntries(enabled);
    }

    public static BloodAppearance bloodAppearance() {
        return config().bloodAppearance();
    }

    public static void setBloodAppearance(BloodAppearance appearance) {
        config().setBloodAppearance(appearance);
    }

    public static boolean suppressScavengerBlood() {
        return config().suppressScavengerBlood();
    }

    public static void setSuppressScavengerBlood(boolean enabled) {
        config().setSuppressScavengerBlood(enabled);
    }

    public static InstinctKeyMode instinctKeyMode() {
        return config().instinctKeyMode();
    }

    public static void setInstinctKeyMode(InstinctKeyMode mode) {
        config().setInstinctKeyMode(mode);
        InstinctKeyController.reset();
    }

    /** The mouse button that fires the guns ({@code client.item.pistol}). / 开枪用的鼠标键（{@code client.item.pistol}）。 */
    public static GunFireButton gunFireButton() {
        return config().gunFireButton();
    }

    public static void setGunFireButton(GunFireButton button) {
        config().setGunFireButton(button);
    }

    /**
     * The hotbar wheel's positions, clockwise from twelve o'clock: the hotbar slot each picks, or
     * {@code SparkDlcClientConfig.HOTBAR_WHEEL_EMPTY} ({@code client.hotbar}). A copy.
     * 快捷栏轮盘各位置（自 12 点起顺时针）对应的快捷栏槽位，或 HOTBAR_WHEEL_EMPTY（client.hotbar）。返回副本。
     */
    public static int[] hotbarWheelSlots() {
        return config().hotbarWheelSlots();
    }

    public static void setHotbarWheelSlots(int[] slots) {
        config().setHotbarWheelSlots(slots);
    }

    public static double eventSoundVolume(EventSoundGroup group) {
        return config().eventSoundVolume(group);
    }

    public static void setEventSoundVolume(EventSoundGroup group, double volume) {
        config().setEventSoundVolume(group, volume);
        EventSoundVolumeController.refreshPlayingSounds();
    }

    public static double eventSoundMasterVolume() {
        return config().eventSoundMasterVolume();
    }

    public static void setEventSoundMasterVolume(double volume) {
        config().setEventSoundMasterVolume(volume);
        EventSoundVolumeController.refreshPlayingSounds();
    }

    /** Folded sections of the settings screen, kept across runs. 设置界面中被折叠的分节，跨次运行保留。 */
    public static boolean settingsGroupCollapsed(String id) {
        return config().settingsGroupCollapsed(id);
    }

    public static void setSettingsGroupCollapsed(String id, boolean collapsed) {
        config().setSettingsGroupCollapsed(id, collapsed);
    }

    public static GuidebookDecor guidebookDecor() {
        return config().guidebookDecor();
    }

    public static void setGuidebookDecor(GuidebookDecor decor) {
        config().setGuidebookDecor(decor);
    }

    public static boolean roleCard() {
        return config().roleCard();
    }

    public static void setRoleCard(boolean roleCard) {
        config().setRoleCard(roleCard);
    }

    public static boolean voiceSpeakerHud() {
        return config().voiceSpeakerHud();
    }

    public static void setVoiceSpeakerHud(boolean enabled) {
        config().setVoiceSpeakerHud(enabled);
    }

    public static SmokeRendering smokeRendering() {
        return config().smokeRendering();
    }

    public static void setSmokeRendering(SmokeRendering smokeRendering) {
        config().setSmokeRendering(smokeRendering);
    }

    public static boolean guidebookFoliage() {
        return config().guidebookFoliage();
    }

    public static void setGuidebookFoliage(boolean foliage) {
        config().setGuidebookFoliage(foliage);
    }

    public static GuidebookTextSize guidebookTextSize() {
        return config().guidebookTextSize();
    }

    public static void setGuidebookTextSize(GuidebookTextSize size) {
        config().setGuidebookTextSize(size);
    }

    private static SparkDlcClientConfig config() {
        return SparkDLCClient.configManager().config();
    }
}
