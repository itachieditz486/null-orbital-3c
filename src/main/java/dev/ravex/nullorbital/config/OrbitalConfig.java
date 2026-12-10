package dev.ravex.nullorbital.config;

import java.util.ArrayList;
import java.util.List;

/**
 * config/nullorbital.json
 *
 * OWNERSHIP
 *  - orbital / placement / effects : owned by THIS addon.
 *  - vexbotOverrides               : OPTIONAL per-use overrides of settings that VexBot owns
 *                                    (Null Portal chances, kits, break-after-spawn).
 *                                    null  = inherit VexBot's own current value (recommended default).
 *                                    A value = applied for ONE Orbital activation only, then VexBot's
 *                                    own value is restored. VexBot's saved config is never changed.
 */
public final class OrbitalConfig {

	public String _info = "Null Orbital config. Sections orbital/placement/effects belong to this addon. "
			+ "vexbotOverrides are OPTIONAL per-use overrides of VexBot-owned settings: null = inherit VexBot's value. "
			+ "Chances are percent 0-100. Kits: a saved VexBot kit name or a VBK share code; \"\" = VexBot built-in default; null = inherit.";

	public int configVersion = 1;

	public Orbital orbital = new Orbital();
	public VexBotOverrides vexbotOverrides = new VexBotOverrides();
	public Placement placement = new Placement();
	public Effects effects = new Effects();

	/** ADDON-OWNED. */
	public static final class Orbital {
		/** Nulls requested per use. VexBot's own command allows 1..50, so that is the clamp. */
		public int spawnCount = 10;
		/** Uses for items created with /nullorbital give. Default 1 = exactly one use. */
		public int uses = 1;
		/** If true, the player must pass VexBot's own permission check (same one /vexbot nullportalspawn uses). */
		public boolean requireVexBotPermission = true;
		/** Anti double-activation guard, in server ticks. */
		public int useCooldownTicks = 20;
		public boolean consumeInCreative = true;
	}

	/** VEXBOT-OWNED values, optionally overridden for one activation. null = inherit. */
	public static final class VexBotOverrides {
		public Double commanderChancePercent = null;
		public Double specialChancePercent = null;
		public Double jamatopChancePercent = null;
		/** Soldier kit is a parameter of VexBot's spawn call (not a global VexBot setting). null/"" = VexBot built-in default. */
		public String soldierKit = null;
		public String commanderKit = null;
		public String specialKit = null;
		/** Only used by VexBot when its nullPortalLeader is set to "spoke". */
		public String spokeKit = null;
		public Boolean breakPortalAfterSpawn = null;
	}

	public enum BlockPolicy {
		/** Portal footprint must already be air / replaceable (grass, snow layer...). Never destroys terrain. */
		AIR_ONLY,
		/** May also replace ordinary terrain, but never block entities (chests...) or unbreakable blocks. */
		CLEAR_TERRAIN
	}

	public enum ParticleKind { PORTAL, REVERSE_PORTAL, END_ROD, SOUL_FIRE_FLAME }

	/** ADDON-OWNED. VexBot's portal geometry itself (4x5 frame, 2x3 portal) is fixed by VexBot. */
	public static final class Placement {
		public double maxTargetDistance = 64.0;
		public double minDistanceFromPlayer = 3.0;
		/** How far from the aimed spot the addon may search for a valid footprint. */
		public int searchRadius = 4;
		public BlockPolicy blockPolicy = BlockPolicy.AIR_ONLY;
		public boolean requireFloor = true;
	}

	/** ADDON-OWNED cosmetics, played after VexBot has spawned the Nulls. */
	public static final class Effects {
		public boolean particles = true;
		public ParticleKind particleType = ParticleKind.PORTAL;
		public int particleCount = 150;
		public boolean sound = true;
		public boolean chatMessage = true;
	}

	/** Clamps/repairs values in place. Returns human-readable notes for everything it changed. */
	public List<String> sanitize() {
		List<String> n = new ArrayList<>();
		if (orbital == null) { orbital = new Orbital(); n.add("orbital missing -> defaults"); }
		if (vexbotOverrides == null) { vexbotOverrides = new VexBotOverrides(); n.add("vexbotOverrides missing -> defaults"); }
		if (placement == null) { placement = new Placement(); n.add("placement missing -> defaults"); }
		if (effects == null) { effects = new Effects(); n.add("effects missing -> defaults"); }

		orbital.spawnCount = clamp(orbital.spawnCount, 1, 50, "orbital.spawnCount", n);
		orbital.uses = clamp(orbital.uses, 1, 1000, "orbital.uses", n);
		orbital.useCooldownTicks = clamp(orbital.useCooldownTicks, 0, 1200, "orbital.useCooldownTicks", n);

		vexbotOverrides.commanderChancePercent = pct(vexbotOverrides.commanderChancePercent, "vexbotOverrides.commanderChancePercent", n);
		vexbotOverrides.specialChancePercent = pct(vexbotOverrides.specialChancePercent, "vexbotOverrides.specialChancePercent", n);
		vexbotOverrides.jamatopChancePercent = pct(vexbotOverrides.jamatopChancePercent, "vexbotOverrides.jamatopChancePercent", n);

		placement.maxTargetDistance = clamp(placement.maxTargetDistance, 4.0, 256.0, "placement.maxTargetDistance", n);
		placement.minDistanceFromPlayer = clamp(placement.minDistanceFromPlayer, 0.0, 64.0, "placement.minDistanceFromPlayer", n);
		placement.searchRadius = clamp(placement.searchRadius, 0, 8, "placement.searchRadius", n);
		if (placement.blockPolicy == null) { placement.blockPolicy = BlockPolicy.AIR_ONLY; n.add("placement.blockPolicy invalid -> AIR_ONLY"); }

		effects.particleCount = clamp(effects.particleCount, 0, 2000, "effects.particleCount", n);
		if (effects.particleType == null) { effects.particleType = ParticleKind.PORTAL; n.add("effects.particleType invalid -> PORTAL"); }
		return n;
	}

	private static int clamp(int v, int lo, int hi, String name, List<String> n) {
		int r = Math.max(lo, Math.min(hi, v));
		if (r != v) n.add(name + " " + v + " -> " + r + " (allowed " + lo + ".." + hi + ")");
		return r;
	}

	private static double clamp(double v, double lo, double hi, String name, List<String> n) {
		double r = Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
		if (r != v) n.add(name + " " + v + " -> " + r + " (allowed " + lo + ".." + hi + ")");
		return r;
	}

	private static Double pct(Double v, String name, List<String> n) {
		if (v == null) return null;
		return clamp(v, 0.0, 100.0, name, n);
	}
}
