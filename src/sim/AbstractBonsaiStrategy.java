package sim;

import java.util.ArrayList;
import java.util.Random;

import model.BonsaiTree;
import model.BranchNode;

/**
 * Shared growth, branching, taper enforcement, and pruning vigor logic
 * for procedural bonsai strategies. Subclasses provide style-specific
 * geometry parameters and branching angles.
 */
public abstract class AbstractBonsaiStrategy implements GrowthStrategy {
	protected static final int MAX_DEPTH = 6;
	protected static final int MAX_ACTIVE_NODES = 220;

	private static final double WOOD_ELONGATION_RATE = 0.022;
	private static final double FOLIAGE_ELONGATION_RATE = 0.031;
	private static final double WOOD_THICKENING_RATE = 0.014;
	private static final double FOLIAGE_THICKENING_RATE = 0.027;
	private static final double BRANCH_LENGTH_THRESHOLD = 0.51;
	private static final double BACK_BUDDING_MULTIPLIER = 1.48;
	private static final double FOLIAGE_CHANCE_AT_DEPTH_4 = 0.59;
	private static final double CHILD_LENGTH_RATIO_BASE = 0.37;
	private static final double CHILD_RADIUS_RATIO = 0.64;
	private static final double INHERITED_VIGOR_FACTOR = 0.62;
	private static final double PARENT_VIGOR_BOOST = 0.52;
	private static final double SIBLING_VIGOR_BOOST = 0.37;
	private static final double MIN_ACTIVE_ANGLE_SEPARATION_DEG = 18.0;
	private static final double MIN_PRUNED_ANGLE_SEPARATION_DEG = 26.0;
	private static final int ANGLE_CANDIDATE_ATTEMPTS = 24;

	private final double[] maxLengthByDepth;
	private final double foliageMaxLength;
	private final double[] maxRadiusByDepth;
	private final double foliageMaxRadius;
	private final int[] maxChildrenByDepth;

	protected AbstractBonsaiStrategy(
			double trunkMaxLength,
			double tipMaxLength,
			double foliageMaxLength,
			double trunkMaxRadius,
			double tipMaxRadius,
			double foliageMaxRadius,
			int trunkMaxChildren,
			int canopyMaxChildren,
			int tipMaxChildren) {
		this.maxLengthByDepth = computeExponentialTaper(trunkMaxLength, tipMaxLength, MAX_DEPTH);
		this.foliageMaxLength = validatePositive("foliageMaxLength", foliageMaxLength);
		this.maxRadiusByDepth = computeExponentialTaper(trunkMaxRadius, tipMaxRadius, MAX_DEPTH);
		this.foliageMaxRadius = validatePositive("foliageMaxRadius", foliageMaxRadius);
		this.maxChildrenByDepth = computeMaxChildrenByDepth(
				trunkMaxChildren, canopyMaxChildren, tipMaxChildren, MAX_DEPTH);
	}

	private static double[] computeExponentialTaper(double trunkMax, double tipMax, int depthCount) {
		validatePositive("trunkMax", trunkMax);
		validatePositive("tipMax", tipMax);
		if (depthCount < 1) {
			throw new IllegalArgumentException("depthCount must be at least 1.");
		}
		double[] values = new double[depthCount];
		if (depthCount == 1) {
			values[0] = trunkMax;
			return values;
		}
		double ratio = tipMax / trunkMax;
		for (int depth = 0; depth < depthCount; depth++) {
			if (depth == depthCount - 1) {
				values[depth] = tipMax;
			} else {
				double t = (double) depth / (depthCount - 1);
				values[depth] = trunkMax * Math.pow(ratio, t);
			}
		}
		return values;
	}

	private static int[] computeMaxChildrenByDepth(
			int trunkMaxChildren,
			int canopyMaxChildren,
			int tipMaxChildren,
			int depthCount) {
		if (trunkMaxChildren < 1 || canopyMaxChildren < 1 || tipMaxChildren < 1) {
			throw new IllegalArgumentException("Max children counts must be at least 1.");
		}
		if (depthCount < 1) {
			throw new IllegalArgumentException("depthCount must be at least 1.");
		}
		int[] values = new int[depthCount];
		if (depthCount == 1) {
			values[0] = trunkMaxChildren;
			return values;
		}
		for (int depth = 0; depth < depthCount; depth++) {
			double t = (double) depth / (depthCount - 1);
			double baseline = trunkMaxChildren + (tipMaxChildren - trunkMaxChildren) * t;
			double arch = Math.sin(Math.PI * t);
			int count = (int) Math.round(baseline + (canopyMaxChildren - baseline) * arch);
			values[depth] = Math.max(1, count);
		}
		return values;
	}

