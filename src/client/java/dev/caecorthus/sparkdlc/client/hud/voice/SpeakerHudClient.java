package dev.caecorthus.sparkdlc.client.hud.voice;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerHeadTextureHelper;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.occlusion.SmokeLabelOcclusion;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.gate.BlindClientGates;
import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaClientPresentation;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.BlackRavenClientState;
import dev.caecorthus.sparkdlc.client.role.killer.morphling.MorphlingAppearanceClientHelper;
import dev.caecorthus.sparkdlc.client.role.witch.curser.CurserClientHooks;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletClientState;
import dev.caecorthus.sparkdlc.client.voice.SpeakerAudibility;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenVisibility;
import dev.caecorthus.sparkdlc.client.hooks.WitchCohortClientHooks;
import dev.caecorthus.sparkdlc.client.role.jiahao.insider.InsiderCohortClientHooks;
import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderRules;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import dev.caecorthus.sparkdlc.faction.vision.FactionCohortRules;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.caecorthus.sparkdlc.voice.hud.SpeakerActivityPayload;
import dev.caecorthus.sparkdlc.voice.hud.SpeakerActivityTracker;
import dev.caecorthus.sparkdlc.voice.hud.SpeakerHudRules;
import dev.doctor4t.wathe.api.event.ShouldShowCohort;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.client.jester.JesterMomentClient;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;

/**
 * Client half of the speaking-player HUD. It names no Simple Voice Chat type: the optional voice adapter only hands it
 * immutable decoded-audio observations. State is cleared on join, disconnect, world change and whenever the viewer
 * stops being a living player of an active round.
 * 说话玩家列表的客户端部分。它不引用任何 Simple Voice Chat 类型：可选的语音适配器只交给它不可变的解码音频观察结果。
 * 加入、断线、切换世界，以及观察者不再是进行中对局的存活玩家时，状态都会清空。
 */
public final class SpeakerHudClient {
    private static final SpeakerActivityTracker TRACKER = new SpeakerActivityTracker();
    private static final Map<UUID, Row> ROWS = new LinkedHashMap<>();
    private static final Set<UUID> KNOWN_CONTACTS = new HashSet<>();
    private static ClientWorld sourceWorld;
    private static GameWorldComponent.GameStatus phase;
    private static TabletSnapshot lastTablet;

    public record Row(UUID identity, Text name, SkinTextures skin, int color, SpeakerActivityTracker.Match source) { }

