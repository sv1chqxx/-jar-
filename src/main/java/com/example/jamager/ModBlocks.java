package com.example.jamager;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/**
 * Три блока. Пока мод выключен, они выглядят как обычные (сундук / верстак / печь),
 * при включении меняют текстуру: спавнер -> клетка спавнера, остальные -> структурный блок.
 */
public final class ModBlocks {
	public static Block SPAWNER, LOADER, DAMAGER;
	public static Item SPAWNER_ITEM, LOADER_ITEM, DAMAGER_ITEM;

	private ModBlocks() {}

	public static void init() {
		SPAWNER = register("mob_spawner");
		SPAWNER_ITEM = Registries.ITEM.get(Identifier.of(Jamager.MOD_ID, "mob_spawner"));
		LOADER = register("chunk_loader");
		LOADER_ITEM = Registries.ITEM.get(Identifier.of(Jamager.MOD_ID, "chunk_loader"));
		DAMAGER = register("damager");
		DAMAGER_ITEM = Registries.ITEM.get(Identifier.of(Jamager.MOD_ID, "damager"));
	}

	private static Block register(String name) {
		Identifier id = Identifier.of(Jamager.MOD_ID, name);
		RegistryKey<Block> bk = RegistryKey.of(RegistryKeys.BLOCK, id);
		Block b = new ToggleBlock(AbstractBlock.Settings.create().registryKey(bk).strength(3.0f, 6.0f));
		Registry.register(Registries.BLOCK, bk, b);
		RegistryKey<Item> ik = RegistryKey.of(RegistryKeys.ITEM, id);
		BlockItem item = new BlockItem(b, new Item.Settings().registryKey(ik).useBlockPrefixedTranslationKey());
		Registry.register(Registries.ITEM, ik, item);
		return b;
	}
}
