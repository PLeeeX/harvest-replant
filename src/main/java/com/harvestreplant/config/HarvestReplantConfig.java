package com.harvestreplant.config;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Versioned JSON configuration for Harvest & Replant.
 * Stored at {@code config/harvestreplant.json} with validated backup {@code config/harvestreplant.json.bak}.
 */
public final class HarvestReplantConfig {
	public static final int CURRENT_CONFIG_VERSION = 1;

	public int configVersion = CURRENT_CONFIG_VERSION;
	public boolean enabled = true;
	public boolean harvestNetherWart = true;
	public boolean harvestCocoa = true;
	public boolean ignoreWhenSneaking = true;
	public boolean requireHoe = false;
	public boolean damageHoe = false;
	public boolean preventToolBreak = false;
	public boolean consumeSeed = true;
	public boolean requireSeedToReplant = false;
	public boolean autoPickupDrops = false;
	public boolean playEffects = true;
	public List<String> excludedBlocks = new ArrayList<>();

	private transient Set<Identifier> compiledExcludedBlocks = Collections.emptySet();

	public static HarvestReplantConfig createDefault() {
		HarvestReplantConfig cfg = new HarvestReplantConfig();
		cfg.validateAndSanitize();
		return cfg;
	}

	public void validateAndSanitize() {
		if (configVersion < CURRENT_CONFIG_VERSION) {
			configVersion = CURRENT_CONFIG_VERSION;
		}
		if (excludedBlocks == null) {
			excludedBlocks = new ArrayList<>();
		}

		LinkedHashSet<Identifier> parsedExclusions = new LinkedHashSet<>();
		List<String> normalizedStrings = new ArrayList<>();
		for (String raw : excludedBlocks) {
			if (raw == null) {
				continue;
			}
			String trimmed = raw.trim().toLowerCase(Locale.ROOT);
			if (trimmed.isEmpty()) {
				continue;
			}
			Identifier id = Identifier.tryParse(trimmed);
			if (id != null && parsedExclusions.add(id)) {
				normalizedStrings.add(id.toString());
			}
		}

		excludedBlocks = normalizedStrings;
		compiledExcludedBlocks = Collections.unmodifiableSet(parsedExclusions);
	}

	public Set<Identifier> getCompiledExcludedBlocks() {
		return compiledExcludedBlocks;
	}

	public boolean isExcluded(Identifier blockId) {
		return blockId != null && compiledExcludedBlocks.contains(blockId);
	}
}
