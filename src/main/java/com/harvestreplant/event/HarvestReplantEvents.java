package com.harvestreplant.event;

import com.harvestreplant.config.HarvestReplantConfig;
import com.harvestreplant.config.HarvestReplantConfigManager;
import com.harvestreplant.core.CropHarvestService;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Registers the right-click crop harvest & replant block interaction callback.
 * Preserves all vanilla left-click block breaking and immature crop interactions (e.g. bone meal).
 */
public final class HarvestReplantEvents {
	private HarvestReplantEvents() {
	}

	public static void register() {
		UseBlockCallback.EVENT.register(HarvestReplantEvents::onUseBlock);
	}

	private static InteractionResult onUseBlock(
		Player player,
		Level level,
		InteractionHand hand,
		BlockHitResult hitResult
	) {
		if (player == null || level == null || hand == null || hitResult == null) {
			return InteractionResult.PASS;
		}

		HarvestReplantConfig cfg = HarvestReplantConfigManager.get();
		BlockPos pos = hitResult.getBlockPos();
		BlockState state = level.getBlockState(pos);

		if (!CropHarvestService.canAttemptHarvest(player, hand, state, cfg)) {
			return InteractionResult.PASS;
		}

		if (level.isClientSide()) {
			// Swings hand, prevents accidental offhand/held block ghost placement, and sends UseItemOn packet to server.
			return InteractionResult.SUCCESS;
		}

		if (level instanceof ServerLevel serverLevel) {
			boolean harvested = CropHarvestService.harvestAndReplant(serverLevel, player, hand, pos, state, cfg);
			if (harvested) {
				return InteractionResult.SUCCESS;
			}
		}

		return InteractionResult.PASS;
	}
}
