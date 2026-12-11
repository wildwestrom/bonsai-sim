package sim;

import model.BonsaiTree;

/**
 * Simulation runner managing time progression, auto-water policy, thread
 * safety,
 * and change notifications for a {@link BonsaiTree}.
 */
public class GrowthEngine {
	public static final double MIN_TIME_SCALE = 0.01;
	public static final double MAX_TIME_SCALE = 500.0;
	public static final double DEFAULT_TIME_SCALE = 0.01;
	public static final double MAX_STEP_HOURS = 0.25;

	private BonsaiTree tree;
	private double timeScale;
	private boolean autoWater;
	private Runnable onChange;

	public GrowthEngine(long seed, BonsaiStyle style) {
		this.tree = new BonsaiTree(seed, style);
		this.timeScale = DEFAULT_TIME_SCALE;
	}

	public synchronized void setOnChange(Runnable listener) {
		this.onChange = listener;
	}

	private void mutate(Runnable action) {
		synchronized (this) {
			action.run();
		}
		notifyChanged();
	}

	private void notifyChanged() {
		Runnable listener;
		synchronized (this) {
			listener = this.onChange;
		}
		if (listener != null) {
			listener.run();
		}
	}

	public synchronized BonsaiTree getTree() {
		return tree;
	}

	public synchronized BonsaiStyle getStyle() {
		return tree.getStyle();
	}

	public void setStyle(BonsaiStyle style) {
		mutate(() -> tree.setStyle(style));
	}

	public synchronized double getTimeScale() {
		return timeScale;
	}

	public static boolean isValidTimeScale(double timeScale) {
		return Double.isFinite(timeScale) && timeScale >= 0.0;
	}

	public synchronized void setTimeScale(double timeScale) {
		if (!isValidTimeScale(timeScale)) {
			throw new IllegalArgumentException("Invalid timeScale: " + timeScale);
		}
		this.timeScale = Math.min(MAX_TIME_SCALE, timeScale);
	}

	public void resetTree(long seed, BonsaiStyle newStyle) {
		mutate(() -> {
			BonsaiStyle targetStyle = (newStyle != null) ? newStyle : tree.getStyle();
			this.tree = new BonsaiTree(seed, targetStyle);
			if (autoWater) {
				this.tree.fillWater();
			}
		});
	}

	public void loadState(BonsaiTree loadedTree, double loadedTimeScale) {
		if (loadedTree == null) {
			throw new IllegalArgumentException("Loaded tree cannot be null.");
		}
		if (!isValidTimeScale(loadedTimeScale)) {
			throw new IllegalArgumentException("Invalid timeScale: " + loadedTimeScale);
		}
		mutate(() -> {
			this.tree = loadedTree;
			setTimeScale(loadedTimeScale);
			if (autoWater) {
				this.tree.fillWater();
			}
		});
	}

	public int update(double realDtSeconds) {
		if (realDtSeconds <= 0.0 || Double.isNaN(realDtSeconds) || Double.isInfinite(realDtSeconds)) {
			return 0;
		}
		int steps;
		synchronized (this) {
			steps = advanceLocked(realDtSeconds * timeScale);
		}
		if (steps > 0) {
			notifyChanged();
		}
		return steps;
	}

	public int advanceTime(double simHours) {
		int steps;
		synchronized (this) {
			steps = advanceLocked(simHours);
		}
		if (steps > 0) {
			notifyChanged();
		}
		return steps;
	}

	private int advanceLocked(double simHours) {
		if (simHours <= 0.0 || Double.isNaN(simHours) || Double.isInfinite(simHours)) {
			return 0;
		}
		int steps = 0;
		double remaining = simHours;
		while (remaining > 0.0) {
			double dt = Math.min(remaining, MAX_STEP_HOURS);
			if (autoWater) {
				tree.fillWater();
			}
			tree.step(dt, !autoWater);
			remaining -= dt;
			steps++;
		}
		return steps;
	}

	public void water(double amount) {
		if (amount <= 0.0 || Double.isNaN(amount)) {
			return;
		}
		mutate(() -> tree.addWater(amount));
	}

	public synchronized boolean isAutoWaterEnabled() {
		return autoWater;
	}

	public void autoWaterEnable(boolean enable) {
		mutate(() -> {
			autoWater = enable;
			if (enable) {
				tree.fillWater();
			}
		});
	}

	public int pruneBranch(int nodeId) {
		int prunedCount;
		synchronized (this) {
			prunedCount = tree.prune(nodeId);
		}
		if (prunedCount > 0) {
			notifyChanged();
		}
		return prunedCount;
	}
}
