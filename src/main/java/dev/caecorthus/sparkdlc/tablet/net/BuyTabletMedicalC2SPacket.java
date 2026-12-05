package dev.caecorthus.sparkdlc.tablet.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * The Buy button of a row on the tablet's medical shop page. It only names the item by its published
 * {@code MedicalKind} id (never an ordinal); whether the shop is open, the price, the payment and the delivery are all
 * decided by {@code TabletMedicalShopService#buy}.
 * 平板医疗商城页某一行的“购买”按钮。它只用已发布的 MedicalKind id（从不用序号）指明物品；商城是否开放、价格、扣款与发货
 * 全部由 TabletMedicalShopService#buy 判定。
 */
public record BuyTabletMedicalC2SPacket(String kindId) implements CustomPayload {
    /** Longest id accepted on the wire. / 线上接受的最长 id。 */
    public static final int MAX_ID_LENGTH = 64;
    public static final Identifier PAYLOAD_ID = SparkDLC.id("tablet_medical_buy");
    public static final Id<BuyTabletMedicalC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, BuyTabletMedicalC2SPacket> CODEC =
            PacketCodec.of(BuyTabletMedicalC2SPacket::write, BuyTabletMedicalC2SPacket::read);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    public void write(PacketByteBuf buf) {
        buf.writeString(kindId, MAX_ID_LENGTH);
    }

    public static BuyTabletMedicalC2SPacket read(PacketByteBuf buf) {
        return new BuyTabletMedicalC2SPacket(buf.readString(MAX_ID_LENGTH));
    }
}
