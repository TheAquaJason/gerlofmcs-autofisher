package com.theaquajason.gerlofmcs.autofisher;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Checks whether a bobber position satisfies Minecraft's 5x4x5 open-water
 * requirements for treasure loot.
 */
public final class OpenWaterDetector {
	private enum OpenWaterType {
		ABOVE_WATER,
		INSIDE_WATER,
		INVALID
	}

	private OpenWaterDetector() {
	}

	/**
	 * Evaluates the 5x4x5 region around {@code bobberPos} (dx/dz in [-2, 2], dy in [-1, 2]).
	 */
	public static boolean isOpenWater(Level level, BlockPos bobberPos) {
		if (level == null || bobberPos == null) {
			return false;
		}

		OpenWaterType previousLayer = OpenWaterType.INVALID;
		for (int dy = -1; dy <= 2; dy++) {
			OpenWaterType layerType = getLayerType(
					level,
					bobberPos.offset(-2, dy, -2),
					bobberPos.offset(2, dy, 2)
			);
			switch (layerType) {
				case INVALID -> {
					return false;
				}
				case ABOVE_WATER -> {
					if (previousLayer == OpenWaterType.INVALID) {
						return false;
					}
				}
				case INSIDE_WATER -> {
					if (previousLayer == OpenWaterType.ABOVE_WATER) {
						return false;
					}
				}
			}
			previousLayer = layerType;
		}

		return true;
	}

	private static OpenWaterType getLayerType(Level level, BlockPos min, BlockPos max) {
		OpenWaterType combined = null;
		for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
			OpenWaterType blockType = getBlockType(level, pos);
			if (combined == null) {
				combined = blockType;
			} else if (combined != blockType) {
				return OpenWaterType.INVALID;
			}
		}
		return combined != null ? combined : OpenWaterType.INVALID;
	}

	private static OpenWaterType getBlockType(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.is(Blocks.LILY_PAD)) {
			return OpenWaterType.ABOVE_WATER;
		}

		FluidState fluid = state.getFluidState();
		if (fluid.is(FluidTags.WATER)
				&& fluid.isSource()
				&& state.getCollisionShape(level, pos).isEmpty()) {
			return OpenWaterType.INSIDE_WATER;
		}

		return OpenWaterType.INVALID;
	}
}
