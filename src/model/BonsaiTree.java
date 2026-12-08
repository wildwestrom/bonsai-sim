package model;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Random;

import sim.BonsaiStyle;
import sim.GrowthStrategy;

/**
 * Domain model of a procedural bonsai tree, holding its deterministic RNG,
 * growth strategy, physiological state, hierarchical branch structure, and
 * fast lookup collections.
 */
public class BonsaiTree implements Serializable {
	// Version stamp read via reflection by ObjectInputStream/ObjectOutputStream so
	// minor class edits don't break saved files.
	private static final long serialVersionUID = 1L;

	public static final double MIN_WATER = 0.0;
	public static final double MAX_WATER = 100.0;
	private static final double INITIAL_WATER = 80.0;
	private static final double BASE_EVAPORATION_RATE = 0.08;
	private static final double BRANCH_TRANSPIRATION_RATE = 0.0045;
	private static final double FOLIAGE_TRANSPIRATION_RATE = 0.0085;

	private final long seed;
	private final Random random;
	private BonsaiStyle style;
	private transient GrowthStrategy growth;
	private double ageHours;
	private double waterLevel;

	private final BranchNode root;
	private final HashMap<Integer, BranchNode> nodesById;
	private final ArrayList<BranchNode> allNodes;
	private int nextNodeId;

	// Creates and initializes a new bonsai tree with a deterministic seed and
	// style.
	public BonsaiTree(long seed, BonsaiStyle style) {
		if (style == null) {
			throw new IllegalArgumentException("BonsaiStyle cannot be null.");
		}
		this.seed = seed;
		this.random = new Random(seed);
		this.style = style;
		this.growth = style.createStrategy();
		this.ageHours = 0.0;
		this.waterLevel = INITIAL_WATER;
		this.nodesById = new HashMap<>();
		this.allNodes = new ArrayList<>();
		this.root = this.growth.createInitialRoot(this.random);
		this.nodesById.put(this.root.getId(), this.root);
		this.allNodes.add(this.root);
		this.nextNodeId = this.root.getId() + 1;
		this.growth.populateStarterBranches(this);
	}

	private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
		in.defaultReadObject();
		this.growth = style.createStrategy();
	}

	public long getSeed() {
		return seed;
	}

	public Random getRandom() {
		return random;
	}

	public BonsaiStyle getStyle() {
		return style;
	}

	public void setStyle(BonsaiStyle style) {
		if (style == null) {
			throw new IllegalArgumentException("BonsaiStyle cannot be null.");
		}
		this.style = style;
		this.growth = style.createStrategy();
	}

	public double getAgeHours() {
		return ageHours;
	}

	public double getWaterLevel() {
		return waterLevel;
	}

	public void addWater(double amount) {
		if (!Double.isNaN(amount) && amount > 0.0) {
			this.waterLevel = Math.max(MIN_WATER, Math.min(MAX_WATER, this.waterLevel + amount));
		}
	}

	public void fillWater() {
		this.waterLevel = MAX_WATER;
	}

	/**
	 * Advances tree physiology and biological growth by {@code dtHours}.
	 *
	 * @param dtHours      elapsed simulation hours for this step
	 * @param consumeWater whether soil water should evaporate/transpire during this
	 *                     step
	 */
	public void step(double dtHours, boolean consumeWater) {
		if (dtHours <= 0.0 || Double.isNaN(dtHours) || Double.isInfinite(dtHours)) {
			return;
		}

		double growthFactor = computeGrowthFactor();
		if (waterLevel > 0.0) {
			growth.growStep(this, dtHours, growthFactor);
			if (consumeWater) {
				double transpiration = getActiveBranchCount() * BRANCH_TRANSPIRATION_RATE
						+ getActiveFoliageCount() * FOLIAGE_TRANSPIRATION_RATE;
				double waterUsed = (BASE_EVAPORATION_RATE + transpiration) * dtHours * (0.25 + 0.75 * growthFactor);
				consumeWater(waterUsed);
			}
		}
		this.ageHours += dtHours;
	}

	private double computeGrowthFactor() {
		if (waterLevel <= 0.5) {
			return 0.0;
		}
		double normalized = Math.min(1.0, waterLevel / 65.0);
		return Math.sqrt(normalized);
	}

	private void consumeWater(double amount) {
		if (amount > 0.0) {
			this.waterLevel = Math.max(MIN_WATER, Math.min(MAX_WATER, this.waterLevel - amount));
		}
	}

	public BranchNode getRoot() {
		return root;
	}

	public BranchNode getNodeById(int id) {
		return nodesById.get(id);
	}

	// Adds a child branch or foliage node under the given parent.
	public BranchNode addChildNode(
			BranchNode parent,
			double length,
			double radius,
			double angleDeg,
			boolean isFoliage) {
		int id = nextNodeId++;
		BranchNode child = new BranchNode(
				id,
				parent.getId(),
				parent.getDepth() + 1,
				length,
				radius,
				angleDeg,
				isFoliage);
		parent.addChild(child);
		nodesById.put(id, child);
		allNodes.add(child);
		return child;
	}

	// Returns all non-pruned nodes in traversal order.
	public ArrayList<BranchNode> getActiveNodes() {
		ArrayList<BranchNode> active = new ArrayList<>();
		for (BranchNode node : allNodes) {
			if (!node.isPruned()) {
				active.add(node);
			}
		}
		return active;
	}

	/**
	 * Prunes the branch with the given ID and its entire subtree, then applies
	 * the active strategy's vigor shift to neighboring branches.
	 * The root trunk cannot be pruned.
	 *
	 * @param nodeId ID of the node to prune
	 * @return number of nodes newly marked as pruned, or 0 if not prunable
	 */
	public int prune(int nodeId) {
		BranchNode target = nodesById.get(nodeId);
		if (target == null || target.isRoot() || target.isPruned()) {
			return 0;
		}

		int newlyPruned = 0;
		Deque<BranchNode> stack = new ArrayDeque<>();
		stack.push(target);
		while (!stack.isEmpty()) {
			BranchNode current = stack.pop();
			if (!current.isPruned()) {
				current.setPruned(true);
				newlyPruned++;
			}
			for (BranchNode child : current.getChildren()) {
				stack.push(child);
			}
		}
		growth.applyPruningVigorShift(this, target);
		return newlyPruned;
	}

	public int getActiveBranchCount() {
		return countNodes(n -> !n.isPruned() && !n.isFoliage());
	}

	public int getActiveFoliageCount() {
		return countNodes(n -> !n.isPruned() && n.isFoliage());
	}

	public int getPrunedNodeCount() {
		return countNodes(BranchNode::isPruned);
	}

	private int countNodes(java.util.function.Predicate<BranchNode> filter) {
		int count = 0;
		for (BranchNode node : allNodes) {
			if (filter.test(node)) {
				count++;
			}
		}
		return count;
	}

	public int getMaxActiveDepth() {
		int maxDepth = 0;
		for (BranchNode node : allNodes) {
			if (!node.isPruned() && node.getDepth() > maxDepth) {
				maxDepth = node.getDepth();
			}
		}
		return maxDepth;
	}
}
