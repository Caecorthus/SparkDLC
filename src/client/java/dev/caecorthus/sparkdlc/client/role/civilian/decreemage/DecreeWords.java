/*
 * Derived from StarRailExpress DecreeScreen (selected) at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Which decree a typed word names. The typed text must equal one translated word of the list exactly: nothing is
 * trimmed, no case is folded, nothing is guessed, and the text itself never becomes the id on the wire. Pure.
 * 输入的词语对应哪条律令。输入必须与词库中某个已翻译词语完全相同：不去空格、不忽略大小写、不做任何猜测，输入的文字本身也从不成为
 * 网络上的 id。纯函数。
 */
public final class DecreeWords {
    private DecreeWords() {
    }

    /**
     * The decree whose word equals {@code input}; {@code words} holds one translated word per decree in the order of
     * {@link Decree#values()}. Null when nothing matches; the first decree wins if a language repeats a word.
     * 词语与 {@code input} 完全相同的律令；{@code words} 按 {@link Decree#values()} 的顺序每条律令一个已翻译词语。没有匹配时为 null；
     * 某种语言出现重复词语时取靠前的律令。
     */
    public static @Nullable Decree match(@Nullable String input, List<String> words) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        Decree[] all = Decree.values();
        for (int i = 0; i < all.length && i < words.size(); i++) {
            if (input.equals(words.get(i))) {
                return all[i];
            }
        }
        return null;
    }
}
