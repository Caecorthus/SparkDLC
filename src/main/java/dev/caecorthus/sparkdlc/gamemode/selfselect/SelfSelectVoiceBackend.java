package dev.caecorthus.sparkdlc.gamemode.selfselect;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * What the private voice channels of a self-select opening need from a voice mod, in ids only, so that the rules
 * ({@link SelfSelectVoiceGroups}) name no type of the optional Simple Voice Chat. The one implementation is
 * {@code voice.SelfSelectVoiceAdapter}, installed by the voice plugin; every method runs on the server thread.
 * 自选局开局阶段的私密语音频道对语音模组的全部需求，只用 id 表达，因此规则（{@link SelfSelectVoiceGroups}）不引用可选模组
 * Simple Voice Chat 的任何类型。唯一的实现是 {@code voice.SelfSelectVoiceAdapter}，由语音插件安装；所有方法都在服务端线程执行。
 */
public interface SelfSelectVoiceBackend {
    /** Whether this player is online with the voice mod installed. / 该玩家是否在线且装有语音模组。 */
    boolean hasVoice(UUID player);

    /** The voice group the player is in now; null for none or a player without voice. / 玩家当前所在的语音群组；没有或玩家无语音时为 null。 */
    @Nullable UUID groupOf(UUID player);

    /**
     * Makes one temporary channel: hidden from the group list, not persistent, and isolated (its members hear only
     * each other and nobody outside hears them). Null when the voice server cannot make one.
     * 创建一个临时频道：不出现在群组列表中、非持久、隔离（成员只听得到彼此，外面的人听不到他们）。语音服务端无法创建时返回 null。
     */
    @Nullable UUID createChannel();

    /** Whether a group with this id exists now. / 当前是否存在该 id 的群组。 */
    boolean groupExists(UUID group);

    /** Moves the player into the group; null takes them out of every group. / 把玩家移入该群组；null 表示移出所有群组。 */
    void move(UUID player, @Nullable UUID group);

    /** Removes a channel {@link #createChannel} made, once nobody is in it. / 在无人身处其中后，移除由 {@link #createChannel} 创建的频道。 */
    void removeChannel(UUID channel);
}
