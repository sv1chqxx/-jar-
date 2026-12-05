package com.example.jamager;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemGroups;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Jamager implements ModInitializer {
	public static final String MOD_ID = "jamager";
	/** Настройки мода (на сервере; хранятся в <мир>/jamager.json). */
	public static JamagerConfig config = new JamagerConfig();

	private static final Gson GSON = new Gson();

	@Override
	public void onInitialize() {
		ModBlocks.init();
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.REDSTONE).register(e -> {
			e.add(ModBlocks.LOADER_ITEM);
			e.add(ModBlocks.DAMAGER_ITEM);
		});

		PayloadTypeRegistry.playC2S().register(ToggleC2S.ID, ToggleC2S.CODEC);
		PayloadTypeRegistry.playC2S().register(ConfigPayload.ID, ConfigPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ConfigPayload.ID, ConfigPayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(ToggleC2S.ID,
				(payload, ctx) -> toggle(ctx.server(), ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(ConfigPayload.ID,
				(payload, ctx) -> applyConfig(ctx.server(), JamagerConfig.fromJson(payload.json())));

		ChunkLoaders.init();
		FurnaceSpawners.init();

		ServerLifecycleEvents.SERVER_STARTED.register(Jamager::load);
		ServerLifecycleEvents.SERVER_STOPPING.register(Jamager::save);

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			int t = server.getTicks();
			ChunkLoaders.collectPending(server);
			if (!config.enabled) return;
			FurnaceSpawners.tick(server);
			if (t % 40 == 0) ChunkLoaders.sync(server);
			if (t % 10 == 0) {
				if (config.playerBot) JamagerAI.tick(server);
				Damagers.tick(server);
			}
		});

		// Остатки жамагеров из сохранённых чанков удаляем при загрузке.
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity.getCommandTags().contains(JamagerAI.TAG) && !JamagerAI.isKnown(entity.getUuid())) {
				world.getServer().execute(entity::discard);
			}
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				ServerPlayNetworking.send(handler.getPlayer(), new ConfigPayload(config.toJson())));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				JamagerAI.discardFor(server, handler.getPlayer().getUuid()));
	}

	private static void toggle(MinecraftServer server, ServerPlayerEntity player) {
		JamagerConfig c = config.copy();
		c.enabled = !c.enabled;
		applyConfig(server, c);
		player.sendMessage(Text.literal("Jamager: " + (config.enabled ? "ON" : "OFF")), true);
	}

	public static void applyConfig(MinecraftServer server, JamagerConfig c) {
		boolean was = config.enabled;
		config = c;
		if (c.enabled) {
			ChunkLoaders.sync(server);
			if (!c.playerBot) JamagerAI.clear(server);
		} else if (was) {
			JamagerAI.clear(server);
			ChunkLoaders.releaseAll(server);
		}
		save(server);
		ConfigPayload pl = new ConfigPayload(c.toJson());
		for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
			ServerPlayNetworking.send(p, pl);
		}
	}

	private static Path file(MinecraftServer server) {
		return server.getSavePath(WorldSavePath.ROOT).resolve("jamager.json");
	}

	public static void save(MinecraftServer server) {
		JsonObject o = new JsonObject();
		o.add("config", GSON.toJsonTree(config));
		o.add("loaders", encode(ChunkLoaders.LOADERS));
		o.add("damagers", encode(ChunkLoaders.DAMAGERS));
		try {
			Files.writeString(file(server), GSON.toJson(o));
		} catch (IOException e) {
			System.err.println("[Jamager] save failed: " + e);
		}
	}

	private static JsonArray encode(Iterable<ChunkLoaders.Loader> set) {
		JsonArray arr = new JsonArray();
		for (ChunkLoaders.Loader l : set) arr.add(l.dim() + ";" + l.pos());
		return arr;
	}

	private static void decode(JsonObject o, String key, java.util.Set<ChunkLoaders.Loader> into) {
		into.clear();
		if (!o.has(key)) return;
		for (JsonElement e : o.getAsJsonArray(key)) {
			String[] p = e.getAsString().split(";");
			into.add(new ChunkLoaders.Loader(p[0], Long.parseLong(p[1])));
		}
	}

	private static void load(MinecraftServer server) {
		Path f = file(server);
		if (!Files.exists(f)) return;
		try {
			JsonObject o = GSON.fromJson(Files.readString(f), JsonObject.class);
			if (o.has("config")) {
				config = JamagerConfig.fromJson(o.get("config").toString());
			} else {
				config = new JamagerConfig();
				config.enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
			}
			decode(o, "loaders", ChunkLoaders.LOADERS);
			decode(o, "damagers", ChunkLoaders.DAMAGERS);
		} catch (Exception e) {
			System.err.println("[Jamager] load failed: " + e);
		}
	}
}
