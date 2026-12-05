package com.example.jamager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.CreeperEntity;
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

	private static final int MIN_DELAY = 200, MAX_DELAY = 800; // тиков (как у ванильного спавнера)
	private static final int PLAYER_RANGE = 16;
	private static final int MAX_NEARBY = 6;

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
			e.setValue(MIN_DELAY + RNG.nextInt(MAX_DELAY - MIN_DELAY));
			if (be.getWorld() instanceof ServerWorld w) {
				BlockPos p = be.getPos();
				if (w.getBlockState(p).isOf(Blocks.FURNACE)) trySpawn(w, p);
			}
		}
	}

	private static void trySpawn(ServerWorld w, BlockPos p) {
		if (w.getDifficulty() == Difficulty.PEACEFUL) return;
		if (!w.isPlayerInRange(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, PLAYER_RANGE)) return;
		if (w.getEntitiesByClass(CreeperEntity.class, new Box(p).expand(8), c -> true).size() >= MAX_NEARBY) return;

		for (int i = 0; i < 4; i++) {
			BlockPos s = p.add(RNG.nextInt(9) - 4, RNG.nextInt(3) - 1, RNG.nextInt(9) - 4);
			if (w.isAir(s) && w.isAir(s.up()) && w.getBlockState(s.down()).isSolidBlock(w, s.down())) {
				EntityType.CREEPER.spawn(w, s, SpawnReason.SPAWNER);
				return;
			}
		}
	}
}
