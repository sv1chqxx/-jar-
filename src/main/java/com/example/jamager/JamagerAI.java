package com.example.jamager;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * «Жамагер»: невидимый неубиваемый зомби без ИИ с железным мечом.
 * Встаёт за ближайшим враждебным мобом, машет рукой и наносит урон. Игрока не трогает.
 */
public final class JamagerAI {
	public static final String TAG = "jamager_entity";

	private static final Map<UUID, UUID> BOTS = new HashMap<>(); // игрок -> жамагер
	/** Зона жамагера: 3x3 блока вокруг игрока (±1.5 от центра). */
	private static final double RANGE = 1.5;
	private static final float DAMAGE = 4.0f;
	private static final boolean ATTACK_CREEPERS = false; // не убиваем криперов из печек

	private JamagerAI() {}

	public static boolean isKnown(UUID id) {
		return BOTS.containsValue(id);
	}

	public static void tick(MinecraftServer server) {
		for (ServerWorld w : server.getWorlds()) {
			for (ServerPlayerEntity p : w.getPlayers()) {
				if (!p.isAlive() || p.isSpectator()) continue;

				HostileEntity target = w.getEntitiesByClass(HostileEntity.class,
								p.getBoundingBox().expand(RANGE),
								e -> e.isAlive()
										&& !e.getCommandTags().contains(TAG)
										&& (ATTACK_CREEPERS || !(e instanceof CreeperEntity)))
						.stream().min(Comparator.comparingDouble(p::squaredDistanceTo)).orElse(null);

				ZombieEntity bot = null;
				UUID bid = BOTS.get(p.getUuid());
				if (bid != null && w.getEntity(bid) instanceof ZombieEntity z && z.isAlive()) bot = z;

				if (target == null) {
					if (bot != null) bot.discard();
					BOTS.remove(p.getUuid());
					continue;
				}
				if (bot == null) bot = create(w, p);
				if (bot == null) continue;

				// Встаём за мобом (со стороны, противоположной игроку) и поворачиваемся к нему.
				double tx = target.getX(), ty = target.getY(), tz = target.getZ();
				double dx = p.getX() - tx, dz = p.getZ() - tz;
				double len = Math.max(0.001, Math.hypot(dx, dz));
				double jx = tx - dx / len * 1.2, jz = tz - dz / len * 1.2;
				bot.setPosition(jx, ty, jz);
				float yaw = (float) (MathHelper.atan2(-(tx - jx), tz - jz) * 180.0 / Math.PI);
				bot.setYaw(yaw);
				bot.setHeadYaw(yaw);
				bot.setBodyYaw(yaw);
				bot.setPitch(0);

				bot.swingHand(Hand.MAIN_HAND);
				target.damage(w, w.getDamageSources().playerAttack(p), DAMAGE);
			}
		}
	}

	private static ZombieEntity create(ServerWorld w, ServerPlayerEntity p) {
		ZombieEntity z = EntityType.ZOMBIE.create(w, SpawnReason.COMMAND);
		if (z == null) return null;
		z.addCommandTag(TAG);
		z.setAiDisabled(true);
		z.setInvisible(true);
		z.setInvulnerable(true);
		z.setSilent(true);
		z.setNoGravity(true);
		z.setPersistent();
		z.setBaby(false);
		z.setCanPickUpLoot(false);
		z.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		z.setPosition(p.getX(), p.getY(), p.getZ());
		BOTS.put(p.getUuid(), z.getUuid());
		w.spawnEntity(z);
		return z;
	}

	public static void discardFor(MinecraftServer server, UUID player) {
		UUID bid = BOTS.remove(player);
		if (bid == null) return;
		for (ServerWorld w : server.getWorlds()) {
			Entity e = w.getEntity(bid);
			if (e != null) e.discard();
		}
	}

	public static void clear(MinecraftServer server) {
		for (UUID bid : BOTS.values()) {
			for (ServerWorld w : server.getWorlds()) {
				Entity e = w.getEntity(bid);
				if (e != null) e.discard();
			}
		}
		BOTS.clear();
	}
}
