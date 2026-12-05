package com.example.jamager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;

/** Обычная печь (выглядит как печь) спавнит криперов, пока мод включён. */
public final class FurnaceSpawners {
	private static final Map<BlockEntity, Integer> FURNACES = new IdentityHashMap<>();
	private static final Random RNG = new Random();


	private FurnaceSpawners() {}

	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, world) -> {
			if (be.getType() == BlockEntityType.FURNACE) FURNACES.put(be, 100);
		});
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, world) -> FURNACES.remove(be));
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
			int min = Jamager.config.spawnDelay * 20;
				e.setValue(min + RNG.nextInt(min + 1));
			if (be.getWorld() instanceof ServerWorld w) {
				BlockPos p = be.getPos();
				if (w.getBlockState(p).isOf(Blocks.FURNACE)) trySpawn(w, p);
			}
		}
	}

	private static void trySpawn(ServerWorld w, BlockPos p) {
		JamagerConfig c = Jamager.config;
		if (c.mobs.isEmpty()) return;
		if (w.getDifficulty() == Difficulty.PEACEFUL) return;
		if (!w.isPlayerInRange(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, c.playerRange)) return;
		EntityType<?> type = Registries.ENTITY_TYPE.get(Identifier.of(c.mobs.get(RNG.nextInt(c.mobs.size()))));
		if (w.getEntitiesByClass(MobEntity.class, new Box(p).expand(c.spawnRadius + 4), m -> m.getType() == type).size() >= c.maxNearby) return;

		int r = c.spawnRadius;
		for (int i = 0; i < 6; i++) {
			BlockPos s = p.add(RNG.nextInt(2 * r + 1) - r, RNG.nextInt(3) - 1, RNG.nextInt(2 * r + 1) - r);
			if (w.isAir(s) && w.isAir(s.up()) && w.getBlockState(s.down()).isSolidBlock(w, s.down())) {
				type.spawn(w, s, SpawnReason.SPAWNER);
				return;
			}
		}
	}
}
