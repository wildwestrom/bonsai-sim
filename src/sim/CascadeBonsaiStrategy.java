package sim;

import java.util.Random;

import model.BonsaiTree;
import model.BranchNode;

/**
 * Cascade (Kengai) bonsai growth strategy where the main trunk arches sharply
 * over the pot rim and flows downward with counter-balanced crown and tiered
 * foliage pads.
 */
public class CascadeBonsaiStrategy extends AbstractBonsaiStrategy {
	private static final double TRUNK_MAX_LENGTH = 48.0;
	private static final double TIP_MAX_LENGTH = 22.0;
	private static final double FOLIAGE_MAX_LENGTH = 15.0;
	private static final double TRUNK_MAX_RADIUS = 13.8;
	private static final double TIP_MAX_RADIUS = 2.0;
	private static final double FOLIAGE_MAX_RADIUS = 13.5;
	private static final int TRUNK_MAX_CHILDREN = 2;
	private static final int CANOPY_MAX_CHILDREN = 3;
	private static final int TIP_MAX_CHILDREN = 2;

	public CascadeBonsaiStrategy() {
		super(
				TRUNK_MAX_LENGTH, TIP_MAX_LENGTH, FOLIAGE_MAX_LENGTH,
				TRUNK_MAX_RADIUS, TIP_MAX_RADIUS, FOLIAGE_MAX_RADIUS,
				TRUNK_MAX_CHILDREN, CANOPY_MAX_CHILDREN, TIP_MAX_CHILDREN);
	}

	@Override
	public BranchNode createInitialRoot(Random rng) {
		return BranchNode.createRoot(28.0, 5.6, 14.0 + rng.nextDouble() * 8.0);
	}

	@Override
	public void populateStarterBranches(BonsaiTree tree) {
		Random rng = tree.getRandom();
		BranchNode root = tree.getRoot();

		BranchNode cascadeShoulder = tree.addChildNode(root, 24.0, 4.2, 58.0 + rng.nextDouble() * 14.0, false);
		tree.addChildNode(root, 16.0, 2.4, -34.0 - rng.nextDouble() * 10.0, false);
		tree.addChildNode(cascadeShoulder, 18.0, 2.9, 38.0 + rng.nextDouble() * 14.0, false);
	}

	@Override
	protected double chooseChildAngle(BranchNode parent, int nextDepth, Random rng) {
		int activeChildren = parent.getActiveChildCount();
		if (nextDepth == 1) {
			return activeChildren == 0 ? (58.0 + rng.nextDouble() * 14.0) : (-32.0 - rng.nextDouble() * 12.0);
		}
		if (nextDepth == 2) {
			return activeChildren == 0
					? (24.0 + rng.nextDouble() * 18.0)
					: (-28.0 - rng.nextDouble() * 22.0);
		}
		double sign = (activeChildren % 2 == 0) ? 1.0 : -1.0;
		double bias = (nextDepth <= 4) ? 10.0 : -6.0;
		return bias + sign * (18.0 + rng.nextDouble() * 24.0);
	}

	@Override
	protected double minChildAngleDeg(int nextDepth) {
		if (nextDepth <= 1) {
			return -62.0;
		} else if (nextDepth == 2) {
			return -68.0;
		} else {
			return -72.0;
		}
	}

	@Override
	protected double maxChildAngleDeg(int nextDepth) {
		if (nextDepth <= 1) {
			return 84.0;
		} else if (nextDepth == 2) {
			return 72.0;
		} else {
			return 75.0;
		}
	}
}
