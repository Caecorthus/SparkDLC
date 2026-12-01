package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.health.medical.MedicalItem;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Stand-in medical items of {@code ./gradlew runHudSnapshot} only (the {@code inv_medical*} cases): a plain item that
 * implements {@link MedicalItem}, the one thing the inventory medical use reads, with the kind's uses as durability.
 * Registered by {@link HudSnapshotClient} under {@code sparkdlc_gametest:} only when the snapshot run is on, so the
 * cases show the client half without the mod's own item classes; never in the game-test server or the mod jar.
 * 仅供 {@code ./gradlew runHudSnapshot}（{@code inv_medical*} 用例）使用的替身医疗物品：实现 {@link MedicalItem}（背包医疗使用
 * 唯一读取的东西）的普通物品，耐久为该种类的次数。只在截图运行开启时由 {@link HudSnapshotClient} 以 {@code sparkdlc_gametest:}
 * 注册，使这些用例不依赖模组自己的物品类就能展示客户端部分；游戏测试服务端与模组 jar 中都没有它。
 */
final class HudSnapshotMedicalStandIn extends Item implements MedicalItem {
    static Item bandage;
    static Item concentratedSedative;
    static Item afak;

    private final MedicalKind kind;

    private HudSnapshotMedicalStandIn(MedicalKind kind) {
        super(new Item.Settings().maxDamage(kind.uses()));
        this.kind = kind;
    }

    @Override
    public MedicalKind medicalKind() {
        return kind;
    }

    static void register() {
        bandage = register(MedicalKind.BANDAGE);
        concentratedSedative = register(MedicalKind.CONCENTRATED_SEDATIVE);
        afak = register(MedicalKind.AFAK);
    }

    private static Item register(MedicalKind kind) {
        return Registry.register(Registries.ITEM, Identifier.of("sparkdlc_gametest", "snapshot_" + kind.id()),
                new HudSnapshotMedicalStandIn(kind));
    }
}
