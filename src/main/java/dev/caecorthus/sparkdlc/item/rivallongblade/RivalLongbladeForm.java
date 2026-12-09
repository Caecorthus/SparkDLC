package dev.caecorthus.sparkdlc.item.rivallongblade;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.StringIdentifiable;

/**
 * Stable contract (data component {@code sparkdlc:rival_longblade_form}): which form a longblade stack is in. Every
 * longblade carries {@link #AWAKENED} as its default; the duel's end turns the winner's blade {@link #BLANK} (白板长刀).
 * Saved by name and synced by ordinal; the form lives on the stack, so a looted blade keeps it.
 * 稳定契约（数据组件 {@code sparkdlc:rival_longblade_form}）：长刀物品堆处于哪种形态。每把长刀默认为 {@link #AWAKENED}；决斗结束时
 * 胜者的长刀变为 {@link #BLANK}（白板长刀）。按名称保存、按序号同步；形态存放在物品堆上，因此被捡走的长刀会保留它。
 */
public enum RivalLongbladeForm implements StringIdentifiable {
    /** The duel blade: combo, parry, clash (between the two duellists only). / 决斗之刃：连招、格挡、拼刀（仅限决斗双方之间）。 */
    AWAKENED("awakened"),
    /** 白板长刀: a plain melee blade for anyone. / 白板长刀：任何人都能用的普通近战刀。 */
    BLANK("blank");

    public static final Codec<RivalLongbladeForm> CODEC = StringIdentifiable.createCodec(RivalLongbladeForm::values);
    public static final PacketCodec<ByteBuf, RivalLongbladeForm> PACKET_CODEC = PacketCodecs.indexed(
            index -> values()[Math.floorMod(index, values().length)], RivalLongbladeForm::ordinal);

    private final String name;

    RivalLongbladeForm(String name) {
        this.name = name;
    }

    @Override
    public String asString() {
        return name;
    }
}
