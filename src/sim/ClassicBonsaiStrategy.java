package sim;

import java.util.Random;

import model.BonsaiTree;
import model.BranchNode;

/**
 * Informal Upright (Moyogi) bonsai growth strategy featuring a gently sinuous
 * trunk,
 * alternating lateral branches, natural taper, and layered canopy foliage pads.
 */
public class ClassicBonsaiStrategy extends AbstractBonsaiStrategy {
	private static final double TRUNK_MAX_LENGTH = 64.0;
	private static final double TIP_MAX_LENGTH = 20.0;
	private static final double FOLIAGE_MAX_LENGTH = 16.0;
	private static final double TRUNK_MAX_RADIUS = 14.5;
	private static final double TIP_MAX_RADIUS = 2.0;
	private static final double FOLIAGE_MAX_RADIUS = 14.0;
	private static final int TRUNK_MAX_CHILDREN = 2;
	private static final int CANOPY_MAX_CHILDREN = 3;
	private static final int TIP_MAX_CHILDREN = 2;

	public ClassicBonsaiStrategy() {
		super(
				TRUNK_MAX_LENGTH, TIP_MAX_LENGTH, FOLIAGE_MAX_LENGTH,
				TRUNK_MAX_RADIUS, TIP_MAX_RADIUS, FOLIAGE_MAX_RADIUS,
				TRUNK_MAX_CHILDREN, CANOPY_MAX_CHILDREN, TIP_MAX_CHILDREN);
	}

	@Override
	public BranchNode createInitialRoot(Random rng) {
		double baseAngle = (rng.nextDouble() - 0.5) * 14.0;
		return BranchNode.createRoot(34.0, 5.8, baseAngle);
	}

	@Override
	public void populateStarterBranches(BonsaiTree tree) {
		Random rng = tree.getRandom();
		BranchNode root = tree.getRoot();

		double curveSign = root.getAngleDeg() >= 0 ? -1.0 : 1.0;
		double midAngle = curveSign * (12.0 + rng.nextDouble() * 10.0);
		BranchNode midTrunk = tree.addChildNode(root, 24.0, 4.1, midAngle, false);

		tree.addChildNode(midTrunk, 14.0, 2.2, -32.0 - rng.nextDouble() * 12.0, false);
		tree.addChildNode(midTrunk, 15.0, 2.4, 24.0 + rng.nextDouble() * 14.0, false);
	}

	@Override
	protected double chooseChildAngle(BranchNode parent, int nextDepth, Random rng) {
		double angleSum = 0.0;
		int activeCount = 0;
		for (BranchNode existing : parent.getChildren()) {
			if (!existing.isPruned()) {
				angleSum += existing.getAngleDeg();
				activeCount++;
			}
		}

		if (nextDepth == 1) {
			double sign = parent.getAngleDeg() >= 0 ? -1.0 : 1.0;
			return sign * (14.0 + rng.nextDouble() * 14.0);
		}

		double spread = nextDepth <= 2 ? 34.0 : (nextDepth <= 4 ? 38.0 : 44.0);
		if (activeCount == 0) {
			return (rng.nextDouble() - 0.5) * spread * 1.4;
		}
		double side = angleSum > 4.0 ? -1.0 : (angleSum < -4.0 ? 1.0 : (rng.nextBoolean() ? 1.0 : -1.0));
		return side * (spread * 0.55 + rng.nextDouble() * spread * 0.65);
	}
}
