package com.example.jamager;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Конфиг как JSON-строка: клиент -> сервер (применить) и сервер -> клиент (синхронизация). */
public record ConfigPayload(String json) implements CustomPayload {
	public static final CustomPayload.Id<ConfigPayload> ID = new CustomPayload.Id<>(Identifier.of(Jamager.MOD_ID, "config"));
	public static final PacketCodec<RegistryByteBuf, ConfigPayload> CODEC =
			PacketCodecs.STRING.xmap(ConfigPayload::new, ConfigPayload::json).cast();

	@Override
	public CustomPayload.Id<? extends CustomPayload> getId() {
		return ID;
	}
}
