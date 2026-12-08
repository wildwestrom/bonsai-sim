package model;

import java.io.Serializable;
import java.util.ArrayList;

/**
 * Represents a single structural segment or foliage bud in a procedural bonsai
 * tree.
 */
public class BranchNode implements Serializable {
	// Version stamp read via reflection by ObjectInputStream/ObjectOutputStream so
	// minor class edits don't break saved files.
	private static final long serialVersionUID = 1L;

	private final int id;
	private final int parentId;
	private final ArrayList<BranchNode> children;
	private final int depth;

	private double length;
	private double radius;
	private double angleDeg;
	private boolean isFoliage;
	private boolean pruned;
	private double vigor;

	public BranchNode(
			int id,
			int parentId,
			int depth,
			double length,
			double radius,
			double angleDeg,
			boolean isFoliage) {
		this.id = id;
		this.parentId = parentId;
		this.children = new ArrayList<>();
		this.depth = depth;
		this.length = length;
		this.radius = radius;
		this.angleDeg = angleDeg;
		this.isFoliage = isFoliage;
		this.pruned = false;
		this.vigor = 1.0;
	}

	public static BranchNode createRoot(double length, double radius, double angleDeg) {
		return new BranchNode(0, -1, 0, length, radius, angleDeg, false);
	}

	public int getId() {
		return id;
	}

	public int getParentId() {
		return parentId;
	}

	public boolean isRoot() {
		return parentId < 0;
	}

	public ArrayList<BranchNode> getChildren() {
		return children;
	}

	public void addChild(BranchNode child) {
		if (child != null) {
			children.add(child);
		}
	}

	public int getDepth() {
		return depth;
	}

	public double getLength() {
		return length;
	}

	public void setLength(double length) {
		this.length = Math.max(0.1, length);
	}

	public double getRadius() {
		return radius;
	}

	public void setRadius(double radius) {
		this.radius = Math.max(0.1, radius);
	}

	public double getAngleDeg() {
		return angleDeg;
	}

	public boolean isFoliage() {
		return isFoliage;
	}

	public boolean isPruned() {
		return pruned;
	}

	public void setPruned(boolean pruned) {
		this.pruned = pruned;
	}

	public double getVigor() {
		return vigor;
	}

	public void setVigor(double vigor) {
		this.vigor = Math.max(0.1, Math.min(3.0, vigor));
	}

	public int getActiveChildCount() {
		int count = 0;
		for (BranchNode child : children) {
			if (!child.isPruned()) {
				count++;
			}
		}
		return count;
	}
}
