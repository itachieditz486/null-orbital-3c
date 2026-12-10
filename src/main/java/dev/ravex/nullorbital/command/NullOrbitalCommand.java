package dev.ravex.nullorbital.command;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ravex.nullorbital.config.ConfigKeys;
import dev.ravex.nullorbital.config.ConfigManager;
import dev.ravex.nullorbital.config.OrbitalConfig;
import dev.ravex.nullorbital.item.ModItems;
import dev.ravex.nullorbital.vexbot.VexBotBridge;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** /nullorbital ... (separate root; VexBot's own /vexbot commands are not touched). */
public final class NullOrbitalCommand {
	private NullOrbitalCommand() {}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		VexBotBridge.probe(); // so the permission predicate can be VexBot's own once VexBot is present

		dispatcher.register(Commands.literal("nullorbital")
				.requires(VexBotBridge.commandPermission())
				.then(Commands.literal("give")
						.then(Commands.argument("targets", EntityArgument.players())
								.executes(c -> give(c, ModItems.NULL_ROD_ID))
								.then(Commands.argument("item", StringArgumentType.word())
										.suggests((c, b) -> SharedSuggestionProvider.suggest(List.of(ModItems.NULL_ROD_ID), b))
										.executes(c -> give(c, StringArgumentType.getString(c, "item"))))))
				.then(Commands.literal("reload").executes(NullOrbitalCommand::reload))
				.then(Commands.literal("status").executes(NullOrbitalCommand::status))
				.then(Commands.literal("config")
						.executes(NullOrbitalCommand::showConfig)
						.then(Commands.literal("show").executes(NullOrbitalCommand::showConfig))
						.then(Commands.literal("set")
								.then(Commands.argument("key", StringArgumentType.word())
										.suggests((c, b) -> SharedSuggestionProvider.suggest(ConfigKeys.ALL.keySet(), b))
										.then(Commands.argument("value", StringArgumentType.greedyString())
												.executes(NullOrbitalCommand::setKey))))
						.then(Commands.literal("unset")
								.then(Commands.argument("key", StringArgumentType.word())
										.suggests((c, b) -> SharedSuggestionProvider.suggest(
												ConfigKeys.ALL.values().stream().filter(k -> k.unset() != null).map(ConfigKeys.Key::name).toList(), b))
										.executes(NullOrbitalCommand::unsetKey)))));
	}

	private static int give(CommandContext<CommandSourceStack> c, String itemId) throws CommandSyntaxException {
		if (!ModItems.NULL_ROD_ID.equals(itemId)) {
			c.getSource().sendFailure(Component.literal("Unknown item '" + itemId + "'. Available: " + ModItems.NULL_ROD_ID));
			return 0;
		}
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "targets");
		OrbitalConfig cfg = ConfigManager.current();
		int given = 0;
		for (ServerPlayer p : targets) {
			ItemStack stack = new ItemStack(ModItems.NULL_ROD);
			if (cfg.orbital.uses > 1) stack.set(DataComponents.MAX_DAMAGE, cfg.orbital.uses);
			if (!p.getInventory().add(stack)) p.drop(stack, false);
			given++;
		}
		int n = given;
		c.getSource().sendSuccess(() -> Component.literal("Gave a Null Orbital (" + cfg.orbital.uses + (cfg.orbital.uses == 1 ? " use" : " uses") + ") to " + n + " player(s)."), true);
		return given;
	}

	private static int reload(CommandContext<CommandSourceStack> c) {
		ConfigManager.Result r = ConfigManager.reload();
		StringBuilder sb = new StringBuilder(r.ok() ? "Null Orbital config reloaded. The next Orbital uses these values." : "Reload FAILED.");
		for (String m : r.messages()) sb.append("\n - ").append(m);
		if (r.ok()) c.getSource().sendSuccess(() -> Component.literal(sb.toString()), true);
		else c.getSource().sendFailure(Component.literal(sb.toString()));
		return r.ok() ? 1 : 0;
	}

	private static int status(CommandContext<CommandSourceStack> c) {
		boolean ok = VexBotBridge.probe();
		String text = ok
				? "VexBot " + VexBotBridge.vexbotVersion() + ": Null Portal bridge OK (built for " + VexBotBridge.TESTED_VERSION + ")."
				: VexBotBridge.failureReason();
		if (ok) c.getSource().sendSuccess(() -> Component.literal(text), false);
		else c.getSource().sendFailure(Component.literal(text));
		return ok ? 1 : 0;
	}

	private static int showConfig(CommandContext<CommandSourceStack> c) {
		OrbitalConfig cfg = ConfigManager.current();
		VexBotBridge.probe();
		StringBuilder sb = new StringBuilder();
		sb.append("--- Null Orbital config (").append(ConfigManager.file().getFileName()).append(") ---");
		sb.append("\n[ADDON-OWNED]");
		for (ConfigKeys.Key k : ConfigKeys.ALL.values()) {
			if (ConfigKeys.ADDON.equals(k.owner())) sb.append("\n  ").append(k.name()).append(" = ").append(k.get().apply(cfg));
		}
		sb.append("\n[VEXBOT-OWNED, optional per-use override; 'inherit' = VexBot's own value is used]");
		for (ConfigKeys.Key k : ConfigKeys.ALL.values()) {
			if (!ConfigKeys.VEXBOT.equals(k.owner())) continue;
			sb.append("\n  ").append(k.name()).append(" = ").append(k.get().apply(cfg));
			sb.append("   [VexBot now: ").append(VexBotBridge.liveValue(k.name())).append("]");
		}
		sb.append("\n  (VexBot null leader: ").append(VexBotBridge.liveValue("leader")).append(" - change with /vexbot nullportalconfig)");
		sb.append("\nEdit: /nullorbital config set <key> <value> | unset <key> | reload");
		c.getSource().sendSuccess(() -> Component.literal(sb.toString()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
		return 1;
	}

	private static int setKey(CommandContext<CommandSourceStack> c) {
		String name = StringArgumentType.getString(c, "key");
		String value = StringArgumentType.getString(c, "value");
		ConfigKeys.Key k = ConfigKeys.ALL.get(name);
		if (k == null) {
			c.getSource().sendFailure(Component.literal("Unknown key '" + name + "'. Tab-complete to see valid keys."));
			return 0;
		}
		try {
			List<String> notes = ConfigManager.update(cfg -> k.set().accept(cfg, value));
			String shown = k.get().apply(ConfigManager.current());
			c.getSource().sendSuccess(() -> Component.literal(name + " = " + shown + notesSuffix(notes)), true);
			return 1;
		} catch (IllegalArgumentException e) {
			c.getSource().sendFailure(Component.literal("Invalid value for " + name + ": " + e.getMessage()));
		} catch (IOException e) {
			c.getSource().sendFailure(Component.literal("Could not save config: " + e.getMessage()));
		}
		return 0;
	}

	private static int unsetKey(CommandContext<CommandSourceStack> c) {
		String name = StringArgumentType.getString(c, "key");
		ConfigKeys.Key k = ConfigKeys.ALL.get(name);
		if (k == null || k.unset() == null) {
			c.getSource().sendFailure(Component.literal("'" + name + "' cannot be unset (only VexBot override keys can)."));
			return 0;
		}
		try {
			ConfigManager.update(cfg -> k.unset().accept(cfg));
			c.getSource().sendSuccess(() -> Component.literal(name + " now inherits VexBot's own value."), true);
			return 1;
		} catch (IOException e) {
			c.getSource().sendFailure(Component.literal("Could not save config: " + e.getMessage()));
			return 0;
		}
	}

	private static String notesSuffix(List<String> notes) {
		return notes.isEmpty() ? "" : "  (adjusted: " + String.join("; ", notes) + ")";
	}
}
