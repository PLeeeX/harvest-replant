package com.harvestreplant;

import com.harvestreplant.config.HarvestReplantConfig;
import com.harvestreplant.config.HarvestReplantConfigManager;
import net.fabricmc.api.DedicatedServerModInitializer;

/**
 * Dedicated server entrypoint.
 * Validates logical-server configuration state on dedicated server startup without referencing any client classes.
 */
public final class HarvestReplantServerMod implements DedicatedServerModInitializer {
	@Override
	public void onInitializeServer() {
		HarvestReplantConfig cfg = HarvestReplantConfigManager.get();
		HarvestReplantMod.LOGGER.info(
			"Harvest & Replant dedicated server ready (configVersion={}, enabled={}, netherWart={}, cocoa={}, requireHoe={}, consumeSeed={}).",
			cfg.configVersion,
			cfg.enabled,
			cfg.harvestNetherWart,
			cfg.harvestCocoa,
			cfg.requireHoe,
			cfg.consumeSeed
		);
	}
}
