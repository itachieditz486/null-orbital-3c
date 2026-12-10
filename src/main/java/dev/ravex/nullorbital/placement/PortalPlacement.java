package dev.ravex.nullorbital.placement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import dev.ravex.nullorbital.config.OrbitalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Finds where to ask VexBot to build its portal.
 *
 * Geometry is dictated by VexBot's private buildNetherPortal (verified in its bytecode): relative to the
 * origin block O the frame occupies x = 0..3, y = 0..4 at z = 0 (obsidian ring, 2x3 portal inside), and
 * Nulls are spawned at (O.x + 1.5, O.y + 1, O.z + 1.5). VexBot does NOT check what it overwrites, so this
 * class does that check; nothing here builds anything.
 */
public final class PortalPlacement {
	public static final int WIDTH = 4;
	public static final int HEIGHT = 5;

	public record Result(BlockPos origin, Vec3 callPos, String error) {
		static Result ok(BlockPos o) { return new Result(o, new Vec3(o.getX() + 0.5, o.getY(), o.getZ() + 0.5), null); }
		static Result fail(String why) { return new Result(null, null, why); }
	}

	public record Saved(BlockPos pos, BlockState state) {}

	private PortalPlacement() {}

	public static Result find(ServerLevel level, ServerPlayer player, OrbitalConfig cfg) {
		OrbitalConfig.Placement pc = cfg.placement;
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0F).scale(pc.maxTargetDistance));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return Result.fail("Aim at a block within " + (int) pc.maxTargetDistance + " blocks.");
		}
		BlockPos stand0 = hit.getBlockPos().relative(hit.getDirection());

		int r = pc.searchRadius;
		List<int[]> offsets = new ArrayList<>();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) offsets.add(new int[] { dx, dy, dz });
			}
		}
		offsets.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[2] * a[2] + 2 * a[1] * a[1]));

		for (int[] off : offsets) {
			BlockPos stand = stand0.offset(off[0], off[1], off[2]);
			// stand = the cell the Nulls land in. Frame origin: bottom-left of the 4x5 frame, one block behind it.
			BlockPos origin = new BlockPos(stand.getX() - 1, stand.getY(), stand.getZ() - 1);
			if (valid(level, player, origin, stand, pc)) return Result.ok(origin);
		}
		return Result.fail("No safe spot for the portal near where you aimed (needs a free "
				+ WIDTH + "x" + HEIGHT + " area; policy " + pc.blockPolicy + "). Try an open, flat area.");
	}

	private static boolean valid(ServerLevel level, ServerPlayer player, BlockPos origin, BlockPos stand, OrbitalConfig.Placement pc) {
		// 1) portal footprint 4x5 at z = origin.z
		for (int a = 0; a < WIDTH; a++) {
			for (int b = 0; b < HEIGHT; b++) {
				BlockPos p = origin.offset(a, b, 0);
				if (!usable(level, p)) return false;
				if (!replaceable(level, p, level.getBlockState(p), pc.blockPolicy)) return false;
			}
		}
		// 2) column the Nulls spawn and fall through must be open (no suffocation, no fluid)
		for (int h = 0; h <= 2; h++) {
			BlockPos p = stand.above(h);
			if (!usable(level, p)) return false;
			BlockState s = level.getBlockState(p);
			if (!s.getCollisionShape(level, p).isEmpty() || !s.getFluidState().isEmpty()) return false;
		}
		// 3) support: something solid under the spawn column and under most of the frame's bottom row
		if (pc.requireFloor) {
			BlockPos floor = stand.below();
			if (!usable(level, floor) || !level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) return false;
			int sturdy = 0;
			for (int a = 0; a < WIDTH; a++) {
				BlockPos p = origin.offset(a, -1, 0);
				if (usable(level, p) && level.getBlockState(p).isFaceSturdy(level, p, Direction.UP)) sturdy++;
			}
			if (sturdy < 2) return false;
		}
		// 4) not on top of the player
		double min = pc.minDistanceFromPlayer;
		return player.position().distanceToSqr(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5) >= min * min;
	}

	/** In the world, inside the border and in an ALREADY LOADED chunk (never force-loads chunks). */
	private static boolean usable(ServerLevel level, BlockPos p) {
		return level.isInWorldBounds(p) && level.hasChunkAt(p) && level.getWorldBorder().isWithinBounds(p);
	}

	private static boolean replaceable(ServerLevel level, BlockPos p, BlockState s, OrbitalConfig.BlockPolicy policy) {
		if (!s.getFluidState().isEmpty()) return false;
		if (s.isAir() || s.canBeReplaced()) return true;
		if (policy == OrbitalConfig.BlockPolicy.AIR_ONLY) return false;
		return !s.hasBlockEntity() && s.getDestroySpeed(level, p) >= 0.0F;
	}

	/** Remembers the 4x5 footprint so a failed activation can put the world back exactly as it was. */
	public static List<Saved> snapshot(ServerLevel level, BlockPos origin) {
		List<Saved> out = new ArrayList<>(WIDTH * HEIGHT);
		for (int a = 0; a < WIDTH; a++) {
			for (int b = 0; b < HEIGHT; b++) {
				BlockPos p = origin.offset(a, b, 0);
				out.add(new Saved(p, level.getBlockState(p)));
			}
		}
		return out;
	}

	public static void restore(ServerLevel level, List<Saved> saved) {
		for (Saved s : saved) level.setBlock(s.pos(), s.state(), 3);
	}
}
