package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Client to server: one page of the editor's goods for the vending machine whose lower half is at {@code pos}. The
 * machine is resized to {@code total} slots and the page written from slot {@code start}; the editor sends every page
 * in order, so the last packet leaves the whole machine as edited. Paged because a client payload is limited to
 * 32 KiB. Only a creative-mode operator may send it, and the server checks that again.
 * 客户端到服务端：编辑界面为下半部分位于 {@code pos} 的售货机给出的一页货品。售货机先被调整为 {@code total} 个货位，再从第
 * {@code start} 号货位写入这一页；编辑界面按顺序发送每一页，因此最后一个数据包到达后整台售货机就是编辑后的样子。之所以分页，
 * 是因为客户端数据包限制在 32 KiB。只有创造模式管理员可以发送，服务端会再次校验。
 */
public record SaveVendingMachineC2SPacket(BlockPos pos, int start, int total, List<VendingOffer> page)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("vending_machine_save");
    public static final Id<SaveVendingMachineC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, SaveVendingMachineC2SPacket> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, SaveVendingMachineC2SPacket::pos,
            PacketCodecs.VAR_INT, SaveVendingMachineC2SPacket::start,
            PacketCodecs.VAR_INT, SaveVendingMachineC2SPacket::total,
            VendingOffer.PAGE_PACKET_CODEC, SaveVendingMachineC2SPacket::page,
            SaveVendingMachineC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
