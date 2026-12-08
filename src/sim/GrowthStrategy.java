package sim;

import java.util.Random;

import model.BonsaiTree;
import model.BranchNode;

/**
 * Strategy interface defining how a bonsai style initializes, grows, and
 * responds to pruning.
 */
public interface GrowthStrategy {

	/**
	 * Creates the initial root trunk node for a freshly constructed tree.
	 */
	BranchNode createInitialRoot(Random rng);

	/**
	 * Populates a freshly constructed {@link BonsaiTree} with its initial starter
	 * shoots off the root.
	 */
	void populateStarterBranches(BonsaiTree tree);

	/**
	 * Advances biological growth for one simulation sub-step.
	 *
	 * @param tree        the bonsai tree to update
	 * @param dtHours     elapsed simulation hours for this step
	 * @param growthFactor hydration multiplier in [0.0, 1.0]
	 */
	void growStep(BonsaiTree tree, double dtHours, double growthFactor);

	/**
	 * Redistributes growth vigor after a branch and its subtree have been pruned.
	 *
	 * @param tree       the bonsai tree
	 * @param prunedNode the root node of the pruned subtree
	 */
	void applyPruningVigorShift(BonsaiTree tree, BranchNode prunedNode);
}
