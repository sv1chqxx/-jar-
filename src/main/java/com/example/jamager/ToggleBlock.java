package com.example.jamager;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;

/** Блок с двумя обликами: обычный (мод выключен) и «особый» (мод включён). */
public class ToggleBlock extends Block {
	public static final BooleanProperty ACTIVE = BooleanProperty.of("active");

	public ToggleBlock(Settings settings) {
		super(settings);
		setDefaultState(getDefaultState().with(ACTIVE, false));
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(ACTIVE);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		return getDefaultState().with(ACTIVE, Jamager.config.enabled);
	}
}
