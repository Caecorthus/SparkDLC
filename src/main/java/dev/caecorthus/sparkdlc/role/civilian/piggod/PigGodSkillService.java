package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseContext;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillUseResult;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side entry point for Pig God's active skill.
 * 皮革噶的主动技能的服务端入口，只处理该职业自己的金币消耗与状态启动。
 */
public final class PigGodSkillService {
    /**
     * Players sent each caster's Pig Chase sound. The clip is stereo, so clients play it at full volume wherever they
     * move; the stop must reach the players that received the packet, not whoever is near the cast spot later.
     * 每个施放者的皮革追杀音效发给了哪些玩家。该音频为立体声，客户端不随距离衰减，因此停止包必须发给收到播放包的玩家，
     * 而不是之后在施放点附近的玩家。
     */
    private static final Map<UUID, Set<UUID>> CHASE_SOUND_LISTENERS = new HashMap<>();

    private PigGodSkillService() {
    }

    public static WitchSkillUseResult use(WitchSkillUseContext context) {
        if (!PigGodRules.isPigGod(context.role())) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.unavailable");
        }
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(context.player());
        if (component.hasActivePigChaseState()) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.pig_chase.active");
        }

        PlayerShopComponent shop = PlayerShopComponent.KEY.get(context.player());
        if (shop.getBalance() < PigGodRules.COIN_COST) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.pig_chase.not_enough_money");
        }
        if (!ensurePsychoHotbarSlot(context.player())) {
            return WitchSkillUseResult.fail("message.sparkdlc.skill.pig_chase.no_inventory_space");
        }

        shop.setBalance(shop.getBalance() - PigGodRules.COIN_COST);
        playChaseSound(context);
        PigGodChaseRuntime.begin(
                context.player(),
                component,
                PigGodRules.FREEZE_TICKS,
                PigGodRules.CHASE_TICKS
        );
        return WitchSkillUseResult.successAfterActiveWindow(
                PigGodRules.COOLDOWN_TICKS,
                "message.sparkdlc.skill.pig_chase.activated"
        );
    }

    /**
     * Prepares a hotbar slot before Wathe's psycho mode inserts its bat.
     * 在调用 Wathe 疯魔前准备快捷栏槽位，避免背包有空位但快捷栏满时启动失败。
     */
    private static boolean ensurePsychoHotbarSlot(ServerPlayerEntity player) {
        int slot = PigGodRules.psychoBatHotbarSlot(hotbarOccupiedSlots(player), player.getInventory().selectedSlot);
        ItemStack displaced = player.getInventory().getStack(slot);
        if (displaced.isEmpty()) {
            return true;
        }

        player.getInventory().setStack(slot, ItemStack.EMPTY);
        player.getInventory().selectedSlot = slot;
        player.dropItem(displaced.copy(), true, false);
        return true;
    }

    private static boolean[] hotbarOccupiedSlots(ServerPlayerEntity player) {
        boolean[] occupiedSlots = new boolean[PigGodRules.HOTBAR_SIZE];
        for (int slot = 0; slot < occupiedSlots.length; slot++) {
            occupiedSlots[slot] = !player.getInventory().getStack(slot).isEmpty();
        }
        return occupiedSlots;
    }

    private static void playChaseSound(WitchSkillUseContext context) {
        ServerWorld serverWorld = context.world();
        // Owner decision 2026-12-11: the chase is a map-wide threat, so every player in the world hears the music
        // from the cast, wherever the Pig God starts or runs to. The clip is stereo and does not attenuate, so the
        // packet goes to each player directly instead of being placed at the cast point, where the old 16-block
        // radius left distant victims without any warning.
        // 所有者 2026-12-11 决定：追杀是全图威胁，因此世界内每个玩家从施放起就听到音乐，无论皮革噶从哪里起跑、跑到哪。
        // 音频为立体声且不随距离衰减，所以直接给每位玩家发包，而不是放在施放点——旧的 16 格半径会让远处的受害者毫无预警。
        // Vanilla stops all instances of an id in a category. Restart one copy on overlap, then stop it only
        // after this listener's last chase ends. A fresh clip covers the entire new chase.
        // 原版按音效 ID 和分类停止所有实例。追杀重叠时重播一份以覆盖新追杀的全程，最后一场结束才停。
        StopSoundS2CPacket stop = stopPacket();
        Set<UUID> listeners = new HashSet<>();
        for (ServerPlayerEntity listener : serverWorld.getPlayers()) {
            if (hearsChase(listener.getUuid())) {
                listener.networkHandler.sendPacket(stop);
            }
            listener.playSoundToPlayer(
                    SparkDlcSounds.PIG_CHASE,
                    SoundCategory.PLAYERS,
                    PigGodRules.SOUND_VOLUME,
                    PigGodRules.SOUND_PITCH
            );
            listeners.add(listener.getUuid());
        }
        CHASE_SOUND_LISTENERS.put(context.player().getUuid(), listeners);
    }

    /**
     * Stop for the original recipients unless they still hear another chase.
     * 追杀结束、追杀者死亡或状态被清理时，只通知不再听到其他追杀的原听众停播。
     */
    public static void stopChaseSound(ServerPlayerEntity caster) {
        Set<UUID> listeners = CHASE_SOUND_LISTENERS.remove(caster.getUuid());
        if (listeners == null || caster.getServer() == null) {
            return;
        }
        StopSoundS2CPacket packet = stopPacket();
        for (UUID listenerId : listeners) {
            ServerPlayerEntity listener = caster.getServer().getPlayerManager().getPlayer(listenerId);
            if (listener != null && !hearsChase(listenerId)) {
                listener.networkHandler.sendPacket(packet);
            }
        }
    }

    private static boolean hearsChase(UUID listener) {
        for (Set<UUID> audience : CHASE_SOUND_LISTENERS.values()) {
            if (audience.contains(listener)) {
                return true;
            }
        }
        return false;
    }

    private static StopSoundS2CPacket stopPacket() {
        return new StopSoundS2CPacket(SparkDlcSounds.PIG_CHASE_ID, SoundCategory.PLAYERS);
    }

    // A disconnected caster no longer ticks. A later connection with the same UUID never received this clip.
    // 施放者离线后不再计时。同一 UUID 重连的客户端也没有收到旧的播放包。
    static void disconnect(ServerPlayerEntity player) {
        for (Set<UUID> audience : CHASE_SOUND_LISTENERS.values()) {
            audience.remove(player.getUuid());
        }
        stopChaseSound(player);
    }

    static void clearSoundListeners() {
        CHASE_SOUND_LISTENERS.clear();
    }
}
