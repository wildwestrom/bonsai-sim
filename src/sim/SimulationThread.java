package sim;

/**
 * Background simulation thread that periodically advances a
 * {@link GrowthEngine}.
 */
public class SimulationThread extends Thread {
	private static final long DEFAULT_SLEEP_MS = 10;
	private static final double MAX_REAL_DT_SECONDS = 0.25;

	private final GrowthEngine engine;
	private final long sleepMs;
	private final Object stateLock = new Object();

	private boolean running = true;
	private boolean paused = false;

	public SimulationThread(GrowthEngine engine) {
		this(engine, DEFAULT_SLEEP_MS);
	}

	public SimulationThread(GrowthEngine engine, long sleepMs) {
		super("Bonsai-Simulation-Thread");
		this.engine = engine;
		this.sleepMs = sleepMs;
		setDaemon(true);
	}

	public boolean isPaused() {
		synchronized (stateLock) {
			return paused;
		}
	}

	public void setPaused(boolean paused) {
		synchronized (stateLock) {
			this.paused = paused;
			if (!paused) {
				stateLock.notifyAll();
			}
		}
	}

	public void finish() {
		synchronized (stateLock) {
			running = false;
			paused = false;
			stateLock.notifyAll();
		}
		interrupt();
	}

	@Override
	public void run() {
		long lastNanos = System.nanoTime();
		while (true) {
			synchronized (stateLock) {
				while (running && paused) {
					try {
						stateLock.wait();
					} catch (InterruptedException ex) {
						Thread.currentThread().interrupt();
						return;
					}
					lastNanos = System.nanoTime();
				}
				if (!running) {
					return;
				}
			}

			long now = System.nanoTime();
			double dtSeconds = Math.min(MAX_REAL_DT_SECONDS, (now - lastNanos) / 1_000_000_000.0);
			lastNanos = now;

			engine.update(dtSeconds);

			try {
				Thread.sleep(sleepMs);
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}
}
