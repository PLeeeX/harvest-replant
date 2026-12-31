package com.harvestreplant.core;

import com.harvestreplant.config.HarvestReplantConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.TorchflowerCropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Core right-click crop harvesting and automatic replanting service.
 * All state mutations, drop generation, seed deduction, and durability updates execute on the Logical Server.
 */
public final class CropHarvestService {
	public static final Identifier SOUND_CROP_PLANT = Identifier.parse("minecraft:item.crop.plant");
	public static final Identifier SOUND_NETHER_WART_PLANT = Identifier.parse("minecraft:item.nether_wart.plant");

	public record CropResolution(BlockState replantedState, Identifier plantSoundId) {
	}

	private CropHarvestService() {
	}

	/**
	 * Resolves whether the given block state is a mature, harvestable crop under the current config,
	 * and returns the reset (age=0) block state plus the planting sound identifier.
	 */
	public static CropResolution resolveMatureCrop(BlockState state, HarvestReplantConfig cfg) {
		if (state == null || cfg == null || !cfg.enabled) {
			return null;
		}

		Block block = state.getBlock();
		Identifier blockId = BuiltInRegistries.BLOCK.getKey(block);
		if (cfg.isExcluded(blockId)) {
			return null;
		}

		// Torchflower grows into the standalone minecraft:torchflower flower block rather than a harvestable mature crop.
		if (block instanceof TorchflowerCropBlock) {
			return null;
		}

		if (block instanceof CropBlock crop) {
			if (!crop.isMaxAge(state)) {
				return null;
			}
			return new CropResolution(crop.getStateForAge(0), SOUND_CROP_PLANT);
		}

		if (block instanceof NetherWartBlock) {
			if (!cfg.harvestNetherWart) {
				return null;
			}
			if (state.getValue(NetherWartBlock.AGE) < NetherWartBlock.MAX_AGE) {
				return null;
			}
			return new CropResolution(state.setValue(NetherWartBlock.AGE, 0), SOUND_NETHER_WART_PLANT);
		}

		if (block instanceof CocoaBlock) {
			if (!cfg.harvestCocoa) {
				return null;
			}
			if (state.getValue(CocoaBlock.AGE) < CocoaBlock.MAX_AGE) {
				return null;
			}
			// Preserves CocoaBlock.FACING on the supporting jungle log while resetting AGE to 0.
			return new CropResolution(state.setValue(CocoaBlock.AGE, 0), SOUND_CROP_PLANT);
		}

		return null;
	}

	/**
	 * Checks whether the player interaction qualifies for right-click harvest & replant.
	 * Safe to evaluate on both logical sides without mutating world state.
	 */
	public static boolean canAttemptHarvest(Player player, InteractionHand hand, BlockState state, HarvestReplantConfig cfg) {
		if (player == null || hand == null || state == null || cfg == null || !cfg.enabled) {
			return false;
		}
		if (player.isSpectator() || !player.mayBuild()) {
			return false;
		}
		if (cfg.ignoreWhenSneaking && player.isShiftKeyDown()) {
			return false;
		}

		ItemStack heldStack = player.getItemInHand(hand);
		if (cfg.requireHoe && !isHoe(heldStack)) {
			return false;
		}
		if (cfg.damageHoe && cfg.preventToolBreak && !player.hasInfiniteMaterials()
			&& isHoe(heldStack) && isAtLastDurability(heldStack)) {
			return false;
		}

		return resolveMatureCrop(state, cfg) != null;
	}

