package com.harvestreplant.command;

import com.mojang.brigadier.CommandDispatcher;
import com.harvestreplant.HarvestReplantMod;
import com.harvestreplant.config.HarvestReplantConfig;
import com.harvestreplant.config.HarvestReplantConfigManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;

/**
 * Registers the /harvestreplant admin/status command with Minecraft 26+ permission checks.
 * - /harvestreplant (or /harvestreplant status): Displays active configuration status (requires gamemaster permission).
 * - /harvestreplant reload: Reloads and re-validates harvestreplant.json from disk (requires gamemaster permission).
 */
public final class HarvestReplantCommand {
	private HarvestReplantCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register(HarvestReplantCommand::registerCommands);
	}

	public static boolean hasOperatorPermission(CommandSourceStack source) {
		return source != null && hasOperatorPermission(source.permissions());
	}

	public static boolean hasOperatorPermission(PermissionSet permissions) {
		return permissions != null && permissions.hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static void registerCommands(
		CommandDispatcher<CommandSourceStack> dispatcher,
		CommandBuildContext registryAccess,
		Commands.CommandSelection environment
	) {
		if (dispatcher == null) {
			return;
		}
		dispatcher.register(
			Commands.literal("harvestreplant")
				.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(ctx -> executeStatus(ctx.getSource()))
				.then(Commands.literal("status")
					.executes(ctx -> executeStatus(ctx.getSource())))
				.then(Commands.literal("reload")
					.executes(ctx -> executeReload(ctx.getSource())))
		);
		HarvestReplantMod.LOGGER.info(
			"Registered OP-only /harvestreplant commands (status, reload; environment={}).",
			environment
		);
	}

	private static int executeStatus(CommandSourceStack source) {
		HarvestReplantConfig cfg = HarvestReplantConfigManager.get();

		source.sendSuccess(() -> Component.translatableWithFallback(
			"command.harvestreplant.header",
			"=== Harvest & Replant Config Status ==="
		), false);
		source.sendSuccess(() -> Component.translatableWithFallback(
			"command.harvestreplant.general",
			"Enabled: %s (Nether Wart: %s, Cocoa: %s, Ignore When Sneaking: %s)",
			flagText(cfg.enabled),
			flagText(cfg.harvestNetherWart),
			flagText(cfg.harvestCocoa),
			flagText(cfg.ignoreWhenSneaking)
		), false);
		source.sendSuccess(() -> Component.translatableWithFallback(
			"command.harvestreplant.tools",
			"Tools: Require Hoe=%s, Damage Hoe=%s, Prevent Tool Break=%s",
			flagText(cfg.requireHoe),
			flagText(cfg.damageHoe),
			flagText(cfg.preventToolBreak)
		), false);
		source.sendSuccess(() -> Component.translatableWithFallback(
			"command.harvestreplant.seeds",
			"Seeds & Drops: Consume Seed=%s, Require Seed To Replant=%s, Auto Pickup=%s, Effects=%s",
			flagText(cfg.consumeSeed),
			flagText(cfg.requireSeedToReplant),
			flagText(cfg.autoPickupDrops),
			flagText(cfg.playEffects)
		), false);
		source.sendSuccess(() -> Component.translatableWithFallback(
			"command.harvestreplant.exclusions",
			"Excluded Blocks: %s (Config Version: v%s)",
			cfg.getCompiledExcludedBlocks().size(),
			cfg.configVersion
		), false);

		return 1;
	}

	private static int executeReload(CommandSourceStack source) {
		boolean ok = HarvestReplantConfigManager.reload();
		if (ok) {
			source.sendSuccess(
				() -> Component.translatableWithFallback(
					"command.harvestreplant.reloaded",
					"Harvest & Replant configuration reloaded from %s.",
					HarvestReplantConfigManager.getConfigPath().toString()
				),
				true
			);
			return 1;
		}
		source.sendFailure(Component.translatableWithFallback(
			"command.harvestreplant.reload_failed",
			"Failed to reload configuration; keeping validated fallback values."
		));
		return 0;
	}

	private static Component flagText(boolean value) {
		return value
			? Component.translatableWithFallback("command.harvestreplant.enabled", "ON")
			: Component.translatableWithFallback("command.harvestreplant.disabled", "OFF");
	}
}
