package dev.ravex.nullorbital;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.ravex.nullorbital.config.ConfigManager;
import dev.ravex.nullorbital.config.OrbitalConfig;
import dev.ravex.nullorbital.effects.OrbitalEffects;
import dev.ravex.nullorbital.placement.PortalPlacement;
import dev.ravex.nullorbital.vexbot.VexBotBridge;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One activation of a Null Orbital. The item is only consumed AFTER VexBot reports at least one Null spawned. */
public final class OrbitalActivation {
	private static final Logger LOG = LoggerFactory.getLogger("nullorbital");
	private static final Map<UUID, Long> LAST_ATTEMPT = new HashMap<>();

	private OrbitalActivation() {}

	/** @return true if Nulls were spawned and the item was used up. */
	public static boolean activate(ServerLevel level, ServerPlayer player, ItemStack stack) {
		// Read settings NOW, so a changed/reloaded config applies to this very use.
		OrbitalConfig cfg = ConfigManager.current();
		MinecraftServer server = level.getServer();

		long tick = server.getTickCount();
		Long last = LAST_ATTEMPT.get(player.getUUID());
		if (last != null && tick - last < cfg.orbital.useCooldownTicks) return false;
		LAST_ATTEMPT.put(player.getUUID(), tick);

		if (!VexBotBridge.probe()) return fail(player, VexBotBridge.failureReason());

		CommandSourceStack source = player.createCommandSourceStack();
		if (cfg.orbital.requireVexBotPermission && !VexBotBridge.hasPermission(source)) {
			return fail(player, "You don't have permission to spawn Nulls (same permission as /vexbot nullportalspawn).");
		}

		PortalPlacement.Result spot = PortalPlacement.find(level, player, cfg);
		if (spot.error() != null) return fail(player, spot.error());

		List<PortalPlacement.Saved> before = PortalPlacement.snapshot(level, spot.origin());
		VexBotBridge.SpawnOutcome out = VexBotBridge.spawn(server, source, spot.callPos(), cfg);
		if (out.spawned() <= 0) {
			PortalPlacement.restore(level, before);   // nothing spawned: leave the world as it was
			return fail(player, out.error());
		}

		consume(stack, player, cfg);                    // success: use up the item immediately
		try {
			OrbitalEffects.play(level, spot.origin(), cfg.effects);
			if (cfg.effects.chatMessage) {
				player.displayClientMessage(Component.literal("Null Orbital: " + out.spawned() + " Null(s) emerged.")
						.withStyle(ChatFormatting.DARK_PURPLE), true);
			}
		} catch (RuntimeException e) {
			LOG.warn("Orbital effects failed (spawn already succeeded)", e);
		}
		return true;
	}

	private static void consume(ItemStack stack, ServerPlayer player, OrbitalConfig cfg) {
		if (player.getAbilities().instabuild && !cfg.orbital.consumeInCreative) return;
		int max = stack.getMaxDamage();
		int next = stack.getDamageValue() + 1;
		if (max <= 0 || next >= max) {
			stack.shrink(1);
		} else {
			stack.setDamageValue(next);
		}
	}

	private static boolean fail(ServerPlayer player, String why) {
		player.displayClientMessage(Component.literal("Null Orbital: " + why).withStyle(ChatFormatting.RED), false);
		return false;
	}
}
