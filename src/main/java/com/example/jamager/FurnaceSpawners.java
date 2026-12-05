package com.example.jamager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;

/** Спавнеры мобов: обычная печь и блок «Спавнер мобов». Мобов выбирают в меню. */
public final class FurnaceSpawners {
	private static final Map<BlockEntity, Integer> FURNACES = new IdentityHashMap<>();
	private static final Map<ChunkLoaders.Loader, Integer> BLOCKS = new HashMap<>();
	private static final Random RNG = new Random();
	/** Результат последней попытки спавна (для /jamager status). */
	public static String lastReason = "-";

	private FurnaceSpawners() {}

	public static int furnaceCount() {
		return FURNACES.size();
	}

	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, world) -> {
			if (be.getType() == BlockEntityType.FURNACE) FURNACES.put(be, 100);
		});
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, world) -> FURNACES.remove(be));
	}

	private static int nextDelay() {
		int min = Jamager.config.spawnDelay * 20;
		return min + RNG.nextInt(min + 1);
	}

	public static void tick(MinecraftServer server) {
		Iterator<Map.Entry<BlockEntity, Integer>> it = FURNACES.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockEntity, Integer> e = it.next();
			BlockEntity be = e.getKey();
			if (be.isRemoved()) {
				it.remove();
				continue;
			}
			int c = e.getValue() - 1;
			if (c > 0) {
				e.setValue(c);
				continue;
			}
			e.setValue(nextDelay());
			if (be.getWorld() instanceof ServerWorld w) {
				BlockPos p = be.getPos();
				if (w.getBlockState(p).isOf(Blocks.FURNACE)) trySpawn(w, p);
			}
		}

		for (ChunkLoaders.Loader l : ChunkLoaders.SPAWNERS) {
			ServerWorld w = ChunkLoaders.world(server, l.dim());
			if (w == null) continue;
			BlockPos p = BlockPos.fromLong(l.pos());
			if (!w.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) continue;
			if (!w.getBlockState(p).isOf(ModBlocks.SPAWNER)) continue;
			int c = BLOCKS.getOrDefault(l, 100) - 1;
			if (c > 0) {
				BLOCKS.put(l, c);
				continue;
			}
			BLOCKS.put(l, nextDelay());
			trySpawn(w, p);
		}
	}

	private static void trySpawn(ServerWorld w, BlockPos p) {
		JamagerConfig c = Jamager.config;
		if (c.mobs.isEmpty()) { lastReason = "не выбраны мобы"; return; }
		if (w.getDifficulty() == Difficulty.PEACEFUL) { lastReason = "сложность Мирная"; return; }
		if (!w.isPlayerInRange(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, c.playerRange)) { lastReason = "игрок дальше " + c.playerRange; return; }
		EntityType<?> type = Registries.ENTITY_TYPE.get(Identifier.of(c.mobs.get(RNG.nextInt(c.mobs.size()))));
		if (w.getEntitiesByClass(MobEntity.class, new Box(p).expand(c.spawnRadius + 4), m -> m.getType() == type).size() >= c.maxNearby) {
			lastReason = "лимит мобов рядом";
			return;
		}

		int r = c.spawnRadius;
		for (int i = 0; i < 12; i++) {
			BlockPos s = p.add(RNG.nextInt(2 * r + 1) - r, RNG.nextInt(3) - 1, RNG.nextInt(2 * r + 1) - r);
			if (w.isAir(s) && w.isAir(s.up()) && w.getBlockState(s.down()).isSolidBlock(w, s.down())) {
				boolean ok = type.spawn(w, s, SpawnReason.SPAWNER) != null;
				lastReason = ok ? "заспавнен " + Registries.ENTITY_TYPE.getId(type) : "spawn() вернул null";
				return;
			}
		}
		lastReason = "нет свободного места рядом";
	}
}
