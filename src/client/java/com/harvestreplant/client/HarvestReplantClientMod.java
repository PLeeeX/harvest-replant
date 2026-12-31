package com.harvestreplant.client;

import com.harvestreplant.HarvestReplantMod;
import net.fabricmc.api.ClientModInitializer;

/**
 * Strictly isolated client entrypoint (in src/client source set).
 * All crop harvest, seed consumption, replanting, and drop logic is authoritative on the Logical Server.
 */
public final class HarvestReplantClientMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		HarvestReplantMod.LOGGER.info("Harvest & Replant client entrypoint initialized (server-authoritative mode).");
	}
}
