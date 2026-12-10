package dev.ravex.nullorbital.vexbot;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import dev.ravex.nullorbital.config.OrbitalConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ONLY place this addon touches VexBot.
 *
 * WHY REFLECTION (and not a Mixin / access widener):
 *   VexBot 3.1.15+mc1.21.11 declares   private static int vexbot.command.VexBotCommand.nullPortalSpawn(
 *   CommandSourceStack, Vec3, int, String). It has no public API for the Null Portal system
 *   (vexbot.api.VexBotApi only exposes spawnBot/despawnBot/kit helpers).
 *   A Mixin @Invoker would be applied at game boot, so a changed VexBot would crash the whole game.
 *   Reflection touches nothing until used, is verified up-front by probe(), and degrades to a clear
 *   in-game error if VexBot is missing or its internals changed. VexBot's JAR is never modified, and
 *   no part of its spawn logic is copied: we call the real method.
 *
 * VexBot's method reads chances/kits from public static BotSettings fields rather than parameters.
 * To honour per-Orbital overrides we set those fields for the duration of ONE synchronous call on the
 * server thread and restore them in a finally block. VexBot's saved config is not meant to change;
 * see the SettingsPersistence note in spawn().
 */
public final class VexBotBridge {
	private static final Logger LOG = LoggerFactory.getLogger("nullorbital");
	public static final String TESTED_VERSION = "3.1.15+mc1.21.11";

	private static final AtomicBoolean BUSY = new AtomicBoolean(false);
	private static volatile Bound bound;
	private static volatile String failure = "VexBot bridge has not been probed yet.";
	private static volatile String vexbotVersion = "unknown";

	public record SpawnOutcome(int spawned, String error) {
		public static SpawnOutcome fail(String why) { return new SpawnOutcome(0, why); }
	}

	private record Bound(MethodHandle spawn, Predicate<CommandSourceStack> permission, Method kitEncode, Method saveSettings,
			Field jamatop, Field commander, Field special, Field commanderKit, Field specialKit, Field spokeKit,
			Field breakAfter, Field joinTeam, Field team, Field leader) {}

	private static final class KitProblem extends Exception {
		KitProblem(String m) { super(m); }
	}

	private VexBotBridge() {}

	public static String failureReason() { return failure; }
	public static String vexbotVersion() { return vexbotVersion; }
	public static boolean isReady() { return bound != null; }

