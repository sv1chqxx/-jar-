package com.example.jamager;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.List;

/** Настройки мода (хранятся в <мир>/jamager.json, синхронизируются с клиентами). */
public class JamagerConfig {
	private static final Gson GSON = new Gson();

	/** Мобы, которых можно выбрать для печей-спавнеров. */
	public static final List<String> ALLOWED = List.of(
			"minecraft:creeper", "minecraft:zombie", "minecraft:skeleton", "minecraft:spider",
			"minecraft:cave_spider", "minecraft:enderman", "minecraft:witch", "minecraft:slime",
			"minecraft:husk", "minecraft:stray", "minecraft:blaze", "minecraft:zombified_piglin");

	public boolean enabled = false;
	public boolean playerBot = true;
	public List<String> mobs = new ArrayList<>(List.of("minecraft:creeper"));
	public int spawnDelay = 15;   // сек (реальная задержка: от N до 2N)
	public int maxNearby = 6;
	public int spawnRadius = 4;
	public int playerRange = 16;
	public int damage = 4;

	public void sanitize() {
		if (mobs == null) mobs = new ArrayList<>();
		mobs.removeIf(m -> !ALLOWED.contains(m));
		spawnDelay = clamp(spawnDelay, 2, 120);
		maxNearby = clamp(maxNearby, 1, 30);
		spawnRadius = clamp(spawnRadius, 1, 8);
		playerRange = clamp(playerRange, 4, 64);
		damage = clamp(damage, 1, 40);
	}

	private static int clamp(int v, int a, int b) {
		return Math.max(a, Math.min(b, v));
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	public static JamagerConfig fromJson(String s) {
		JamagerConfig c;
		try {
			c = GSON.fromJson(s, JamagerConfig.class);
		} catch (Exception e) {
			c = null;
		}
		if (c == null) c = new JamagerConfig();
		c.sanitize();
		return c;
	}

	public JamagerConfig copy() {
		return fromJson(toJson());
	}
}
