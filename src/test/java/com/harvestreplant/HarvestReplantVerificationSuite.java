package com.harvestreplant;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.harvestreplant.command.HarvestReplantCommand;
import com.harvestreplant.config.HarvestReplantConfig;
import com.harvestreplant.config.HarvestReplantConfigManager;
import com.harvestreplant.core.CropHarvestService;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Automated verification suite executed during Gradle `check` / `build`.
 */
public final class HarvestReplantVerificationSuite {
	private static int passed = 0;

	public static void main(String[] args) throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();

		testDefaultConfigAndSanitization();
		testConfigManagerFileLifecycle();
		testCropMaturityAndReplantResolution();
		testSeedDeductionLogic();
		testCommandRegistrationAndPermissions();
		testLanguageKeyParity();
		testMinecraftVersionRangePredicate();
		System.out.println("[HarvestReplantVerificationSuite] ALL " + passed + " ASSERTIONS PASSED.");
	}

	private static void testDefaultConfigAndSanitization() {
		HarvestReplantConfig defaults = HarvestReplantConfig.createDefault();
		assertEquals(HarvestReplantConfig.CURRENT_CONFIG_VERSION, defaults.configVersion, "configVersion default 1");
		assertTrue(defaults.enabled, "enabled default true");
		assertTrue(defaults.harvestNetherWart, "harvestNetherWart default true");
		assertTrue(defaults.harvestCocoa, "harvestCocoa default true");
		assertTrue(defaults.ignoreWhenSneaking, "ignoreWhenSneaking default true");
		assertFalse(defaults.requireHoe, "requireHoe default false");
		assertFalse(defaults.damageHoe, "damageHoe default false");
		assertFalse(defaults.preventToolBreak, "preventToolBreak default false");
		assertTrue(defaults.consumeSeed, "consumeSeed default true");
		assertFalse(defaults.requireSeedToReplant, "requireSeedToReplant default false");
		assertFalse(defaults.autoPickupDrops, "autoPickupDrops default false");
		assertTrue(defaults.playEffects, "playEffects default true");
		assertEquals(0, defaults.getCompiledExcludedBlocks().size(), "excludedBlocks empty by default");

		HarvestReplantConfig dirty = new HarvestReplantConfig();
		dirty.configVersion = 0;
		dirty.excludedBlocks = new ArrayList<>(List.of(" Minecraft:Wheat ", "INVALID ID", "", "minecraft:wheat", "minecraft:nether_wart"));
		dirty.validateAndSanitize();

		assertEquals(HarvestReplantConfig.CURRENT_CONFIG_VERSION, dirty.configVersion, "configVersion normalized to 1");
		assertEquals(2, dirty.getCompiledExcludedBlocks().size(), "Invalid & duplicate excluded block IDs removed");
		assertTrue(dirty.isExcluded(Identifier.parse("minecraft:wheat")), "minecraft:wheat excluded after normalization");
		assertTrue(dirty.isExcluded(Identifier.parse("minecraft:nether_wart")), "minecraft:nether_wart excluded");
		assertFalse(dirty.isExcluded(Identifier.parse("minecraft:carrots")), "minecraft:carrots not excluded");
		assertFalse(dirty.isExcluded(null), "null block ID not excluded");
	}

	private static void testConfigManagerFileLifecycle() throws Exception {
		Path tempDir = Files.createTempDirectory("harvestreplant-verify-");
		Path cfgPath = tempDir.resolve("harvestreplant.json");
		Path bakPath = HarvestReplantConfigManager.getBackupPath(cfgPath);

		try {
			// 1. Initial creation writes configVersion=1 and validated .bak backup
			assertTrue(HarvestReplantConfigManager.loadOrCreate(cfgPath), "Initial default config creation succeeds");
			assertTrue(Files.exists(cfgPath), "harvestreplant.json created on disk");
			assertTrue(Files.exists(bakPath), "harvestreplant.json.bak created on disk");
			assertEquals(HarvestReplantConfig.CURRENT_CONFIG_VERSION, HarvestReplantConfigManager.get().configVersion, "Default configVersion == 1");
			assertTrue(HarvestReplantConfigManager.get().enabled, "Initial enabled == true");

			// 2. Legacy config without configVersion migrates cleanly and updates both .json and .bak
			String legacyJson = """
				{
				  "enabled": true,
				  "requireHoe": true,
				  "damageHoe": true,
				  "preventToolBreak": true,
				  "autoPickupDrops": true,
				  "excludedBlocks": ["minecraft:beetroots"]
				}
				""";
			Files.writeString(cfgPath, legacyJson, StandardCharsets.UTF_8);
			assertTrue(HarvestReplantConfigManager.reload(cfgPath), "Reloading legacy config succeeds and migrates");
			assertEquals(HarvestReplantConfig.CURRENT_CONFIG_VERSION, HarvestReplantConfigManager.get().configVersion, "Migrated configVersion == 1");
			assertTrue(HarvestReplantConfigManager.get().requireHoe, "Reloaded requireHoe == true");
			assertTrue(HarvestReplantConfigManager.get().damageHoe, "Reloaded damageHoe == true");
			assertTrue(HarvestReplantConfigManager.get().preventToolBreak, "Reloaded preventToolBreak == true");
			assertTrue(HarvestReplantConfigManager.get().autoPickupDrops, "Reloaded autoPickupDrops == true");
			assertTrue(HarvestReplantConfigManager.get().isExcluded(Identifier.parse("minecraft:beetroots")), "Excluded beetroots preserved");

			JsonObject persistedMain = JsonParser.parseString(Files.readString(cfgPath, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonObject persistedBak = JsonParser.parseString(Files.readString(bakPath, StandardCharsets.UTF_8)).getAsJsonObject();
			assertEquals(1, persistedMain.get("configVersion").getAsInt(), "Persisted main config has configVersion=1");
			assertEquals(1, persistedBak.get("configVersion").getAsInt(), "Persisted backup config has configVersion=1");
			assertTrue(persistedBak.get("requireHoe").getAsBoolean(), "Backup updated with requireHoe=true");

			// 3. Corrupt JSON during live reload returns false and preserves active config and .bak
			Files.writeString(cfgPath, "{ broken json", StandardCharsets.UTF_8);
			assertFalse(HarvestReplantConfigManager.reload(cfgPath), "Corrupt JSON live reload returns false");
			assertTrue(HarvestReplantConfigManager.get().requireHoe, "Previous valid requireHoe retained after corrupt reload");
			assertTrue(HarvestReplantConfigManager.get().autoPickupDrops, "Previous valid autoPickupDrops retained after corrupt reload");
			assertTrue(Files.exists(bakPath), "Validated .bak remains intact after corrupt reload");

			// 4. Corrupt JSON on startup recovers from validated .bak
			assertTrue(HarvestReplantConfigManager.loadOrCreate(cfgPath), "Boot load recovers from validated .bak");
			assertTrue(HarvestReplantConfigManager.get().requireHoe, "Recovered requireHoe == true from .bak");
			assertTrue(HarvestReplantConfigManager.get().preventToolBreak, "Recovered preventToolBreak == true from .bak");
		} finally {
			Files.deleteIfExists(cfgPath);
			Files.deleteIfExists(bakPath);
			Files.deleteIfExists(tempDir.resolve("harvestreplant.json.tmp"));
			Files.deleteIfExists(tempDir.resolve("harvestreplant.json.bak.tmp"));
			Files.deleteIfExists(tempDir);
		}
	}

	private static void testCropMaturityAndReplantResolution() {
		HarvestReplantConfig cfg = HarvestReplantConfig.createDefault();

		// Wheat: immature ages 0..6 ignored, mature age 7 resets to age 0
		CropBlock wheat = (CropBlock) Blocks.WHEAT;
		for (int age = 0; age < wheat.getMaxAge(); age++) {
			assertNull(CropHarvestService.resolveMatureCrop(wheat.getStateForAge(age), cfg), "Immature wheat age " + age + " ignored");
		}
		CropHarvestService.CropResolution wheatRes = CropHarvestService.resolveMatureCrop(wheat.getStateForAge(wheat.getMaxAge()), cfg);
		assertTrue(wheatRes != null, "Mature wheat resolves");
		assertEquals(0, wheat.getAge(wheatRes.replantedState()), "Replanted wheat has age 0");
		assertEquals(CropHarvestService.SOUND_CROP_PLANT, wheatRes.plantSoundId(), "Wheat uses crop plant sound");

		// Carrots, Potatoes, Beetroots
		CropBlock carrots = (CropBlock) Blocks.CARROTS;
		CropHarvestService.CropResolution carrotRes = CropHarvestService.resolveMatureCrop(carrots.getStateForAge(carrots.getMaxAge()), cfg);
		assertTrue(carrotRes != null && carrots.getAge(carrotRes.replantedState()) == 0, "Mature carrots reset to age 0");

		CropBlock potatoes = (CropBlock) Blocks.POTATOES;
		CropHarvestService.CropResolution potatoRes = CropHarvestService.resolveMatureCrop(potatoes.getStateForAge(potatoes.getMaxAge()), cfg);
		assertTrue(potatoRes != null && potatoes.getAge(potatoRes.replantedState()) == 0, "Mature potatoes reset to age 0");

		CropBlock beetroots = (CropBlock) Blocks.BEETROOTS;
		assertNull(CropHarvestService.resolveMatureCrop(beetroots.getStateForAge(2), cfg), "Immature beetroots ignored");
		CropHarvestService.CropResolution beetRes = CropHarvestService.resolveMatureCrop(beetroots.getStateForAge(beetroots.getMaxAge()), cfg);
		assertTrue(beetRes != null && beetroots.getAge(beetRes.replantedState()) == 0, "Mature beetroots reset to age 0");

		// Nether Wart: age 0..2 ignored, age 3 resets to age 0
		BlockState wartImmature = Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 2);
		BlockState wartMature = Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, NetherWartBlock.MAX_AGE);
		assertNull(CropHarvestService.resolveMatureCrop(wartImmature, cfg), "Immature nether wart ignored");
		CropHarvestService.CropResolution wartRes = CropHarvestService.resolveMatureCrop(wartMature, cfg);
		assertTrue(wartRes != null, "Mature nether wart resolves");
		assertEquals(0, wartRes.replantedState().getValue(NetherWartBlock.AGE), "Replanted nether wart has age 0");
		assertEquals(CropHarvestService.SOUND_NETHER_WART_PLANT, wartRes.plantSoundId(), "Nether wart uses wart plant sound");

		// Cocoa: age 0..1 ignored, age 2 resets to age 0 while preserving FACING
		BlockState cocoaImmature = Blocks.COCOA.defaultBlockState()
			.setValue(CocoaBlock.FACING, Direction.EAST)
			.setValue(CocoaBlock.AGE, 1);
		BlockState cocoaMature = Blocks.COCOA.defaultBlockState()
			.setValue(CocoaBlock.FACING, Direction.SOUTH)
			.setValue(CocoaBlock.AGE, CocoaBlock.MAX_AGE);
		assertNull(CropHarvestService.resolveMatureCrop(cocoaImmature, cfg), "Immature cocoa ignored");
		CropHarvestService.CropResolution cocoaRes = CropHarvestService.resolveMatureCrop(cocoaMature, cfg);
		assertTrue(cocoaRes != null, "Mature cocoa resolves");
		assertEquals(0, cocoaRes.replantedState().getValue(CocoaBlock.AGE), "Replanted cocoa has age 0");
		assertEquals(Direction.SOUTH, cocoaRes.replantedState().getValue(CocoaBlock.FACING), "Replanted cocoa preserves FACING");

		// Torchflower crop and non-crops ignored
		assertNull(CropHarvestService.resolveMatureCrop(Blocks.TORCHFLOWER_CROP.defaultBlockState(), cfg), "Torchflower crop ignored");
		assertNull(CropHarvestService.resolveMatureCrop(Blocks.FARMLAND.defaultBlockState(), cfg), "Farmland ignored");
		assertNull(CropHarvestService.resolveMatureCrop(Blocks.SWEET_BERRY_BUSH.defaultBlockState(), cfg), "Sweet berry bush left to vanilla");

		// Config toggles & exclusions
		cfg.harvestNetherWart = false;
		assertNull(CropHarvestService.resolveMatureCrop(wartMature, cfg), "Nether wart disabled via config");
		cfg.harvestCocoa = false;
		assertNull(CropHarvestService.resolveMatureCrop(cocoaMature, cfg), "Cocoa disabled via config");
		cfg.excludedBlocks = new ArrayList<>(List.of("minecraft:wheat"));
		cfg.validateAndSanitize();
		assertNull(CropHarvestService.resolveMatureCrop(wheat.getStateForAge(wheat.getMaxAge()), cfg), "Wheat excluded via config");
		cfg.enabled = false;
		assertNull(CropHarvestService.resolveMatureCrop(carrots.getStateForAge(carrots.getMaxAge()), cfg), "All crops disabled when enabled=false");
	}

	private static final class MutableDrop {
		final net.minecraft.world.item.Item item;
		int count;

		MutableDrop(net.minecraft.world.item.Item item, int count) {
			this.item = item;
			this.count = count;
		}
	}

	private static void testSeedDeductionLogic() {
		// Wheat drops: 1 wheat + 2 seeds -> consumes 1 seed, leaving 1 wheat + 1 seed
		List<MutableDrop> wheatDrops = new ArrayList<>(List.of(
			new MutableDrop(Items.WHEAT, 1),
			new MutableDrop(Items.WHEAT_SEEDS, 2)
		));
		assertTrue(
			CropHarvestService.consumeOneMatching(wheatDrops, d -> d.item == Items.WHEAT_SEEDS, d -> d.count, d -> d.count--),
			"Seed consumed from wheat drops"
		);
		assertEquals(2, wheatDrops.size(), "Both stacks remain when seed count was 2");
		assertEquals(1, wheatDrops.get(0).count, "Wheat count untouched");
		assertEquals(1, wheatDrops.get(1).count, "Seed count decremented from 2 to 1");

		// Single seed stack is removed cleanly when count reaches 0
		List<MutableDrop> singleSeedDrops = new ArrayList<>(List.of(
			new MutableDrop(Items.WHEAT, 1),
			new MutableDrop(Items.WHEAT_SEEDS, 1)
		));
		assertTrue(
			CropHarvestService.consumeOneMatching(singleSeedDrops, d -> d.item == Items.WHEAT_SEEDS, d -> d.count, d -> d.count--),
			"Single seed consumed"
		);
		assertEquals(1, singleSeedDrops.size(), "Empty seed stack removed from drop list");
		assertEquals(Items.WHEAT, singleSeedDrops.get(0).item, "Remaining drop is wheat");

		// No seed in drops returns false without altering drops
		List<MutableDrop> zeroSeedDrops = new ArrayList<>(List.of(new MutableDrop(Items.WHEAT, 1)));
		assertFalse(
			CropHarvestService.consumeOneMatching(zeroSeedDrops, d -> d.item == Items.WHEAT_SEEDS, d -> d.count, d -> d.count--),
			"Returns false when no seed dropped"
		);
		assertEquals(1, zeroSeedDrops.size(), "Wheat drop untouched when seed missing");

		// Potato drops with poisonous potato: deducts normal potato, never poisonous potato
		List<MutableDrop> potatoDrops = new ArrayList<>(List.of(
			new MutableDrop(Items.POISONOUS_POTATO, 1),
			new MutableDrop(Items.POTATO, 3)
		));
		assertTrue(
			CropHarvestService.consumeOneMatching(potatoDrops, d -> d.item == Items.POTATO, d -> d.count, d -> d.count--),
			"Normal potato consumed"
		);
		assertEquals(1, potatoDrops.get(0).count, "Poisonous potato untouched");
		assertEquals(2, potatoDrops.get(1).count, "Potato decremented from 3 to 2");
	}

	private static void testCommandRegistrationAndPermissions() {
		CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
		HarvestReplantCommand.registerCommands(dispatcher, null, Commands.CommandSelection.INTEGRATED);

		CommandNode<CommandSourceStack> root = dispatcher.getRoot().getChild("harvestreplant");
		assertTrue(root != null && root.getCommand() != null, "/harvestreplant executable root node registered");
		CommandNode<CommandSourceStack> statusNode = root.getChild("status");
		assertTrue(statusNode != null && statusNode.getCommand() != null, "/harvestreplant status executable node registered");
		CommandNode<CommandSourceStack> reloadNode = root.getChild("reload");
		assertTrue(reloadNode != null && reloadNode.getCommand() != null, "/harvestreplant reload executable node registered");

		assertFalse(HarvestReplantCommand.hasOperatorPermission((CommandSourceStack) null), "Null source denied");
		assertFalse(HarvestReplantCommand.hasOperatorPermission((PermissionSet) null), "Null permission set denied");
		assertFalse(HarvestReplantCommand.hasOperatorPermission(PermissionSet.NO_PERMISSIONS), "Non-OP denied /harvestreplant");
		assertTrue(HarvestReplantCommand.hasOperatorPermission(PermissionSet.ALL_PERMISSIONS), "OP allowed /harvestreplant");
		assertTrue(root.getRequirement() instanceof PermissionProviderCheck<?>, "Brigadier requirement must be vanilla PermissionProviderCheck for MC 26.4.1+ CommandBox");
		PermissionProviderCheck<?> providerCheck = (PermissionProviderCheck<?>) root.getRequirement();
		assertFalse(providerCheck.test(() -> PermissionSet.NO_PERMISSIONS), "PermissionProviderCheck must deny non-OP");
		assertTrue(providerCheck.test(() -> PermissionSet.ALL_PERMISSIONS), "PermissionProviderCheck must allow OP");
	}

	private static void testLanguageKeyParity() throws Exception {
		Path enPath = Path.of("src/main/resources/assets/harvestreplant/lang/en_us.json");
		Path jaPath = Path.of("src/main/resources/assets/harvestreplant/lang/ja_jp.json");
		assertTrue(Files.exists(enPath), "en_us.json exists");
		assertTrue(Files.exists(jaPath), "ja_jp.json exists");

		JsonObject enObj = JsonParser.parseString(Files.readString(enPath, StandardCharsets.UTF_8)).getAsJsonObject();
		JsonObject jaObj = JsonParser.parseString(Files.readString(jaPath, StandardCharsets.UTF_8)).getAsJsonObject();
		assertEquals(enObj.keySet(), jaObj.keySet(), "en_us.json and ja_jp.json keys must match exactly");
	}

	private static void testMinecraftVersionRangePredicate() throws Exception {
		VersionPredicate predicate = VersionPredicate.parse(">=26.3 <27.0");
		assertFalse(predicate.test(Version.parse("26.1")), "MC 26.1 excluded by >=26.3 <27.0");
		assertFalse(predicate.test(Version.parse("26.2")), "MC 26.2 excluded by >=26.3 <27.0");
		assertTrue(predicate.test(Version.parse("26.3")), "MC 26.3 matched by >=26.3 <27.0");
		assertTrue(predicate.test(Version.parse("26.4")), "MC 26.4 matched by >=26.3 <27.0");
		assertTrue(predicate.test(Version.parse("26.4.1")), "MC 26.4.1 matched by >=26.3 <27.0");
		assertFalse(predicate.test(Version.parse("27.0")), "MC 27.0 excluded by >=26.3 <27.0");
	}

	private static void assertTrue(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError("Assertion failed: " + message);
		}
		passed++;
	}

	private static void assertFalse(boolean condition, String message) {
		if (condition) {
			throw new AssertionError("Assertion failed (expected false): " + message);
		}
		passed++;
	}

	private static void assertNull(Object actual, String message) {
		if (actual != null) {
			throw new AssertionError("Assertion failed (expected null): " + message + " (actual=" + actual + ")");
		}
		passed++;
	}

	private static void assertEquals(Object expected, Object actual, String message) {
		if (expected == null ? actual != null : !expected.equals(actual)) {
			throw new AssertionError("Assertion failed: " + message + " (expected=" + expected + ", actual=" + actual + ")");
		}
		passed++;
	}
}
