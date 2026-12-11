package com.v1n41k.v1ntools.shulker;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** «Открой шалкер, который лежит в слоте N моего инвентаря». */
public record OpenShulkerPayload(int slot) implements CustomPayload {
	public static final CustomPayload.Id<OpenShulkerPayload> ID = new CustomPayload.Id<>(Identifier.of("v1ntools", "open_shulker"));
	public static final PacketCodec<RegistryByteBuf, OpenShulkerPayload> CODEC =
			PacketCodec.tuple(PacketCodecs.VAR_INT, OpenShulkerPayload::slot, OpenShulkerPayload::new);

	@Override
	public Id<? extends CustomPayload> getId() {
		return ID;
	}
}
