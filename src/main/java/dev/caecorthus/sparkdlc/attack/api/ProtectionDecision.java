package dev.caecorthus.sparkdlc.attack.api;

import org.jetbrains.annotations.Nullable;

/**
 * The decision of the protections about one attack as a whole ({@link Protections#decide}, the pool's one ask).
 * {@code factors} is non-null only for an attack that lands scaled (one per part of the pool, each {@code 0..1});
 * {@code layersSpent} counts the layers consumed without stopping the attack (pierced {@code absorbed} answers and
 * {@code spent} ones), whatever the verdict; {@code shieldsAsked} says whether the shield stage ran, which is what
 * {@link AttackScope} goes by around the kill.
 * 各项保护对一次攻击整体的裁决（{@link Protections#decide}，血量池唯一的一次询问）。只有落下且被缩放的攻击才有非空的
 * {@code factors}（血量池每部位一项，各为 {@code 0..1}）；{@code layersSpent} 统计被消耗却没能挡下攻击的层数（被穿透的
 * {@code absorbed} 与 {@code spent}），与结局无关；{@code shieldsAsked} 表示护盾阶段是否执行过，击杀前后的 {@link AttackScope}
 * 以它为准。
 */
public record ProtectionDecision(Verdict verdict, float @Nullable [] factors, int layersSpent, boolean shieldsAsked) {
    /** How the asking ended. / 询问的结局。 */
    public enum Verdict {
        /** No rule stopped the attack. / 没有规则挡下攻击。 */
        LANDS,
        /** An immunity: nothing happens. / 免疫：什么都不发生。 */
        VOIDED,
        /** A shield (or a barrier) took the whole attack. / 护盾（或屏障）承受了整次攻击。 */
        ABSORBED
    }

    /** The factor of the part at {@code index}, 1 when nothing scaled it. / 下标 {@code index} 处部位的系数，未被缩放时为 1。 */
    public float factor(int index) {
        return factors == null || index < 0 || index >= factors.length ? 1.0F : factors[index];
    }
}
