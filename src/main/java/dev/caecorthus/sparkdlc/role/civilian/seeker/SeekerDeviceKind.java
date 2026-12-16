package dev.caecorthus.sparkdlc.role.civilian.seeker;

/**
 * The Seeker devices, plus the one foreign device that borrows their break pipeline ({@link #NOOSE}); the
 * lowercase name is written to replay NBT. Every Seeker switch answers "not mine" for {@link #NOOSE}.
 * 搜寻者的设备，外加一种借用其损坏管线的外部设备（{@link #NOOSE}）；小写名称写入回放 NBT。搜寻者的每个分支对
 * {@link #NOOSE} 都按「不属于搜寻者」处理。
 */
public enum SeekerDeviceKind {
    CAR("car"),
    CAMERA("camera"),
    /**
     * The placed scanning gadgets ({@code scan.SeekerScannerEntity}): guest devices with no place in the state
     * machine; only a break of one is recorded, marked and suspected like the two above.
     * 放置的探测道具（{@code scan.SeekerScannerEntity}）：不进入状态机的访客设备；只有被打坏时与上面两种一样记录、标记并列为嫌疑人。
     */
    RECON_SCANNER("recon_scanner"),
    DETECTION_DEVICE("detection_device"),
    /**
     * Not a Seeker device: 二阶堂希罗's Noose ({@code item.noose.NooseEntity}) borrows the break pipeline (owner spec
     * 2026-12-04, "breaks like the Seeker's car"). Seeker code hands it to the noose at once and never tracks it.
     * 不是搜寻者设备：二阶堂希罗的套绳借用损坏管线（所有者规格 2026-12-04，“与搜寻者小车的破坏机制相同”）。搜寻者代码立即把它交给
     * 套绳处理，从不追踪它。
     */
    NOOSE("noose");

    private final String id;

    SeekerDeviceKind(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
