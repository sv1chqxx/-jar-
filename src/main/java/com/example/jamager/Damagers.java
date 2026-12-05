package com.example.jamager;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/** Блок «Дамагер» бьёт враждебных мобов в зоне 3x3 блока (3 в высоту) над собой. */
public final class Damagers {
	private Damagers() {}

	public static void tick(MinecraftServer s) {
		float dmg = Jamager.config.damage;
		for (ChunkLoaders.Loader l : ChunkLoaders.DAMAGERS) {
			ServerWorld w = ChunkLoaders.world(s, l.dim());
			if (w == null) continue;
			BlockPos p = BlockPos.fromLong(l.pos());
			if (!w.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) continue;
			if (!w.getBlockState(p).isOf(ModBlocks.DAMAGER)) continue;
			Box box = new Box(p.getX() - 1, p.getY(), p.getZ() - 1, p.getX() + 2, p.getY() + 3, p.getZ() + 2);
			for (MobEntity m : w.getEntitiesByClass(MobEntity.class, box,
					e -> e.isAlive() && e instanceof Monster && !e.getCommandTags().contains(JamagerAI.TAG))) {
				m.damage(w, w.getDamageSources().generic(), dmg);
			}
		}
	}
}
