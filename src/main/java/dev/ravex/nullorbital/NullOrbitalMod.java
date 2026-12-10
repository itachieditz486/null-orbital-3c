package dev.ravex.nullorbital;

import dev.ravex.nullorbital.command.NullOrbitalCommand;
import dev.ravex.nullorbital.config.ConfigManager;
import dev.ravex.nullorbital.item.ModItems;
import dev.ravex.nullorbital.vexbot.VexBotBridge;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NullOrbitalMod implements ModInitializer {
	public static final String MOD_ID = "nullorbital";
	public static final Logger LOGGER = LoggerFactory.getLogger("nullorbital");

	@Override
	public void onInitialize() {
		ConfigManager.Result r = ConfigManager.reload();
		r.messages().forEach(m -> LOGGER.info("[config] {}", m));

		ModItems.register();
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> NullOrbitalCommand.register(dispatcher));

		// Nothing in VexBot is touched at startup; just report whether the bridge can work.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (!VexBotBridge.probe()) {
				LOGGER.error("Null Orbital is DISABLED: {}", VexBotBridge.failureReason());
			}
		});
	}
}
