package dev.caecorthus.sparkdlc;

import dev.caecorthus.sparkdlc.block.ShiningNeonPillarBlockEntity;
import dev.caecorthus.sparkdlc.block.teleport.TeleportPadBlockEntity;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/**
 * The block entity types of the mod. The map-maker beds use Wathe's own trimmed bed type (see {@code SparkDlcBlocks});
 * the shining neon pillar has its own, which keeps a column's blink settings in the saved chunk, and so has the vending
 * machine, which keeps its goods there, and the teleport pad, which keeps its link there.
 * 本模组的方块实体类型。供地图作者使用的床沿用 Wathe 自己的裁剪床类型（见 {@code SparkDlcBlocks}）；闪烁霓虹灯柱有自己的
 * 类型，用来把灯柱的闪烁设置保存在区块里；售货机也有自己的类型，用来把货品保存在区块里；传送点同样有自己的类型，用来把绑定
 * 保存在区块里。
 */
public final class SparkDlcBlockEntities {
    private static BlockEntityType<ShiningNeonPillarBlockEntity> shiningNeonPillar;
    private static BlockEntityType<VendingMachineBlockEntity> vendingMachine;
    private static BlockEntityType<TeleportPadBlockEntity> teleportPad;

    private SparkDlcBlockEntities() {
    }

    /** Called by {@code SparkDlcBlocks} right after the pillar block registers. / 由 {@code SparkDlcBlocks} 在灯柱方块注册后立即调用。 */
    static synchronized void registerShiningNeonPillar(Block block) {
        if (shiningNeonPillar != null) {
            return;
        }
        shiningNeonPillar = Registry.register(
                Registries.BLOCK_ENTITY_TYPE,
                SparkDlcBlocks.SHINING_NEON_PILLAR_ID,
                BlockEntityType.Builder.create(ShiningNeonPillarBlockEntity::new, block).build(null)
        );
    }

    public static BlockEntityType<ShiningNeonPillarBlockEntity> shiningNeonPillar() {
        if (shiningNeonPillar == null) {
            throw new IllegalStateException("SparkDLC block entity types are not registered yet");
        }
        return shiningNeonPillar;
    }

    /** Called by {@code SparkDlcBlocks} right after the vending machine registers. / 由 {@code SparkDlcBlocks} 在售货机注册后立即调用。 */
    static synchronized void registerVendingMachine(Block block) {
        if (vendingMachine != null) {
            return;
        }
        vendingMachine = Registry.register(
                Registries.BLOCK_ENTITY_TYPE,
                SparkDlcBlocks.VENDING_MACHINE_ID,
                BlockEntityType.Builder.create(VendingMachineBlockEntity::new, block).build(null)
        );
    }

    public static BlockEntityType<VendingMachineBlockEntity> vendingMachine() {
        if (vendingMachine == null) {
            throw new IllegalStateException("SparkDLC block entity types are not registered yet");
        }
        return vendingMachine;
    }

    /** Called by {@code SparkDlcBlocks} right after the teleport pad registers. / 由 {@code SparkDlcBlocks} 在传送点注册后立即调用。 */
    static synchronized void registerTeleportPad(Block block) {
        if (teleportPad != null) {
            return;
        }
        teleportPad = Registry.register(
                Registries.BLOCK_ENTITY_TYPE,
                SparkDlcBlocks.TELEPORT_PAD_ID,
                BlockEntityType.Builder.create(TeleportPadBlockEntity::new, block).build(null)
        );
    }

    public static BlockEntityType<TeleportPadBlockEntity> teleportPad() {
        if (teleportPad == null) {
            throw new IllegalStateException("SparkDLC block entity types are not registered yet");
        }
        return teleportPad;
    }
}