	/**
	 * Executes server-authoritative harvest, seed consumption, replanting, drops, stats, and tool damage.
	 */
	public static boolean harvestAndReplant(
		ServerLevel level,
		Player player,
		InteractionHand hand,
		BlockPos pos,
		BlockState oldState,
		HarvestReplantConfig cfg
	) {
		if (!canAttemptHarvest(player, hand, oldState, cfg)) {
			return false;
		}
		if (!level.mayInteract(player, pos)) {
			return false;
		}

		CropResolution resolution = resolveMatureCrop(oldState, cfg);
		if (resolution == null) {
			return false;
		}

		ItemStack heldStack = player.getItemInHand(hand);
		BlockEntity blockEntity = level.getBlockEntity(pos);
		List<ItemStack> drops = new ArrayList<>(Block.getDrops(oldState, level, pos, blockEntity, player, heldStack));

		Item seedItem = resolveSeedItem(level, pos, oldState);
		boolean canSurvive = resolution.replantedState().canSurvive(level, pos);
		boolean infiniteMaterials = player.hasInfiniteMaterials();

		boolean shouldReplant;
		if (infiniteMaterials) {
			shouldReplant = canSurvive;
		} else if (cfg.consumeSeed && seedItem != null && seedItem != Items.AIR) {
			boolean seedPaid = consumeOneSeedFromDrops(drops, seedItem);
			if (!seedPaid) {
				seedPaid = consumeOneSeedFromInventory(player.getInventory(), seedItem);
			}
			shouldReplant = canSurvive && (seedPaid || !cfg.requireSeedToReplant);
		} else {
			shouldReplant = canSurvive;
		}

		if (shouldReplant) {
			level.setBlock(pos, resolution.replantedState(), Block.UPDATE_ALL);
		} else {
			level.removeBlock(pos, false);
		}

		if (cfg.playEffects) {
			level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(oldState));
			if (shouldReplant) {
				BuiltInRegistries.SOUND_EVENT.getOptional(resolution.plantSoundId())
					.ifPresent(sound -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.85F, 1.0F));
			}
		}

		for (ItemStack drop : drops) {
			if (drop == null || drop.isEmpty()) {
				continue;
			}
			if (cfg.autoPickupDrops) {
				if (!player.addItem(drop) && !drop.isEmpty()) {
					Block.popResource(level, pos, drop);
				}
			} else {
				Block.popResource(level, pos, drop);
			}
		}

		if (!infiniteMaterials) {
			player.awardStat(Stats.BLOCK_MINED.get(oldState.getBlock()));
			player.causeFoodExhaustion(0.005F);
			if (cfg.damageHoe && isHoe(heldStack) && (!cfg.preventToolBreak || !isAtLastDurability(heldStack))) {
				heldStack.hurtAndBreak(1, player, hand);
			}
		}

		return true;
	}

	/**
	 * Resolves the planting seed item for the crop block (supports vanilla and modded CropBlock subclasses).
	 */
	public static Item resolveSeedItem(ServerLevel level, BlockPos pos, BlockState state) {
		ItemStack clone = state.getCloneItemStack(level, pos, false);
		if (clone != null && !clone.isEmpty()) {
			return clone.getItem();
		}
		return state.getBlock().asItem();
	}

	/**
	 * Deducts exactly one matching seed item from the mutable drop list.
	 * Returns true if a seed was found and consumed.
	 */
	public static boolean consumeOneSeedFromDrops(List<ItemStack> drops, Item seedItem) {
		if (drops == null || seedItem == null || seedItem == Items.AIR) {
			return false;
		}
		return consumeOneMatching(
			drops,
			stack -> stack != null && !stack.isEmpty() && stack.is(seedItem),
			ItemStack::getCount,
			stack -> stack.shrink(1)
		);
	}

	/**
	 * Pure list-deduction algorithm shared by {@link #consumeOneSeedFromDrops} and headless unit verification.
	 * Decrements the first matching entry by 1 and removes it from the list if its count drops to 0.
	 */
	public static <T> boolean consumeOneMatching(
		List<T> entries,
		Predicate<T> matches,
		ToIntFunction<T> getCount,
		Consumer<T> decrementOne
	) {
		if (entries == null || matches == null || getCount == null || decrementOne == null) {
			return false;
		}
		Iterator<T> it = entries.iterator();
		while (it.hasNext()) {
			T entry = it.next();
			if (entry != null && getCount.applyAsInt(entry) > 0 && matches.test(entry)) {
				decrementOne.accept(entry);
				if (getCount.applyAsInt(entry) <= 0) {
					it.remove();
				}
				return true;
			}
		}
		return false;
	}

	/**
	 * Deducts exactly one matching seed item from the player's inventory as a fallback
	 * when the loot table yielded zero seed items.
	 */
	public static boolean consumeOneSeedFromInventory(Inventory inventory, Item seedItem) {
		if (inventory == null || seedItem == null || seedItem == Items.AIR) {
			return false;
		}
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack != null && !stack.isEmpty() && stack.is(seedItem)) {
				stack.shrink(1);
				return true;
			}
		}
		return false;
	}

	public static boolean isHoe(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.is(ItemTags.HOES);
	}

	public static boolean isAtLastDurability(ItemStack stack) {
		if (stack == null || stack.isEmpty() || !stack.isDamageableItem()) {
			return false;
		}
		return (stack.getMaxDamage() - stack.getDamageValue()) <= 1;
	}
}
