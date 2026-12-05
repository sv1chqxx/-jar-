package com.example.jamager;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Jamager implements ModInitializer {
	public static final String MOD_ID = "jamager";
	/** Глобальное состояние мода (хранится в <мир>/jamager.json). */
	public static boolean enabled = false;

	private static final Gson GSON = new Gson();

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.playC2S().register(ToggleC2S.ID, ToggleC2S.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ToggleC2S.ID,
				(payload, ctx) -> toggle(ctx.server(), ctx.player()));

		ChunkLoaders.init();
		FurnaceSpawners.init();

		ServerLifecycleEvents.SERVER_STARTED.register(Jamager::load);
		ServerLifecycleEvents.SERVER_STOPPING.register(Jamager::save);

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			int t = server.getTicks();
			ChunkLoaders.collectPending(server);
			if (!enabled) return;
			FurnaceSpawners.tick(server);
			if (t % 40 == 0) ChunkLoaders.sync(server);
			if (t % 10 == 0) JamagerAI.tick(server);
		});

		// Остатки жамагеров из сохранённых чанков удаляем при загрузке.
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity.getCommandTags().contains(JamagerAI.TAG) && !JamagerAI.isKnown(entity.getUuid())) {
				world.getServer().execute(entity::discard);
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				JamagerAI.discardFor(server, handler.getPlayer().getUuid()));
	}

	private static void toggle(MinecraftServer server, ServerPlayerEntity player) {
		enabled = !enabled;
		if (enabled) {
			ChunkLoaders.sync(server);
		} else {
			JamagerAI.clear(server);
			ChunkLoaders.releaseAll(server);
		}
		save(server);
		player.sendMessage(Text.literal("Jamager: " + (enabled ? "ON" : "OFF")), true);
	}

	private static Path file(MinecraftServer server) {
		return server.getSavePath(WorldSavePath.ROOT).resolve("jamager.json");
	}

	public static void save(MinecraftServer server) {
		JsonObject o = new JsonObject();
		o.addProperty("enabled", enabled);
		JsonArray arr = new JsonArray();
		for (ChunkLoaders.Loader l : ChunkLoaders.LOADERS) {
			arr.add(l.dim() + ";" + l.pos());
		}
		o.add("loaders", arr);
		try {
			Files.writeString(file(server), GSON.toJson(o));
		} catch (IOException e) {
			System.err.println("[Jamager] save failed: " + e);
		}
	}

	private static void load(MinecraftServer server) {
		Path f = file(server);
		if (!Files.exists(f)) return;
		try {
			JsonObject o = GSON.fromJson(Files.readString(f), JsonObject.class);
			enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
			ChunkLoaders.LOADERS.clear();
			if (o.has("loaders")) {
				for (JsonElement e : o.getAsJsonArray("loaders")) {
					String[] p = e.getAsString().split(";");
					ChunkLoaders.LOADERS.add(new ChunkLoaders.Loader(p[0], Long.parseLong(p[1])));
				}
			}
		} catch (Exception e) {
			System.err.println("[Jamager] load failed: " + e);
		}
	}
}
