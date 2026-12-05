package com.example.jamager;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** Блоки «Прогрузчик» (3x3 чанка force-load) и «Дамагер»: регистрация позиций и синхронизация. */
public final class ChunkLoaders {
	public record Loader(String dim, long pos) {}

	public static final Set<Loader> LOADERS = new HashSet<>();
	public static final Set<Loader> DAMAGERS = new HashSet<>();
	private static final List<Loader> PENDING = new ArrayList<>();
	/** Радиус загрузки в чанках: 1 => 3x3 чанка вокруг блока. */
	public static final int RADIUS = 1;
	/** Чанки, которые принудительно загрузили мы (dim -> набор ChunkPos.toLong). */
	private static final Map<String, Set<Long>> OURS = new HashMap<>();

	private ChunkLoaders() {}

	static String dim(ServerWorld w) {
		return w.getRegistryKey().getValue().toString();
	}

	static ServerWorld world(MinecraftServer s, String dim) {
		return s.getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(dim)));
	}

	static boolean isLoaderBlock(BlockState s) {
		return s.isOf(ModBlocks.LOADER);
	}

	public static void init() {
		// Запоминаем кандидатов на позицию установленного блока, проверяем в конце тика.
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world instanceof ServerWorld sw) {
				ItemStack stack = player.getStackInHand(hand);
				if (stack.isOf(ModBlocks.LOADER_ITEM) || stack.isOf(ModBlocks.DAMAGER_ITEM)) {
					String d = dim(sw);
					PENDING.add(new Loader(d, hit.getBlockPos().asLong()));
					PENDING.add(new Loader(d, hit.getBlockPos().offset(hit.getSide()).asLong()));
				}
			}
			return ActionResult.PASS;
		});
	}

	public static void collectPending(MinecraftServer s) {
		if (PENDING.isEmpty()) return;
		boolean changed = false;
		for (Loader l : PENDING) {
			ServerWorld w = world(s, l.dim());
			if (w == null) continue;
			BlockState st = w.getBlockState(BlockPos.fromLong(l.pos()));
			if (isLoaderBlock(st) && LOADERS.add(l)) changed = true;
			if (st.isOf(ModBlocks.DAMAGER) && DAMAGERS.add(l)) changed = true;
		}
		PENDING.clear();
		if (changed) {
			Jamager.save(s);
			if (Jamager.config.enabled) sync(s);
		}
	}

	/** Убирает сломанные загрузчики и приводит набор force-load чанков (3x3 вокруг каждого) в соответствие. */
	public static void sync(MinecraftServer s) {
		boolean changed = false;
		Map<String, Set<Long>> needed = new HashMap<>();
		Iterator<Loader> it = LOADERS.iterator();
		while (it.hasNext()) {
			Loader l = it.next();
			ServerWorld w = world(s, l.dim());
			if (w == null) continue;
			BlockPos p = BlockPos.fromLong(l.pos());
			if (!isLoaderBlock(w.getBlockState(p))) {
				it.remove();
				changed = true;
				continue;
			}
			int cx = p.getX() >> 4, cz = p.getZ() >> 4;
			Set<Long> set = needed.computeIfAbsent(l.dim(), k -> new HashSet<>());
			for (int dx = -RADIUS; dx <= RADIUS; dx++)
				for (int dz = -RADIUS; dz <= RADIUS; dz++)
					set.add(ChunkPos.toLong(cx + dx, cz + dz));
		}
		Iterator<Loader> di = DAMAGERS.iterator();
		while (di.hasNext()) {
			Loader d = di.next();
			ServerWorld w = world(s, d.dim());
			if (w != null && !w.getBlockState(BlockPos.fromLong(d.pos())).isOf(ModBlocks.DAMAGER)) {
				di.remove();
				changed = true;
			}
		}
		// снимаем лишнее
		for (Map.Entry<String, Set<Long>> e : OURS.entrySet()) {
			ServerWorld w = world(s, e.getKey());
			if (w == null) continue;
			Set<Long> need = needed.getOrDefault(e.getKey(), Set.of());
			e.getValue().removeIf(c -> {
				if (need.contains(c)) return false;
				w.setChunkForced(ChunkPos.getPackedX(c), ChunkPos.getPackedZ(c), false);
				return true;
			});
		}
		// добавляем нужное
		for (Map.Entry<String, Set<Long>> e : needed.entrySet()) {
			ServerWorld w = world(s, e.getKey());
			if (w == null) continue;
			Set<Long> ours = OURS.computeIfAbsent(e.getKey(), k -> new HashSet<>());
			for (long c : e.getValue()) {
				if (ours.add(c)) w.setChunkForced(ChunkPos.getPackedX(c), ChunkPos.getPackedZ(c), true);
			}
		}
		if (changed) Jamager.save(s);
	}

	/** Мод выключен: снимаем принудительную загрузку (блоки остаются в списке). */
	public static void releaseAll(MinecraftServer s) {
		for (Map.Entry<String, Set<Long>> e : OURS.entrySet()) {
			ServerWorld w = world(s, e.getKey());
			if (w == null) continue;
			for (long c : e.getValue()) w.setChunkForced(ChunkPos.getPackedX(c), ChunkPos.getPackedZ(c), false);
		}
		OURS.clear();
	}
}
