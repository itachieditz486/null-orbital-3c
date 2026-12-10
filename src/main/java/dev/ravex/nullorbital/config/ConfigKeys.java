package dev.ravex.nullorbital.config;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** Key table behind /nullorbital config set|unset. Each key says who owns the underlying value. */
public final class ConfigKeys {
	public static final String ADDON = "addon";
	public static final String VEXBOT = "vexbot-override";

	public record Key(String name, String owner, Function<OrbitalConfig, String> get,
			BiConsumer<OrbitalConfig, String> set, Consumer<OrbitalConfig> unset) {}

	public static final Map<String, Key> ALL = new LinkedHashMap<>();

	private ConfigKeys() {}

	private static void addon(String name, Function<OrbitalConfig, String> get, BiConsumer<OrbitalConfig, String> set) {
		ALL.put(name, new Key(name, ADDON, get, set, null));
	}

	private static void over(String name, Function<OrbitalConfig, String> get, BiConsumer<OrbitalConfig, String> set,
			Consumer<OrbitalConfig> unset) {
		ALL.put(name, new Key(name, VEXBOT, get, set, unset));
	}

	private static int i(String s) {
		try { return Integer.parseInt(s.strip()); } catch (NumberFormatException e) { throw new IllegalArgumentException("not a whole number: " + s); }
	}

	private static double d(String s) {
		try { return Double.parseDouble(s.strip()); } catch (NumberFormatException e) { throw new IllegalArgumentException("not a number: " + s); }
	}

	private static boolean b(String s) {
		String v = s.strip().toLowerCase(Locale.ROOT);
		if (v.equals("true") || v.equals("on") || v.equals("yes")) return true;
		if (v.equals("false") || v.equals("off") || v.equals("no")) return false;
		throw new IllegalArgumentException("expected true/false: " + s);
	}

	private static String show(Object o) { return o == null ? "inherit (VexBot's own value)" : String.valueOf(o); }

	static {
		// ---- addon-owned ----
		addon("spawnCount", c -> "" + c.orbital.spawnCount, (c, v) -> c.orbital.spawnCount = i(v));
		addon("uses", c -> "" + c.orbital.uses, (c, v) -> c.orbital.uses = i(v));
		addon("requireVexBotPermission", c -> "" + c.orbital.requireVexBotPermission, (c, v) -> c.orbital.requireVexBotPermission = b(v));
		addon("useCooldownTicks", c -> "" + c.orbital.useCooldownTicks, (c, v) -> c.orbital.useCooldownTicks = i(v));
		addon("consumeInCreative", c -> "" + c.orbital.consumeInCreative, (c, v) -> c.orbital.consumeInCreative = b(v));
		addon("maxTargetDistance", c -> "" + c.placement.maxTargetDistance, (c, v) -> c.placement.maxTargetDistance = d(v));
		addon("minDistanceFromPlayer", c -> "" + c.placement.minDistanceFromPlayer, (c, v) -> c.placement.minDistanceFromPlayer = d(v));
		addon("searchRadius", c -> "" + c.placement.searchRadius, (c, v) -> c.placement.searchRadius = i(v));
		addon("blockPolicy", c -> "" + c.placement.blockPolicy, (c, v) -> {
			try { c.placement.blockPolicy = OrbitalConfig.BlockPolicy.valueOf(v.strip().toUpperCase(Locale.ROOT)); }
			catch (IllegalArgumentException e) { throw new IllegalArgumentException("use AIR_ONLY or CLEAR_TERRAIN"); }
		});
		addon("requireFloor", c -> "" + c.placement.requireFloor, (c, v) -> c.placement.requireFloor = b(v));
		addon("particles", c -> "" + c.effects.particles, (c, v) -> c.effects.particles = b(v));
		addon("particleType", c -> "" + c.effects.particleType, (c, v) -> {
			try { c.effects.particleType = OrbitalConfig.ParticleKind.valueOf(v.strip().toUpperCase(Locale.ROOT)); }
			catch (IllegalArgumentException e) { throw new IllegalArgumentException("use PORTAL, REVERSE_PORTAL, END_ROD or SOUL_FIRE_FLAME"); }
		});
		addon("particleCount", c -> "" + c.effects.particleCount, (c, v) -> c.effects.particleCount = i(v));
		addon("sound", c -> "" + c.effects.sound, (c, v) -> c.effects.sound = b(v));
		addon("chatMessage", c -> "" + c.effects.chatMessage, (c, v) -> c.effects.chatMessage = b(v));

		// ---- VexBot-owned values, optional per-use overrides (unset = inherit) ----
		over("commanderChance", c -> show(c.vexbotOverrides.commanderChancePercent), (c, v) -> c.vexbotOverrides.commanderChancePercent = d(v), c -> c.vexbotOverrides.commanderChancePercent = null);
		over("specialChance", c -> show(c.vexbotOverrides.specialChancePercent), (c, v) -> c.vexbotOverrides.specialChancePercent = d(v), c -> c.vexbotOverrides.specialChancePercent = null);
		over("jamatopChance", c -> show(c.vexbotOverrides.jamatopChancePercent), (c, v) -> c.vexbotOverrides.jamatopChancePercent = d(v), c -> c.vexbotOverrides.jamatopChancePercent = null);
		over("soldierKit", c -> show(c.vexbotOverrides.soldierKit), (c, v) -> c.vexbotOverrides.soldierKit = v.strip(), c -> c.vexbotOverrides.soldierKit = null);
		over("commanderKit", c -> show(c.vexbotOverrides.commanderKit), (c, v) -> c.vexbotOverrides.commanderKit = v.strip(), c -> c.vexbotOverrides.commanderKit = null);
		over("specialKit", c -> show(c.vexbotOverrides.specialKit), (c, v) -> c.vexbotOverrides.specialKit = v.strip(), c -> c.vexbotOverrides.specialKit = null);
		over("spokeKit", c -> show(c.vexbotOverrides.spokeKit), (c, v) -> c.vexbotOverrides.spokeKit = v.strip(), c -> c.vexbotOverrides.spokeKit = null);
		over("breakPortalAfterSpawn", c -> show(c.vexbotOverrides.breakPortalAfterSpawn), (c, v) -> c.vexbotOverrides.breakPortalAfterSpawn = b(v), c -> c.vexbotOverrides.breakPortalAfterSpawn = null);
	}
}