    private SpeakerHudClient() { }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SpeakerActivityPayload.ID, (payload, context) -> {
            var handler = context.player().networkHandler;
            context.client().execute(() -> {
                MinecraftClient client = context.client();
                if (client.world == null || client.getNetworkHandler() != handler
                        || !payload.world().equals(client.world.getRegistryKey().getValue())) return;
                worldEdge(client);
                TRACKER.authorize(payload.entries(), now());
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(SpeakerHudClient::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SparkDLCClient.runSessionCleanup(client, handler, SpeakerHudClient::clear));
        SpeakerHud.register();
    }

    /** SVC audio thread; no Minecraft state is read here. */
    public static void acceptAudio(SpeakerActivityTracker.Audio audio) {
        TRACKER.heard(audio);
    }

    public static List<Row> rows() {
        return List.copyOf(ROWS.values());
    }

    public static boolean activePlayer(MinecraftClient client) {
        if (client.player == null || client.world == null) return false;
        return SpeakerHudRules.activePlayer(GameWorldComponent.KEY.get(client.world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(client.player), client.player.isSpectator(), client.player.isCreative());
    }

    private static void tick(MinecraftClient client) {
        worldEdge(client);
        TRACKER.setEnabled(SparkDlcClientSettings.voiceSpeakerHud() && activePlayer(client));
        if (client.player == null || client.world == null || !TRACKER.enabled()) {
            ROWS.clear();
            KNOWN_CONTACTS.clear();
            lastTablet = null;
            phase = null;
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (phase != game.getGameStatus()) {
            KNOWN_CONTACTS.clear();
            lastTablet = null;
            phase = game.getGameStatus();
        }
        rememberRevealedContacts();
        Map<UUID, Row> next = new HashMap<>();
        if (!identitiesObscured(client)) {
            for (var match : TRACKER.current(now())) {
                Row row = resolve(client, game, match);
                if (row != null) next.merge(row.identity(), row, (first, second) -> new Row(first.identity(), first.name(),
                        first.skin(), first.color() == second.color() ? first.color() : SpeakerHudRules.NEUTRAL_COLOR,
                        first.source()));
            }
        }
        ROWS.keySet().removeIf(id -> !next.containsKey(id));
        next.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> ROWS.put(entry.getKey(), entry.getValue()));
    }

    private static void rememberRevealedContacts() {
        TabletSnapshot snapshot = TabletClientState.snapshot();
        if (snapshot == lastTablet) return;
        lastTablet = snapshot;
        if (phase != GameWorldComponent.GameStatus.ACTIVE || !snapshot.localHasTablet()
                || snapshot.channel() == null || snapshot.channel().isProximity()) return;
        for (var row : snapshot.connections()) {
            if (row.uuid().equals(new UUID(0, 0))) continue;
            KNOWN_CONTACTS.add(row.uuid());
        }
    }

    private static Row resolve(MinecraftClient client, GameWorldComponent game, SpeakerActivityTracker.Match match) {
        var entry = match.entry();
        var audio = match.audio();
        if (entry.speaker().equals(client.player.getUuid()) || !SpeakerAudibility.canIdentify(entry.channel())) return null;
        var actor = client.world.getPlayerByUuid(entry.speaker());
        if (actor != null && (actor.isInvisibleTo(client.player) || SpeakerHudRules.identityMasked(actor)
                || VendettaClientPresentation.isBoundKillerViewingVendetta(client.player, actor))) return null;
        if (entry.kind() == SpeakerActivityPayload.PROXIMITY) {
            if (actor == null || !SpeakerHudRules.withinIdentificationRange(client.player.squaredDistanceTo(actor),
                    Math.min(entry.distance(), audio.distance()))) return null;
        } else if (entry.kind() == SpeakerActivityPayload.RADIO
                && !SpeakerHudRules.withinIdentificationRange(client.player.getPos().squaredDistanceTo(new Vec3d(audio.x(), audio.y(), audio.z())),
                Math.min(entry.distance(), audio.distance()))) return null;
        // Same rule as the server (SpeakerActivityService): proximity and locational relays name only a speaker seen in
        // the light and outside BEAR smoke, or a known tablet contact. / 与服务端相同：近距离与定位转发只显示在光亮中、
        // 不被 BEAR 烟雾遮挡而看得见的说话者，或已知的平板联系人。
        if (entry.kind() != SpeakerActivityPayload.GROUP && !(actor != null && recognisableBySight(client, actor))
                && !KNOWN_CONTACTS.contains(entry.appearance())) return null;
        if (actor == null && PathogenVisibility.isLivingConvertedPathogen(client.player)) return null;
        if (actor != null) {
            if (!entry.appearance().equals(dev.caecorthus.sparkdlc.voice.hud.SpeakerAppearance.identityOf(actor))) return null;
            var morph = MorphlingPlayerComponent.KEY.get(actor);
            if (morph.corpseMode) return null;
        }
        var listEntry = client.getNetworkHandler().getPlayerListEntry(entry.appearance());
        GameProfile profile = listEntry == null ? game.getGameProfiles().get(entry.appearance()) : listEntry.getProfile();
        if (profile == null || profile.getName() == null) return null;
        Text name = Text.literal(profile.getName());
        SkinTextures skin = PlayerHeadTextureHelper.resolveStableSkinTextures(entry.appearance(), listEntry);
        if (actor instanceof AbstractClientPlayerEntity player && MorphlingPlayerComponent.KEY.get(actor).getMorphTicks() <= 0) {
            SkinTextures projected = MorphlingAppearanceClientHelper.resolveActivePlayerSkinTextures(player);
            skin = projected != null ? projected : player.getSkinTextures();
            Text projectedName = MorphlingAppearanceClientHelper.resolveActiveDisplayName(player);
            if (projectedName != null) name = projectedName.copy();
            else if (entry.appearance().equals(entry.speaker())) name = player.getDisplayName().copy();
        }
        int relationshipColor = actor == null ? -1 : relationshipColor(client.player, actor, game);
        int color = SpeakerHudRules.nameColor(!entry.speaker().equals(entry.appearance()), relationshipColor);
        return new Row(entry.appearance(), Text.literal(name.getString()), skin, color, match);
    }

    /** Reuse the viewer's existing cohort prompts. No concrete role colour reaches the HUD. */
    private static int relationshipColor(PlayerEntity viewer, PlayerEntity target, GameWorldComponent game) {
        if (WitchCohortClientHooks.isGrandWitchCohortPair(viewer, target)) return WitchCohortClientHooks.WITCH_COHORT_COLOR;
        if (InsiderCohortClientHooks.isJiahaoCohortPair(viewer, target)) return InsiderRules.TEAM_JIAHAO_COLOR;
        var viewerRole = game.getRole(viewer);
        var targetRole = game.getRole(target);
        boolean viewerSoul = viewerRole != null && FerrymanRules.LOST_SOUL_ID.equals(viewerRole.identifier());
        if ((FerrymanRules.isFerryman(viewerRole) || viewerSoul) && targetRole != null
                && FerrymanRules.LOST_SOUL_ID.equals(targetRole.identifier())) return FerrymanRules.SOUL_TEAM_COLOR;
        var result = ShouldShowCohort.EVENT.invoker().getCohortResult(viewer, target);
        boolean cohort = result != null ? result.shouldShow()
                : game.canUseKillerFeatures(viewer) && game.canUseKillerFeatures(target);
        if (!cohort) return -1;
        if (FactionCohortRules.sharesCohort(viewer, target, game) && FactionInstinctRules.hasCustomInstinctViewer(viewer, game)) {
            return FactionInstinctRules.displayColor(viewer, game);
        }
        return SpeakerHudRules.KILLER_COHORT_COLOR;
    }
    /** Speech may fade out only while its former presentation is still safe for this viewer. */
    public static boolean mayAnimateExit(Row row) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!activePlayer(client) || identitiesObscured(client)) return false;
        if (row.source() == null) return true;
        Row current = resolve(client, GameWorldComponent.KEY.get(client.world), row.source());
        return current != null && current.identity().equals(row.identity()) && current.color() == row.color()
                && current.name().getString().equals(row.name().getString());
    }

    /**
     * Seen as Wathe would let the viewer read a name tag: line of sight, not in Wathe's name-tag darkness, not hidden by
     * BEAR smoke (the same optical-depth test as {@code SmokeRoleNameRaycastMixin}; range 0 aims at the box centre).
     * 按 Wathe 允许读取名牌的条件判断“看得见”：有视线、不处于 Wathe 名牌的黑暗条件、未被 BEAR 烟雾遮挡
     * （与 {@code SmokeRoleNameRaycastMixin} 相同的光学厚度判定；距离 0 时取碰撞箱中心）。
     */
    private static boolean recognisableBySight(MinecraftClient client, PlayerEntity actor) {
        return client.player.canSee(actor)
                && !SpeakerHudRules.tooDarkToRecognise(client.world, client.player.getEyePos())
                && SmokeLabelOcclusion.filterLabelTarget(client.player, entity -> true, 0.0).test(actor);
    }

    private static boolean identitiesObscured(MinecraftClient client) {
        // The Blind view hides Wathe's name tags too (BlindGateRoleNameRendererMixin). / 盲人视图同样隐藏 Wathe 名牌。
        return client.getCameraEntity() != client.player || WraithClientState.isActive(client.player)
                || BlackRavenClientState.isPerceptionActive(client.player) || CurserClientHooks.isLocallyConfused()
                || JesterMomentClient.isActive() || BlindClientGates.viewActive();
    }

    private static void worldEdge(MinecraftClient client) {
        if (sourceWorld == client.world) return;
        clear();
        sourceWorld = client.world;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }

    private static void clear() {
        SpeakerHud.clear();
        SpeakerAudibility.clear();
        TRACKER.clear();
        ROWS.clear();
        KNOWN_CONTACTS.clear();
        sourceWorld = null;
        phase = null;
        lastTablet = null;
    }
}