	/** Verifies every VexBot member we rely on. Safe to call repeatedly. */
	public static synchronized boolean probe() {
		if (bound != null) return true;
		Optional<ModContainer> mc = FabricLoader.getInstance().getModContainer("vexbot");
		if (mc.isEmpty()) {
			failure = "VexBot is not installed (mod id 'vexbot'). Null Orbital is an addon and needs VexBot " + TESTED_VERSION + ".";
			return false;
		}
		vexbotVersion = mc.get().getMetadata().getVersion().getFriendlyString();
		ClassLoader cl = VexBotBridge.class.getClassLoader();
		try {
			Class<?> cmd = Class.forName("vexbot.command.VexBotCommand", false, cl);
			Method spawn = cmd.getDeclaredMethod("nullPortalSpawn", CommandSourceStack.class, Vec3.class, int.class, String.class);
			if (!Modifier.isStatic(spawn.getModifiers()) || spawn.getReturnType() != int.class) {
				throw new NoSuchMethodException("nullPortalSpawn is not 'static int'");
			}
			spawn.setAccessible(true);
			MethodHandle mh = MethodHandles.lookup().unreflect(spawn);

			Field permField = cmd.getDeclaredField("REQUIRES_GAMEMASTER");
			permField.setAccessible(true);
			@SuppressWarnings("unchecked")
			Predicate<CommandSourceStack> perm = (Predicate<CommandSourceStack>) permField.get(null);
			if (perm == null) throw new NoSuchFieldException("REQUIRES_GAMEMASTER is null");

			Class<?> bs = Class.forName("vexbot.BotSettings", false, cl);
			Field jam = field(bs, "nullPortalJamatopChance", double.class);
			Field com = field(bs, "nullPortalCommanderChance", double.class);
			Field spe = field(bs, "nullPortalSpecialChance", double.class);
			Field comKit = field(bs, "nullPortalCommanderKit", String.class);
			Field speKit = field(bs, "nullPortalSpecialKit", String.class);
			Field spoKit = field(bs, "nullPortalSpokeKit", String.class);
			Field brk = field(bs, "nullPortalBreakAfterSpawn", boolean.class);
			Field join = field(bs, "nullPortalJoinTeam", boolean.class);
			Field team = field(bs, "nullPortalTeam", String.class);
			Field leader = field(bs, "nullPortalLeader", String.class);

			Class<?> ksc = Class.forName("vexbot.kit.KitShareCodec", false, cl);
			Method enc = ksc.getMethod("encode", MinecraftServer.class, String.class);
			if (enc.getReturnType() != String.class || !Modifier.isStatic(enc.getModifiers())) throw new NoSuchMethodException("KitShareCodec.encode shape changed");

			Class<?> sp = Class.forName("vexbot.SettingsPersistence", false, cl);
			Method save = sp.getMethod("save", MinecraftServer.class);

			bound = new Bound(mh, perm, enc, save, jam, com, spe, comKit, speKit, spoKit, brk, join, team, leader);
			failure = null;
			if (!TESTED_VERSION.equals(vexbotVersion)) {
				LOG.warn("Null Orbital was verified against VexBot {} but found {}. All required members were located, so it will run, but re-test.", TESTED_VERSION, vexbotVersion);
			}
			LOG.info("VexBot {} bridge ready (VexBotCommand.nullPortalSpawn located).", vexbotVersion);
			return true;
		} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
			failure = "VexBot " + vexbotVersion + " is installed but its Null Portal internals do not match what Null Orbital was built for ("
					+ TESTED_VERSION + "): " + e.getClass().getSimpleName() + ": " + e.getMessage()
					+ ". Update Null Orbital, or use VexBot " + TESTED_VERSION + ".";
			LOG.error(failure, e);
			return false;
		}
	}

	private static Field field(Class<?> c, String name, Class<?> type) throws NoSuchFieldException {
		Field f = c.getDeclaredField(name);
		if (!Modifier.isStatic(f.getModifiers()) || f.getType() != type) {
			throw new NoSuchFieldException(c.getSimpleName() + "." + name + " is not 'static " + type.getSimpleName() + "'");
		}
		f.setAccessible(true);
		return f;
	}

	/** VexBot's own /vexbot nullportalspawn permission check; falls back to a conservative check if VexBot is unusable. */
	public static Predicate<CommandSourceStack> commandPermission() {
		return src -> {
			Bound b = bound;
			if (b != null) return b.permission().test(src);
			return src.permissions().hasPermission(Permissions.COMMANDS_MODERATOR);
		};
	}

	public static boolean hasPermission(CommandSourceStack src) {
		Bound b = bound;
		return b != null && b.permission().test(src);
	}

	/** Live value of a VexBot-owned Null Portal setting, for display only. */
	public static String liveValue(String key) {
		Bound b = bound;
		if (b == null) return "n/a";
		try {
			return switch (key) {
				case "commanderChance" -> String.valueOf(b.commander().getDouble(null));
				case "specialChance" -> String.valueOf(b.special().getDouble(null));
				case "jamatopChance" -> String.valueOf(b.jamatop().getDouble(null));
				case "commanderKit" -> kitLabel((String) b.commanderKit().get(null));
				case "specialKit" -> kitLabel((String) b.specialKit().get(null));
				case "spokeKit" -> kitLabel((String) b.spokeKit().get(null));
				case "breakPortalAfterSpawn" -> String.valueOf(b.breakAfter().getBoolean(null));
				case "leader" -> String.valueOf(b.leader().get(null));
				default -> "n/a";
			};
		} catch (IllegalAccessException e) {
			return "n/a";
		}
	}

	private static String kitLabel(String s) {
		return (s == null || s.isBlank()) ? "VexBot built-in default" : (s.length() > 24 ? s.substring(0, 24) + "..." : s);
	}

	/**
	 * Calls VexBot's real nullPortalSpawn. Must run on the server thread. The portal blocks themselves are
	 * built by VexBot inside that call.
	 */
	public static SpawnOutcome spawn(MinecraftServer server, CommandSourceStack source, Vec3 origin, OrbitalConfig cfg) {
		if (!probe()) return SpawnOutcome.fail(failure);
		Bound b = bound;
		if (!server.isSameThread()) return SpawnOutcome.fail("Null Orbital must be activated on the server thread.");
		if (!BUSY.compareAndSet(false, true)) return SpawnOutcome.fail("Another Null Orbital activation is still running.");

		List<Runnable> undo = new ArrayList<>();
		boolean overridden = false;
		try {
			OrbitalConfig.VexBotOverrides o = cfg.vexbotOverrides;

			// Resolve kits BEFORE touching anything, so a bad kit name aborts with nothing changed.
			String soldier = o.soldierKit == null ? "" : resolveKit(server, b, o.soldierKit, "soldierKit");
			String commanderKit = o.commanderKit == null ? null : resolveKit(server, b, o.commanderKit, "commanderKit");
			String specialKit = o.specialKit == null ? null : resolveKit(server, b, o.specialKit, "specialKit");
			String spokeKit = o.spokeKit == null ? null : resolveKit(server, b, o.spokeKit, "spokeKit");

			if (o.commanderChancePercent != null) { set(b.commander(), o.commanderChancePercent, undo); overridden = true; }
			if (o.specialChancePercent != null) { set(b.special(), o.specialChancePercent, undo); overridden = true; }
			if (o.jamatopChancePercent != null) { set(b.jamatop(), o.jamatopChancePercent, undo); overridden = true; }
			if (commanderKit != null) { set(b.commanderKit(), commanderKit, undo); overridden = true; }
			if (specialKit != null) { set(b.specialKit(), specialKit, undo); overridden = true; }
			if (spokeKit != null) { set(b.spokeKit(), spokeKit, undo); overridden = true; }
			if (o.breakPortalAfterSpawn != null) { set(b.breakAfter(), o.breakPortalAfterSpawn, undo); overridden = true; }

			int count = Math.max(1, Math.min(50, cfg.orbital.spawnCount));
			int spawned = (int) b.spawn().invoke(source, origin, count, soldier);
			return spawned > 0 ? new SpawnOutcome(spawned, null)
					: SpawnOutcome.fail("VexBot spawned no Nulls (spawn limit reached, name blocked, or kit problem). Check the server log.");
		} catch (KitProblem e) {
			return SpawnOutcome.fail(e.getMessage());
		} catch (Throwable t) {
			LOG.error("VexBot nullPortalSpawn invocation failed", t);
			return SpawnOutcome.fail("VexBot call failed: " + t);
		} finally {
			for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
			if (overridden) rewriteVexBotSaveIfItMayHaveBeenWritten(server, b);
			BUSY.set(false);
		}
	}

	/**
	 * VexBot calls SettingsPersistence.save(server) INSIDE nullPortalSpawn when nullPortalJoinTeam is on and a
	 * team name is set, and that file includes the nullPortal* fields. If that happened while our temporary
	 * overrides were active, they would have been written to VexBot's config file. After restoring the real
	 * values we save again so the file again holds VexBot's own values.
	 */
	private static void rewriteVexBotSaveIfItMayHaveBeenWritten(MinecraftServer server, Bound b) {
		try {
			boolean join = b.joinTeam().getBoolean(null);
			String team = (String) b.team().get(null);
			if (join && team != null && !team.isBlank()) {
				b.saveSettings().invoke(null, server);
			}
		} catch (IllegalAccessException | InvocationTargetException e) {
			LOG.error("Could not re-save VexBot settings after restoring them. Run any /vexbot nullportalconfig command to rewrite them.", e);
		}
	}

	private static void set(Field f, Object value, List<Runnable> undo) throws IllegalAccessException {
		Object old = f.get(null);
		f.set(null, value);
		undo.add(() -> {
			try {
				f.set(null, old);
			} catch (Throwable t) {
				LOG.error("FAILED to restore VexBot setting {} to {}", f.getName(), old, t);
			}
		});
	}

	private static String resolveKit(MinecraftServer server, Bound b, String raw, String what) throws KitProblem {
		String s = raw.strip();
		if (s.isEmpty()) return "";                                   // VexBot built-in default
		if (s.regionMatches(true, 0, "VBK", 0, 3)) return s;          // already a share code
		try {
			Object code = b.kitEncode().invoke(null, server, s);       // saved kit name -> share code (public VexBot API)
			if (code instanceof String c && !c.isBlank()) return c;
		} catch (InvocationTargetException | IllegalAccessException ignored) {
			// fall through to the error below
		}
		throw new KitProblem("Kit '" + s + "' (" + what + ") was not found among VexBot's saved kits and is not a VBK share code.");
	}
}
