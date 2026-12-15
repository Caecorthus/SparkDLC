package dev.caecorthus.sparkdlc.gamemode.selfselect;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The emotes of a self-select opening (owner 2026-12-14: "能不能多来一个沟通的方式？（杀手阵营也可以用）就是一个 emoji 选项。
 * 里面有一些 emoji 配上一行小字"): twelve fixed signals, each an icon with one short caption, in the owner's order. The
 * killers, the Witch faction and Team Jiahao send them to their own seat group; for the killers it is the only way to
 * say anything. The vocabulary is closed, so an emote carries no free text; the one thing a sender adds is the role
 * the first emote names ({@link #LET_ME_PICK}: "请让我选<身份>！"), taken from the sender's own offer.
 * <p>
 * {@link #id()} is the number on the wire ({@link SelfSelectEmoteC2SPayload}, {@link SelfSelectEmoteS2CPayload}) and
 * never changes: add new emotes at the end.
 * <p>
 * 自选开局阶段的表情（所有者 2026-12-14：“能不能多来一个沟通的方式？（杀手阵营也可以用）就是一个 emoji 选项。里面有一些 emoji
 * 配上一行小字”）：十二个固定的信号，每个是一个图标加一行短说明，按所有者给出的顺序排列。杀手、魔女阵营与嘉豪阵营把它们发给自己的
 * 阵营分组；对杀手而言，这是唯一的表达方式。词汇表是封闭的，因此表情不带任何自由文字；发送者唯一能附加的，是第一个表情点名的身份
 * （{@link #LET_ME_PICK}：“请让我选<身份>！”），取自发送者自己的可选名单。
 * {@link #id()} 是传输用的编号（{@link SelfSelectEmoteC2SPayload}、{@link SelfSelectEmoteS2CPayload}），永不改变：新表情只能加在
 * 末尾。
 */
public enum SelfSelectEmote {
    /** 请让我选！ / Let me pick! The one emote that may name a role. / 唯一可以点名身份的表情。 */
    LET_ME_PICK,
    /** 你们先选！ / You pick first! */
    YOU_PICK_FIRST,
    /** 谢谢！ / Thanks! */
    THANKS,
    /** 同意 / Agree */
    AGREE,
    /** 拒绝 / No */
    REFUSE,
    /** 我来主 C / I'll carry */
    CARRY,
    /** 我来辅助 / I'll support */
    SUPPORT,
    /** 我去混人群 / I'll blend in */
    BLEND_IN,
    /**
     * 我来当区 / I'll be the dead weight. Owner: "意思就是我不太会玩/我操作不好，所以我来当拖油瓶（aka 我选不强力的职业，
     * 你们选强力的）": self-deprecating, not trolling. / 所有者：“意思就是我不太会玩/我操作不好，所以我来当拖油瓶”：自嘲，不是捣乱。
     */
    DEAD_WEIGHT,
    /** 我是小猪 / I'm a piggy */
    PIGGY,
    /** 我是新手 / I'm new */
    NEWBIE,
    /** 我是老资历 / I'm a veteran */
    VETERAN;

    /** The prefix of every caption key. / 所有说明文字键的前缀。 */
    public static final String KEY_PREFIX = "screen.sparkdlc.self_select.emote.";

    private static final SelfSelectEmote[] VALUES = values();

    /** The stable number of this emote on the wire, 0..11. / 该表情在传输中的固定编号，0..11。 */
    public int id() {
        return ordinal();
    }

    /** The emote's lower-case name, as in its caption key (and for an icon file). / 表情的小写名字，用于说明文字键（也可用于图标文件）。 */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The lang key of the caption. / 说明文字的语言键。 */
    public String translationKey() {
        return KEY_PREFIX + key();
    }

    /**
     * Whether this emote may name a role of the sender's offer. Only {@link #LET_ME_PICK} does; a role sent with any
     * other emote is ignored by the server.
     * 该表情是否可以点名发送者可选名单中的一个身份。只有 {@link #LET_ME_PICK} 可以；随其他表情发来的身份会被服务端忽略。
     */
    public boolean namesRole() {
        return this == LET_ME_PICK;
    }

    /**
     * The lang key of the caption that names a role ({@code %s} = the role's name), null for an emote that names
     * none. / 点名身份时使用的说明文字键（{@code %s} 为身份名）；不点名身份的表情为 null。
     */
    public @Nullable String roleTranslationKey() {
        return namesRole() ? translationKey() + ".role" : null;
    }

    /** The emote of a wire number, null for a number outside the vocabulary. / 传输编号对应的表情；词汇表之外的编号为 null。 */
    public static @Nullable SelfSelectEmote byId(int id) {
        return id < 0 || id >= VALUES.length ? null : VALUES[id];
    }
}
