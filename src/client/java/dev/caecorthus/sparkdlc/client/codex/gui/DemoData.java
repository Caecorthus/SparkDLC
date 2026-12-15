package dev.caecorthus.sparkdlc.client.codex.gui;

import dev.caecorthus.sparkdlc.client.codex.roles.RoleCatalog;
import dev.caecorthus.sparkdlc.client.codex.roles.TraitCatalog;

import java.util.List;

/**
 * 开发用假数据：{@code -Dsparkdlc.codex.debugdemo=true} 时填充界面，方便离线截图检查布局。
 * 正常游戏里不会触发。
 */
final class DemoData {

    private DemoData() {
    }

    static List<RoleCatalog.Entry> roles() {
        return List.of(
                entry("平民", "civilian", "wathe", "CIVILIAN"),
                entry("侦探", "detective", "noellesroles", "CIVILIAN"),
                entry("控场专家", "control_expert", "sparkdlc", "CIVILIAN"),
                entry("杀手", "killer", "wathe", "KILLER"),
                entry("黑羽鸦", "black_raven", "sparkdlc", "CIVILIAN"),
                entry("卡戎", "ferryman", "sparkdlc", "NEUTRAL"),
                entry("冤魂", "wraith", "sparkdlc", "NEUTRAL"),
                entry("魔术师", "magician", "sparkdlc", "NEUTRAL"),
                entry("大魔女", "witch", "sparkdlc", "NEUTRAL"),
                entry("亡命徒", "loose_end", "wathe", "NEUTRAL")
        );
    }

    static List<TraitCatalog.Entry> traits(String faction) {
        List<TraitCatalog.Entry> all = List.of(
                trait("力大无穷", "herculean_strength", "sparkdlc", "KILLER_ONLY"),
                trait("冷血", "cold_blooded", "sparkdlc", "KILLER_ONLY"),
                trait("伪装者", "impostor", "sparkdlc", "KILLER_ONLY"),
                trait("小丑", "jester", "sparkdlc", "KILLER_ONLY"),
                trait("行刑专家", "executioner", "sparkdlc", "KILLER_ONLY"),
                trait("剩水一战", "last_stand", "sparkdlc", "INNOCENT_ONLY"),
                trait("良心", "conscience", "sparkdlc", "INNOCENT_ONLY"),
                trait("小聪明", "cautious", "sparkdlc", "INNOCENT_ONLY"),
                trait("飞毛腿", "fast_hands", "sparkdlc", "INNOCENT_ONLY"),
                trait("强壮体格", "excellent_physique", "sparkdlc", "INNOCENT_ONLY"),
                trait("灵探", "spirit_sleuth", "sparkdlc", "INNOCENT_ONLY"),
                trait("雪球", "snowball", "sparkdlc", "UNIVERSAL")
        );
        return all;
    }

    private static RoleCatalog.Entry entry(String name, String id, String ns, String faction) {
        return new RoleCatalog.Entry(name, id, ns, faction);
    }

    private static TraitCatalog.Entry trait(String name, String id, String ns, String audience) {
        return new TraitCatalog.Entry(name, id, ns, audience, null);
    }
}