	private static double validatePositive(String name, double value) {
		if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
			throw new IllegalArgumentException(name + " must be a positive finite number: " + value);
		}
		return value;
	}

	@Override
	public void growStep(BonsaiTree tree, double dtHours, double waterFactor) {
		if (dtHours <= 0.0 || waterFactor <= 0.001) {
			return;
		}

		Random rng = tree.getRandom();
		ArrayList<BranchNode> snapshot = new ArrayList<>(tree.getActiveNodes());
		int activeCount = snapshot.size();

		for (BranchNode node : snapshot) {
			if (node.isPruned()) {
				continue;
			}

			double vigor = node.getVigor();
			int depth = node.getDepth();

			// 1. Segment elongation toward depth-appropriate target length
			double targetLength = maxLengthForDepth(depth, node.isFoliage());
			if (node.getLength() < targetLength) {
				double rate = node.isFoliage() ? FOLIAGE_ELONGATION_RATE : WOOD_ELONGATION_RATE;
				double delta = (targetLength - node.getLength()) * rate * waterFactor * vigor * dtHours;
				node.setLength(Math.min(targetLength, node.getLength() + delta));
			}

			// 2. Radial thickening (stronger at trunk/lower branches for bonsai taper)
			double targetRadius = maxRadiusForDepth(depth, node.isFoliage());
			if (node.getRadius() < targetRadius) {
				double rRate = node.isFoliage() ? FOLIAGE_THICKENING_RATE : WOOD_THICKENING_RATE;
				double deltaR = (targetRadius - node.getRadius()) * rRate * waterFactor * vigor * dtHours;
				node.setRadius(Math.min(targetRadius, node.getRadius() + deltaR));
			}

			// 3. Controlled branching & foliage bud emergence
			if (!node.isFoliage()
					&& depth < MAX_DEPTH
					&& activeCount < MAX_ACTIVE_NODES
					&& node.getLength() >= targetLength * BRANCH_LENGTH_THRESHOLD) {
				int maxChildren = maxChildrenByDepth[Math.min(depth, maxChildrenByDepth.length - 1)];
				int activeChildren = node.getActiveChildCount();
				if (activeChildren < maxChildren) {
					double baseProb = (depth <= 2 ? 0.054 : 0.043) * waterFactor * vigor * dtHours;
					if (node.getChildren().size() > activeChildren) {
						baseProb *= BACK_BUDDING_MULTIPLIER;
					}
					if (rng.nextDouble() < Math.min(0.65, baseProb)) {
						spawnChild(tree, node, rng);
						activeCount++;
					}
				}
			}

			// 4. Gradually relax elevated pruning vigor back toward baseline 1.0
			if (vigor > 1.0) {
				node.setVigor(Math.max(1.0, vigor - 0.008 * dtHours));
			}
		}

		enforceTaper(tree.getRoot());
	}

	private void spawnChild(BonsaiTree tree, BranchNode parent, Random rng) {
		int nextDepth = parent.getDepth() + 1;
		boolean makeFoliage = (nextDepth >= MAX_DEPTH)
				|| (nextDepth >= 4 && rng.nextDouble() < FOLIAGE_CHANCE_AT_DEPTH_4)
				|| (nextDepth == 3 && parent.getActiveChildCount() >= 2 && rng.nextDouble() < 0.35);

		double angleDeg = resolveChildAngle(parent, nextDepth, rng);
		double initLength = makeFoliage
				? (8.0 + rng.nextDouble() * 5.0)
				: Math.max(8.0, parent.getLength() * (CHILD_LENGTH_RATIO_BASE + rng.nextDouble() * 0.14));
		double initRadius = makeFoliage
				? (4.5 + rng.nextDouble() * 2.5)
				: Math.max(0.9, parent.getRadius() * CHILD_RADIUS_RATIO);

		BranchNode child = tree.addChildNode(parent, initLength, initRadius, angleDeg, makeFoliage);
		if (parent.getVigor() > 1.05) {
			child.setVigor(1.0 + (parent.getVigor() - 1.0) * INHERITED_VIGOR_FACTOR);
		}
	}

	private double enforceTaper(BranchNode node) {
		if (node == null || node.isPruned()) {
			return 0.0;
		}
		if (node.isFoliage()) {
			return node.getRadius() * 0.25;
		}
		double maxChildRadius = 0.0;
		for (BranchNode child : node.getChildren()) {
			double r = enforceTaper(child);
			if (!child.isFoliage() && r > maxChildRadius) {
				maxChildRadius = r;
			}
		}
		double minParentRadius = maxChildRadius * 1.15;
		if (node.getRadius() < minParentRadius) {
			node.setRadius(minParentRadius);
		}
		return node.getRadius();
	}

	@Override
	public void applyPruningVigorShift(BonsaiTree tree, BranchNode prunedNode) {
		BranchNode parent = tree.getNodeById(prunedNode.getParentId());
		if (parent == null) {
			return;
		}

		parent.setVigor(parent.getVigor() + PARENT_VIGOR_BOOST);
		for (BranchNode sibling : parent.getChildren()) {
			if (!sibling.isPruned() && sibling.getId() != prunedNode.getId()) {
				sibling.setVigor(sibling.getVigor() + SIBLING_VIGOR_BOOST);
			}
		}

		BranchNode grandparent = tree.getNodeById(parent.getParentId());
		if (grandparent != null && !grandparent.isPruned()) {
			grandparent.setVigor(grandparent.getVigor() + 0.20);
		}
	}

	private double maxLengthForDepth(int depth, boolean isFoliage) {
		return isFoliage ? foliageMaxLength : maxLengthByDepth[Math.min(depth, maxLengthByDepth.length - 1)];
	}

	private double maxRadiusForDepth(int depth, boolean isFoliage) {
		return isFoliage ? foliageMaxRadius : maxRadiusByDepth[Math.min(depth, maxRadiusByDepth.length - 1)];
	}

	private double resolveChildAngle(BranchNode parent, int nextDepth, Random rng) {
		double preferred = chooseChildAngle(parent, nextDepth, rng);
		if (parent.getChildren().isEmpty() || hasSufficientClearance(parent, preferred)) {
			return preferred;
		}

		double minAngle = minChildAngleDeg(nextDepth);
		double maxAngle = maxChildAngleDeg(nextDepth);
		double bestAngle = preferred;
		double bestClearance = computeAngleClearance(parent, preferred);

		for (int attempt = 0; attempt < ANGLE_CANDIDATE_ATTEMPTS; attempt++) {
			double candidate = minAngle + rng.nextDouble() * (maxAngle - minAngle);
			if (hasSufficientClearance(parent, candidate)) {
				return candidate;
			}
			double clearance = computeAngleClearance(parent, candidate);
			if (clearance > bestClearance) {
				bestClearance = clearance;
				bestAngle = candidate;
			}
		}
		return bestAngle;
	}

	private boolean hasSufficientClearance(BranchNode parent, double candidateAngle) {
		for (BranchNode existing : parent.getChildren()) {
			double minRequired = existing.isPruned()
					? MIN_PRUNED_ANGLE_SEPARATION_DEG
					: MIN_ACTIVE_ANGLE_SEPARATION_DEG;
			if (Math.abs(candidateAngle - existing.getAngleDeg()) < minRequired) {
				return false;
			}
		}
		return true;
	}

	private double computeAngleClearance(BranchNode parent, double candidateAngle) {
		double minClearance = Double.POSITIVE_INFINITY;
		for (BranchNode existing : parent.getChildren()) {
			double dist = Math.abs(candidateAngle - existing.getAngleDeg());
			if (dist < minClearance) {
				minClearance = dist;
			}
		}
		return minClearance;
	}

	protected double minChildAngleDeg(int nextDepth) {
		if (nextDepth <= 1) {
			return -48.0;
		}
		if (nextDepth == 2) {
			return -65.0;
		}
		if (nextDepth <= 4) {
			return -70.0;
		}
		return -75.0;
	}

	protected double maxChildAngleDeg(int nextDepth) {
		return -minChildAngleDeg(nextDepth);
	}

	protected abstract double chooseChildAngle(BranchNode parent, int nextDepth, Random rng);
}
