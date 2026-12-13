package dev.caecorthus.sparkdlc.client.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedAbilityC2SPacket;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedPair;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRoles;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedRound;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

public final class DualFacedClient {
    private static @Nullable ClientWorld musicWorld;
    private static final Track OATH = new Track();
    private static final Track DANCER = new Track();

    private DualFacedClient() {}

    public static void register() {
        GetInstinctHighlight.EVENT.register(DualFacedClient::highlight);
        HudRenderCallback.EVENT.register((context, tick) -> draw(context));
        ClientTickEvents.END_CLIENT_TICK.register(DualFacedClient::updateMusic);
    }

    private static void updateMusic(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world != musicWorld) {
            OATH.update(client, null);
            DANCER.update(client, null);
            musicWorld = world;
        }
        if (world != null && SparkDlcServerConnection.isConfirmedServer()
                && GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            var round = DualFacedRound.KEY.get(world);
            OATH.update(client, round.oathMusic());
            DANCER.update(client, round.dancerMusic(true) ? SparkDlcSounds.DUAL_FACED_DANCER : null);
        } else {
            OATH.update(client, null);
            DANCER.update(client, null);
        }
    }

    private static final class Track {
        private @Nullable SoundEvent event;
        private @Nullable SoundInstance sound;

        void update(MinecraftClient client, @Nullable SoundEvent next) {
            if (event == next) return;
            if (sound != null) client.getSoundManager().stop(sound);
            event = next;
            sound = null;
            if (next != null) {
                // Played at the listener on the Ambient channel like the mod's other role music: Wathe locks the Music
                // slider at 0, so on MUSIC (2026-12-03 to 2026-12-12) nobody heard it. / 以听众为中心在环境声道播放，
                // 与本模组其他职业音乐相同：Wathe 把音乐滑块锁定为 0，因此放在音乐声道时（2026-12-03 至 2026-12-12）没有人听得到。
                sound = new PositionedSoundInstance(next.getId(), SoundCategory.AMBIENT, 1F, 1F, SoundInstance.createRandom(),
                        false, 0, SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
                client.getSoundManager().play(sound);
            }
        }
    }

    public static boolean ownsKey(@Nullable Role role) {
        return DualFacedRoles.is(role, DualFacedRoles.INITIAL) || DualFacedRoles.is(role, DualFacedRoles.AVENGER);
    }

    public static void press() {
        if (ClientPlayNetworking.canSend(DualFacedAbilityC2SPacket.ID)) {
            ClientPlayNetworking.send(new DualFacedAbilityC2SPacket());
        }
    }

    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || !(target instanceof PlayerEntity other) || other == viewer || other.isSpectator()
                || !GameFunctions.isPlayerPlayingAndAlive(other)) return null;
        GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return null;
        Role targetRole = game.getRole(other);
        if (DualFacedRoles.is(targetRole, DualFacedRoles.DANCER)) {
            return GetInstinctHighlight.HighlightResult.always(targetRole.color(), GetInstinctHighlight.HighlightResult.PRIORITY_HIGH);
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(viewer) || viewer.isSpectator()) return null;
        Role role = game.getRole(viewer);
        DualFacedPair pair = DualFacedPair.KEY.get(viewer);
        if (DualFacedRoles.seesPartner(role) && other.getUuid().equals(pair.partner())
                || DualFacedRoles.is(role, DualFacedRoles.AVENGER) && pair.reveals(other.getUuid(), viewer.getWorld().getTime())) {
            return GetInstinctHighlight.HighlightResult.always(role.color(), GetInstinctHighlight.HighlightResult.PRIORITY_HIGH);
        }
        if ((DualFacedRoles.isOathRole(role) || DualFacedRoles.is(role, DualFacedRoles.DANCER))
                && !GameFunctions.isPlayerSpectatingOrCreative(other) && !other.isInvisible()
                && !other.isInvisibleTo(viewer) && !SparkTraitsApi.isInstinctHidden(viewer, other)) {
            // A low-priority keyed outline keeps explicit reveals and instinct hides in control.
            // 新增按键描边使用低优先级，已有的专属透视和本能屏蔽仍然优先。
            return GetInstinctHighlight.HighlightResult.withKeybind(
                    WatheRoles.CIVILIAN.color(), GetInstinctHighlight.HighlightResult.PRIORITY_LOW);
        }
        return null;
    }

    private static void draw(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity player = client.player;
        if (player == null || client.options.hudHidden || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Role role = game.getRole(player);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !ownsKey(role)) return;
        DualFacedPair pair = DualFacedPair.KEY.get(player);
        Text line;
        if (DualFacedRoles.is(role, DualFacedRoles.AVENGER)) {
            long cooldown = pair.revealReady() - player.getWorld().getTime();
            line = cooldown > 0 ? Text.translatable("hud.sparkdlc.dual_faced.cooldown", (cooldown + 19) / 20)
                    : Text.translatable("hud.sparkdlc.dual_faced.reveal", AbilityKeyBridge.keyText());
        } else if (pair.completed() < 4) {
            line = Text.translatable("hud.sparkdlc.dual_faced.tasks", pair.completed());
        } else if (!pair.partnerReady()) {
            line = Text.translatable("hud.sparkdlc.dual_faced.wait_tasks");
        } else if (pair.proposed()) {
            line = Text.translatable("message.sparkdlc.dual_faced.proposed");
        } else {
            line = Text.translatable("hud.sparkdlc.dual_faced.offer", AbilityKeyBridge.keyText());
        }
        int y = context.getScaledWindowHeight() - 19;
        context.drawTextWithShadow(client.textRenderer, line,
                Math.max(2, context.getScaledWindowWidth() - client.textRenderer.getWidth(line) - 6),
                y, role.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }
}
