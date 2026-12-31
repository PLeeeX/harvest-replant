package com.harvestreplant;

import com.harvestreplant.command.HarvestReplantCommand;
import com.harvestreplant.config.HarvestReplantConfigManager;
import com.harvestreplant.event.HarvestReplantEvents;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common (main) entrypoint.
 * Registration order is strictly deterministic:
 * 1. Load, migrate, validate, and back up JSON config
 * 2. Register logical-server right-click crop harvest & replant interaction event
 * 3. Register admin/status Brigadier commands
 */
public final class HarvestReplantMod implements ModInitializer {
	public static final String MOD_ID = "harvestreplant";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// 1. Config & compiled block exclusion lookups first
		HarvestReplantConfigManager.loadOrCreate();
		var cfg = HarvestReplantConfigManager.get();

		// 2. Server-authoritative crop right-click harvest & replant event
		HarvestReplantEvents.register();

		// 3. Commands (depends on initialized config)
		HarvestReplantCommand.register();

		LOGGER.info(
			"Harvest & Replant initialized (configVersion={}, enabled={}, netherWart={}, cocoa={}, ignoreWhenSneaking={}, requireHoe={}, consumeSeed={}, requireSeedToReplant={}, autoPickup={}).",
			cfg.configVersion,
			cfg.enabled,
			cfg.harvestNetherWart,
			cfg.harvestCocoa,
			cfg.ignoreWhenSneaking,
			cfg.requireHoe,
			cfg.consumeSeed,
			cfg.requireSeedToReplant,
			cfg.autoPickupDrops
		);
	}
}
