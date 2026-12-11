package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Refit codes (改枪码, owner 2026-12-09): one gun and its attachments written as a short string of digits and
 * letters, so a refit can be shared in chat. Nothing is stored for a code anywhere: every gun id and every attachment
 * id has a fixed short id of its own, derived from the id itself ({@link #shortId}), and a code is these short ids
 * one after the other. Reading a code back needs only the catalog of what the server offers.
 *
 * <p>Layout: {@value #VERSION} (the format), the gun's short id, then the slots in {@link GunSlot} order, each either
 * {@value #EMPTY} (nothing in that slot) or the attachment's short id. Empty slots at the end are left out, so a bare
 * gun is five characters. A short id is {@value #ID_LENGTH} characters of {@link #ALPHABET} whose first is never
 * {@value #EMPTY}, which is what tells an empty slot from an attachment. Because {@code GunSlot} is append-only, a
 * code written before a slot was appended still reads: the missing slots are empty.</p>
 *
 * <p>A short id is the SHA-256 of the id's text, reduced to the {@code 61 × 62³} values the layout allows. Two ids
 * may share a short id; a code is read inside the catalog only (the gun among its guns, an attachment among those
 * the catalog offers that gun in that slot), so a clash matters only when both clashing ids fit there, which
 * {@link Outcome.Failure.Reason#AMBIGUOUS} reports. Pure, no Minecraft state.</p>
 *
 * 改枪码（所有者 2026-12-09）：把一把枪及其配件写成一串由数字和字母组成的短字符串，方便在聊天里分享改装。任何地方都不为改枪码保存
 * 东西：每个枪械 id 与每个配件 id 都有一个由 id 本身推出的固定短 id（{@link #shortId}），改枪码就是这些短 id 依次排列。读回改枪码
 * 只需要服务端所提供内容的目录。
 *
 * <p>格式：{@value #VERSION}（格式版本），枪的短 id，然后按 {@link GunSlot} 顺序写各槽位，每个槽位要么是 {@value #EMPTY}（该槽为空），
 * 要么是配件的短 id。末尾的空槽省略不写，因此裸枪只有五个字符。短 id 为 {@value #ID_LENGTH} 个 {@link #ALPHABET} 字符，且首字符
 * 永远不是 {@value #EMPTY}，以此区分空槽与配件。{@code GunSlot} 只能在末尾追加，因此在追加槽位之前写出的改枪码仍然可读：缺少的槽位
 * 视为空。</p>
 *
 * <p>短 id 是 id 文本的 SHA-256，归约到格式允许的 {@code 61 × 62³} 个值。两个 id 可能共用一个短 id；改枪码只在目录内解读（枪在其枪械中
 * 查找，配件在目录为该枪该槽提供的配件中查找），因此只有冲突的两个 id 都适用于该处时才有影响，此时报告
 * {@link Outcome.Failure.Reason#AMBIGUOUS}。纯逻辑，不依赖 Minecraft 状态。</p>
 */
public final class RefitCode {
    /** The characters of a code. / 改枪码使用的字符。 */
    public static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    /** The first character of every code: the format. / 每个改枪码的首字符：格式版本。 */
    public static final char VERSION = '1';
    /** An empty slot. / 空槽。 */
    public static final char EMPTY = '0';
    public static final int ID_LENGTH = 4;
    /** The longest code: version, gun, every slot filled. / 最长的改枪码：版本、枪、全部槽位都有配件。 */
    public static final int MAX_LENGTH = 1 + ID_LENGTH * (1 + GunSlot.values().length);

    private static final int BASE = ALPHABET.length();
    // The first character is one of the 61 that are not EMPTY, the other three any of the 62.
    // 首字符取除 EMPTY 外的 61 个之一，其余三个可取全部 62 个。
    private static final long TAIL_SPACE = (long) BASE * BASE * BASE;
    private static final long ID_SPACE = (BASE - 1) * TAIL_SPACE;

    private RefitCode() {
    }

    /** What reading a code gave. / 读取改枪码的结果。 */
    public sealed interface Outcome {
        /** The code names {@code choice}, which the catalog grants as it is. / 改枪码对应 {@code choice}，目录原样准许。 */
        record Decoded(GunChoice choice) implements Outcome {
        }

        /**
         * The code cannot be read; {@code slot} is the slot at fault for {@link Reason#UNKNOWN_ATTACHMENT} and
         * {@link Reason#AMBIGUOUS} of an attachment, else null.
         * 改枪码无法读取；对 {@link Reason#UNKNOWN_ATTACHMENT} 以及配件的 {@link Reason#AMBIGUOUS}，{@code slot} 为出错的槽位，
         * 否则为 null。
         */
        record Failure(Reason reason, @Nullable GunSlot slot) implements Outcome {
            public enum Reason {
                /** Not a code: wrong characters or length. / 不是改枪码：字符或长度不对。 */
                MALFORMED,
                /** A later format (first digit above {@value #VERSION}). / 更新的格式（首位数字大于 {@value #VERSION}）。 */
                UNKNOWN_VERSION,
                /** No gun of the catalog has that short id. / 目录中没有枪具有该短 id。 */
                UNKNOWN_GUN,
                /** The gun takes no attachment with that short id in that slot. / 该枪在该槽没有具有该短 id 的配件。 */
                UNKNOWN_ATTACHMENT,
                /** Two ids that fit share the short id. / 两个适用的 id 共用该短 id。 */
                AMBIGUOUS
            }
        }
    }

    /**
     * The fixed short id of a gun or attachment id: {@value #ID_LENGTH} characters of {@link #ALPHABET}, the first
     * never {@value #EMPTY}.
     * 枪械或配件 id 的固定短 id：{@value #ID_LENGTH} 个 {@link #ALPHABET} 字符，首字符永远不是 {@value #EMPTY}。
     */
    public static String shortId(Identifier id) {
        byte[] digest = sha256(id.toString());
        long hash = 0;
        for (int i = 0; i < Long.BYTES; i++) {
            hash = (hash << 8) | (digest[i] & 0xFF);
        }
        long value = Long.remainderUnsigned(hash, ID_SPACE);
        char[] out = new char[ID_LENGTH];
        out[0] = ALPHABET.charAt(1 + (int) (value / TAIL_SPACE));
        long tail = value % TAIL_SPACE;
        for (int i = ID_LENGTH - 1; i >= 1; i--) {
            out[i] = ALPHABET.charAt((int) (tail % BASE));
            tail /= BASE;
        }
        return new String(out);
    }

    /** The code of {@code choice}. / {@code choice} 的改枪码。 */
    public static String encode(GunChoice choice) {
        StringBuilder code = new StringBuilder(MAX_LENGTH).append(VERSION).append(shortId(choice.gunId()));
        int kept = code.length();
        for (GunSlot slot : GunSlot.values()) {
            Identifier attachment = choice.attachments().get(slot);
            if (attachment == null) {
                code.append(EMPTY);
            } else {
                code.append(shortId(attachment));
                kept = code.length();
            }
        }
        code.setLength(kept);
        return code.toString();
    }

    /**
     * Reads {@code text} inside {@code catalog}. Spaces and dashes are ignored, so a code may be written in groups.
     * 在 {@code catalog} 内读取 {@code text}。空白与连字符会被忽略，因此改枪码可以分组书写。
     */
    public static Outcome decode(String text, GunCatalog catalog) {
        String code = normalize(text);
        if (code.isEmpty() || !inAlphabet(code)) {
            return failure(Outcome.Failure.Reason.MALFORMED, null);
        }
        if (code.charAt(0) != VERSION) {
            // A later format starts with a higher digit (and may be longer); anything else is no code at all.
            // 更新的格式以更大的数字开头（也可能更长）；其他开头根本不是改枪码。
            boolean later = code.charAt(0) > VERSION && code.charAt(0) <= '9';
            return failure(later ? Outcome.Failure.Reason.UNKNOWN_VERSION : Outcome.Failure.Reason.MALFORMED, null);
        }
        if (code.length() > MAX_LENGTH || code.length() < 1 + ID_LENGTH || code.charAt(1) == EMPTY) {
            return failure(Outcome.Failure.Reason.MALFORMED, null);
        }
        String gunId = code.substring(1, 1 + ID_LENGTH);
        List<GunCatalog.GunEntry> guns = new ArrayList<>(1);
        for (GunCatalog.GunEntry gun : catalog.guns()) {
            if (shortId(gun.id()).equals(gunId)) {
                guns.add(gun);
            }
        }
        if (guns.isEmpty()) {
            return failure(Outcome.Failure.Reason.UNKNOWN_GUN, null);
        }
        if (guns.size() > 1) {
            return failure(Outcome.Failure.Reason.AMBIGUOUS, null);
        }
        GunCatalog.GunEntry gun = guns.getFirst();

        Map<GunSlot, Identifier> attachments = new EnumMap<>(GunSlot.class);
        int at = 1 + ID_LENGTH;
        for (GunSlot slot : GunSlot.values()) {
            if (at >= code.length()) {
                break;
            }
            if (code.charAt(at) == EMPTY) {
                at++;
                continue;
            }
            if (at + ID_LENGTH > code.length()) {
                return failure(Outcome.Failure.Reason.MALFORMED, null);
            }
            String wanted = code.substring(at, at + ID_LENGTH);
            at += ID_LENGTH;
            Identifier found = null;
            for (GunCatalog.AttachmentEntry entry : catalog.attachmentsFor(gun, slot)) {
                if (shortId(entry.id()).equals(wanted)) {
                    if (found != null && !found.equals(entry.id())) {
                        return failure(Outcome.Failure.Reason.AMBIGUOUS, slot);
                    }
                    found = entry.id();
                }
            }
            if (found == null) {
                return failure(Outcome.Failure.Reason.UNKNOWN_ATTACHMENT, slot);
            }
            attachments.put(slot, found);
        }
        if (at != code.length()) {
            // More than every slot. / 超出了全部槽位。
            return failure(Outcome.Failure.Reason.MALFORMED, null);
        }
        return new Outcome.Decoded(new GunChoice(gun.id(), attachments));
    }

    private static String normalize(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '-' && !Character.isWhitespace(c)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean inAlphabet(String code) {
        for (int i = 0; i < code.length(); i++) {
            if (ALPHABET.indexOf(code.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    private static Outcome failure(Outcome.Failure.Reason reason, @Nullable GunSlot slot) {
        return new Outcome.Failure(reason, slot);
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            // Every Java platform must provide SHA-256. / 每个 Java 平台都必须提供 SHA-256。
            throw new IllegalStateException(impossible);
        }
    }
}
