package dev.ravex.nullorbital.effects;

import dev.ravex.nullorbital.config.OrbitalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;

/** Cosmetic extras played AFTER VexBot has built the portal and spawned the Nulls. VexBot's own portal blocks are untouched. */
public final class OrbitalEffects {
	/** Vanilla level event 1032: nether portal travel sound (played quietly for nearby players). */
	private static final int LEVEL_EVENT_PORTAL_SOUND = 1032;

	private OrbitalEffects() {}

	public static void play(ServerLevel level, BlockPos origin, OrbitalConfig.Effects fx) {
		if (fx.particles && fx.particleCount > 0) {
			ParticleOptions p = switch (fx.particleType) {
				case PORTAL -> ParticleTypes.PORTAL;
				case REVERSE_PORTAL -> ParticleTypes.REVERSE_PORTAL;
				case END_ROD -> ParticleTypes.END_ROD;
				case SOUL_FIRE_FLAME -> ParticleTypes.SOUL_FIRE_FLAME;
			};
			level.sendParticles(p, origin.getX() + 2.0, origin.getY() + 2.5, origin.getZ() + 0.5,
					fx.particleCount, 1.2, 1.8, 0.4, 0.3);
		}
		if (fx.sound) {
			level.levelEvent(LEVEL_EVENT_PORTAL_SOUND, new BlockPos(origin.getX() + 2, origin.getY() + 1, origin.getZ()), 0);
		}
	}
}
