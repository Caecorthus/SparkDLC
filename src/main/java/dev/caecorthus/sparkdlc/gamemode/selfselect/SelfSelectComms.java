package dev.caecorthus.sparkdlc.gamemode.selfselect;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who may talk to whom during the opening of a self-select round (owner 2026-12-14): the killers may not communicate
 * and nobody learns who is picking, so every participant is silent in public chat and voice, while the Witch faction
 * and Team Jiahao each get a private text chat (the opening screen's own chat) and a temporary Simple Voice Chat group
 * nobody else hears. {@link SelfSelectService} opens this when the opening begins and closes it when the opening ends
 * or is abandoned.
 * 自选局开局阶段谁能与谁交流（所有者 2026-12-14）：杀手不能交流，且没有人能得知谁在自选，因此所有参与者在公共聊天与语音中都保持
 * 沉默；魔女阵营与嘉豪阵营各有一个私密文字聊天（开局界面自带的聊天）和一个旁人听不到的临时 Simple Voice Chat 群组。
 * {@link SelfSelectService} 在开局阶段开始时打开它，在阶段结束或被放弃时关闭它。
 */
public final class SelfSelectComms {
    private SelfSelectComms() {
    }

    /**
     * Starts the silence and the private channels. {@code participants} are all players of the held start;
     * {@code talkGroups} maps each seat that {@link SelfSelectComponent.Seat#talks()} to its members.
     * 开始沉默与私密频道。{@code participants} 为被按住那次开局的全部玩家；{@code talkGroups} 把每个可交流分组映射到其成员。
     */
    static void open(MinecraftServer server, Collection<UUID> participants,
                     Map<SelfSelectComponent.Seat, Set<UUID>> talkGroups) {
        // Implemented with the communication slice. / 随交流部分实现。
    }

    /** Ends the silence and removes the private channels; safe to call when nothing is open. / 结束沉默并移除私密频道；未打开时调用也安全。 */
    static void close(MinecraftServer server) {
        // Implemented with the communication slice. / 随交流部分实现。
    }

    /** One line of faction chat from a client; relayed to the sender's group or dropped. / 来自客户端的一行阵营聊天；转发给发送者的分组或丢弃。 */
    static void onChat(ServerPlayerEntity sender, String text) {
        // Implemented with the communication slice. / 随交流部分实现。
    }
}
