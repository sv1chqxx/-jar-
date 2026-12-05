package com.example.jamager;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Клиент -> сервер: переключить мод (клавиша J). */
public record ToggleC2S() implements CustomPayload {
	public static final CustomPayload.Id<ToggleC2S> ID = new CustomPayload.Id<>(Identifier.of(Jamager.MOD_ID, "toggle"));
	public static final PacketCodec<RegistryByteBuf, ToggleC2S> CODEC = PacketCodec.unit(new ToggleC2S());

	@Override
	public CustomPayload.Id<? extends CustomPayload> getId() {
		return ID;
	}
}
