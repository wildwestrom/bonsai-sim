package ui;

import io.BonsaiStorage;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import model.BonsaiTree;
import sim.BonsaiStyle;
import sim.GrowthEngine;
import sim.SimulationThread;

// Main entry point
public class BonsaiFrame extends JFrame {
	private static final long serialVersionUID = 1;

	private static final int SLIDER_MIN = 0;
	private static final int SLIDER_MAX = 100;

	private final GrowthEngine engine;
	private final BonsaiStorage storage = new BonsaiStorage();
	private final BonsaiPanel canvas;

	private final JLabel ageLabel = new JLabel();
	private final JLabel statsLabel = new JLabel();
	private final JLabel seedLabel = new JLabel();
	private final JProgressBar waterBar = new JProgressBar(0, 100);

	private final JButton autoWaterOnBtn = new JButton("On");
	private final JButton autoWaterOffBtn = new JButton("Off");

	private final JSlider timeScaleSlider = new JSlider(SLIDER_MIN, SLIDER_MAX);
	private final JLabel timeScaleLabel = new JLabel();
	private final JButton pauseResumeBtn = createFullWidthButton("Pause Simulation", 30);

	private final JComboBox<BonsaiStyle> styleCombo = new JComboBox<>(BonsaiStyle.values());
	private final JTextField seedField = new JTextField(10);

	private final JLabel statusBarLabel = new JLabel("Ready.");

	private boolean updatingControls = false;
	private final Object renderLock = new Object();
	private boolean renderPending = false;
	private final SimulationThread simulationThread;

	public BonsaiFrame() {
		super("Procedural Bonsai Tree Simulator");
		long initialSeed = generateRandomSeed();
		this.engine = new GrowthEngine(initialSeed, BonsaiStyle.CLASSIC);
		this.simulationThread = new SimulationThread(engine);
		this.canvas = new BonsaiPanel(engine);

		setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		setLayout(new BorderLayout());

		JScrollPane sidebarScroll = buildControlSidebar();
		add(canvas, BorderLayout.CENTER);
		add(sidebarScroll, BorderLayout.EAST);
		add(buildStatusBar(), BorderLayout.SOUTH);

		canvas.setPruneListener(this::handlePruneBranch);
		engine.setOnChange(this::requestRender);

		syncControlsFromEngine();
		refreshStats();

		pack();
		int sidebarWidth = computeSidebarWidth(sidebarScroll);
		sidebarScroll.setPreferredSize(new Dimension(sidebarWidth, 660));
		pack();
		setMinimumSize(new Dimension(Math.max(980, 560 + sidebarWidth), 660));
		setLocationRelativeTo(null);

		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				simulationThread.finish();
			}
		});
		this.simulationThread.start();
	}

	private int computeSidebarWidth(JScrollPane sidebarScroll) {
		Component view = sidebarScroll.getViewport().getView();
		int contentWidth = (view != null) ? view.getPreferredSize().width : 300;
		int scrollBarWidth = sidebarScroll.getVerticalScrollBar().getPreferredSize().width;
		Insets insets = sidebarScroll.getInsets();
		return Math.max(300, contentWidth + scrollBarWidth + insets.left + insets.right + 36);
	}

	private JScrollPane buildControlSidebar() {
		JPanel sidebar = new SidebarPanel();
		sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
		sidebar.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		sidebar.add(buildStatusSection());
		sidebar.add(Box.createVerticalStrut(10));
		sidebar.add(buildSimulationSection());
		sidebar.add(Box.createVerticalStrut(10));
		sidebar.add(buildTreeStyleSection());
		sidebar.add(Box.createVerticalStrut(10));
		sidebar.add(buildFileIoSection());
		sidebar.add(Box.createVerticalGlue());

		JScrollPane scroll = new JScrollPane(sidebar);
		scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(205, 200, 192)));
		return scroll;
	}

	private static class SidebarPanel extends JPanel implements Scrollable {
		private static final long serialVersionUID = 1;

		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
			return Math.max(32, visibleRect.height - 16);
		}

		@Override
		public boolean getScrollableTracksViewportWidth() {
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight() {
			return false;
		}
	}

	private JPanel buildStatusSection() {
		JPanel panel = createSectionPanel("Tree Status");

		ageLabel.setFont(ageLabel.getFont().deriveFont(Font.BOLD));
		waterBar.setStringPainted(true);
		waterBar.setForeground(new Color(46, 134, 171));
		waterBar.setAlignmentX(Component.LEFT_ALIGNMENT);

		JButton waterButton = createWaterButton();

		panel.add(ageLabel);
		panel.add(Box.createVerticalStrut(4));
		panel.add(statsLabel);
		panel.add(Box.createVerticalStrut(4));
		panel.add(seedLabel);
		panel.add(Box.createVerticalStrut(8));
		panel.add(new JLabel("Soil Water Level:"));
		panel.add(Box.createVerticalStrut(3));
		panel.add(waterBar);
		panel.add(Box.createVerticalStrut(8));
		panel.add(waterButton);
		panel.add(new JLabel("Auto Water:"));
		autoWaterOffBtn.setEnabled(false);
		autoWaterOnBtn.addActionListener(e -> setAutoWater(true));
		autoWaterOffBtn.addActionListener(e -> setAutoWater(false));
		JPanel autoWaterRow = createButtonRow(autoWaterOnBtn, autoWaterOffBtn);
		panel.add(autoWaterRow);
		return panel;
	}

	private JButton createWaterButton() {
		JButton waterButton = createFullWidthButton("Water Tree (+25%)", 32);
		waterButton.addActionListener(e -> {
			double newWater;
			synchronized (engine) {
				engine.water(25.0);
				newWater = engine.getTree().getWaterLevel();
			}
			setStatus("Watered tree (+25%). Water level: " + String.format("%.1f%%", newWater));
		});
		return waterButton;
	}

	private JPanel buildSimulationSection() {
		JPanel panel = createSectionPanel("Simulation Speed");

		timeScaleSlider.setAlignmentX(Component.LEFT_ALIGNMENT);
		timeScaleSlider.addChangeListener(e -> {
			if (!updatingControls) {
				double scale = sliderToTimeScale(timeScaleSlider.getValue());
				engine.setTimeScale(scale);
				updateTimeScaleLabel();
			}
		});

		pauseResumeBtn.addActionListener(e -> toggleSimulationPaused());

		panel.add(timeScaleLabel);
		panel.add(Box.createVerticalStrut(4));
		panel.add(timeScaleSlider);
		panel.add(Box.createVerticalStrut(4));
		JLabel scaleHint = new JLabel("Logarithmic scale: 0.01 to 500 sim hrs/sec");
		scaleHint.setFont(scaleHint.getFont().deriveFont(scaleHint.getFont().getSize2D() * 0.85f));
		scaleHint.setForeground(new Color(105, 105, 105));
		panel.add(scaleHint);
		panel.add(Box.createVerticalStrut(8));
		panel.add(pauseResumeBtn);
		return panel;
	}

	private JPanel buildTreeStyleSection() {
		JPanel panel = createSectionPanel("Bonsai Style & New Tree");

		JPanel styleRow = createInputRow("Style:", styleCombo);

		styleCombo.addActionListener(e -> {
			if (!updatingControls) {
				BonsaiStyle selected = (BonsaiStyle) styleCombo.getSelectedItem();
				if (selected != null) {
					engine.setStyle(selected);
					setStatus("Switched active growth strategy to " + selected.getDisplayName() + ".");
				}
			}
		});

		JPanel seedRow = createInputRow("Seed (optional):", seedField);

		JButton newTreeButton = createFullWidthButton("Grow New Tree", 30);
		newTreeButton.addActionListener(e -> handleNewTreeAction());

		panel.add(styleRow);
		panel.add(Box.createVerticalStrut(6));
		panel.add(seedRow);
		panel.add(Box.createVerticalStrut(6));
		panel.add(newTreeButton);
		return panel;
	}

	private JPanel buildFileIoSection() {
		JPanel panel = createSectionPanel("Save / Load State");

		JButton saveBtn = new JButton("Save...");
		JButton openBtn = new JButton("Load...");
		saveBtn.addActionListener(e -> handleFileChooserIo(true));
		openBtn.addActionListener(e -> handleFileChooserIo(false));

		panel.add(createButtonRow(saveBtn, openBtn));
		return panel;
	}

	private JPanel buildStatusBar() {
		JPanel bar = new JPanel(new BorderLayout());
		bar.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(205, 200, 192)),
				BorderFactory.createEmptyBorder(4, 10, 4, 10)));
		statusBarLabel.setFont(statusBarLabel.getFont().deriveFont(statusBarLabel.getFont().getSize2D() * 0.92f));
		bar.add(statusBarLabel, BorderLayout.WEST);
		return bar;
	}

	private static class FullWidthPanel extends JPanel {
		private static final long serialVersionUID = 1;
		private final int minHeight;

		FullWidthPanel(LayoutManager layout, int minHeight) {
			super(layout);
			this.minHeight = minHeight;
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, Math.max(minHeight, getPreferredSize().height));
		}
	}

	private JPanel createSectionPanel(String title) {
		JPanel panel = new FullWidthPanel(null, 0);
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		panel.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createTitledBorder(title),
				BorderFactory.createEmptyBorder(6, 8, 8, 8)));
		return panel;
	}

	private static JPanel createInputRow(String labelText, JComponent field) {
		JPanel row = new FullWidthPanel(new BorderLayout(6, 0), 28);
		row.add(new JLabel(labelText), BorderLayout.WEST);
		row.add(field, BorderLayout.CENTER);
		return row;
	}

	private static JButton createFullWidthButton(String text, int minHeight) {
		JButton button = new JButton(text) {
			private static final long serialVersionUID = 1;

			@Override
			public Dimension getMaximumSize() {
				return new Dimension(Integer.MAX_VALUE, Math.max(minHeight, getPreferredSize().height));
			}
		};
		button.setAlignmentX(Component.LEFT_ALIGNMENT);
		return button;
	}

	private static JPanel createButtonRow(JButton left, JButton right) {
		JPanel row = new FullWidthPanel(new GridLayout(1, 2, 6, 0), 30);
		row.add(left);
		row.add(right);
		return row;
	}

	private void toggleSimulationPaused() {
		boolean shouldPause = !simulationThread.isPaused();
		simulationThread.setPaused(shouldPause);
		pauseResumeBtn.setText(shouldPause ? "Resume Simulation" : "Pause Simulation");
		setStatus(shouldPause
				? "Simulation paused (thread waiting)."
				: "Simulation resumed.");
	}

	private void requestRender() {
		synchronized (renderLock) {
			if (renderPending) {
				return;
			}
			renderPending = true;
		}
		SwingUtilities.invokeLater(() -> {
			synchronized (renderLock) {
				renderPending = false;
			}
			refreshStats();
			canvas.repaint();
		});
	}

	private void handlePruneBranch(int nodeId) {
		int prunedCount = engine.pruneBranch(nodeId);
		if (prunedCount > 0) {
			setStatus("Pruned branch (" + prunedCount
					+ " node" + (prunedCount == 1 ? "" : "s") + " removed; vigor shifted to neighbors).");
		}
	}

	private void handleNewTreeAction() {
		long seed;
		String rawSeed = seedField.getText().trim();
		if (rawSeed.isEmpty()) {
			seed = generateRandomSeed();
		} else {
			try {
				seed = Long.parseLong(rawSeed);
			} catch (NumberFormatException ex) {
				showError("Invalid Seed", "Seed must be a valid integer (or leave blank for random).");
				return;
			}
		}

		BonsaiStyle style = (BonsaiStyle) styleCombo.getSelectedItem();
		if (style == null) {
			style = BonsaiStyle.CLASSIC;
		}
		engine.resetTree(seed, style);
		setStatus("Created new " + style.getDisplayName() + " bonsai (seed " + seed + ").");
	}

	private void handleFileChooserIo(boolean save) {
		JFileChooser chooser = new JFileChooser(new File(System.getProperty("user.dir")));
		int result = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
		if (result == JFileChooser.APPROVE_OPTION) {
			Path path = chooser.getSelectedFile().toPath();
			if (save) {
				saveTo(BonsaiStorage.ensureDefaultExtension(path));
			} else {
				loadFrom(path);
			}
		}
	}

	private void setAutoWater(boolean enabled) {
		engine.autoWaterEnable(enabled);
		autoWaterOnBtn.setEnabled(!enabled);
		autoWaterOffBtn.setEnabled(enabled);
	}

	private void saveTo(Path path) {
		try {
			synchronized (engine) {
				storage.save(path, engine.getTree(), engine.getTimeScale());
			}
			setStatus("Saved bonsai state to " + path);
		} catch (IOException ex) {
			showError("Save Failed", "Could not save bonsai state:\n" + ex.getMessage());
		}
	}

	private void loadFrom(Path path) {
		try {
			BonsaiStorage.LoadedState loaded = storage.load(path);
			engine.loadState(loaded.tree, loaded.timeScale);
			syncControlsFromEngine();
			setStatus("Loaded bonsai state from " + path);
		} catch (IOException ex) {
			showError("Load Failed", "Could not load bonsai save file:\n" + ex.getMessage());
		}
	}

	private void syncControlsFromEngine() {
		updatingControls = true;
		try {
			styleCombo.setSelectedItem(engine.getStyle());
			timeScaleSlider.setValue(timeScaleToSlider(engine.getTimeScale()));
			updateTimeScaleLabel();
		} finally {
			updatingControls = false;
		}
	}

	private void refreshStats() {
		double hours;
		int activeBranches;
		int activeFoliage;
		int prunedNodes;
		long seed;
		int maxDepth;
		double waterLevel;
		synchronized (engine) {
			BonsaiTree tree = engine.getTree();
			hours = tree.getAgeHours();
			activeBranches = tree.getActiveBranchCount();
			activeFoliage = tree.getActiveFoliageCount();
			prunedNodes = tree.getPrunedNodeCount();
			seed = tree.getSeed();
			maxDepth = tree.getMaxActiveDepth();
			waterLevel = tree.getWaterLevel();
		}

		double days = hours / 24.0;
		ageLabel.setText(String.format("Age: %.1f hrs (%.1f days)", hours, days));
		statsLabel.setText(String.format(
				"Branches: %d  |  Foliage: %d  |  Pruned: %d",
				activeBranches,
				activeFoliage,
				prunedNodes));
		seedLabel.setText("Seed: " + seed + "  |  Max Depth: " + maxDepth);

		int waterPct = (int) Math.round(waterLevel);
		waterBar.setValue(waterPct);
		waterBar.setString(String.format("%.1f%%", waterLevel));
	}

	private void updateTimeScaleLabel() {
		double scale = engine.getTimeScale();
		if (scale < 1.0) {
			timeScaleLabel.setText(String.format("Speed: %.2f sim hrs/sec", scale));
		} else if (scale < 10.0) {
			timeScaleLabel.setText(String.format("Speed: %.1f sim hrs/sec", scale));
		} else {
			timeScaleLabel.setText(String.format("Speed: %.0f sim hrs/sec", scale));
		}
	}

	private static double sliderToTimeScale(int sliderValue) {
		double t = (double) (sliderValue - SLIDER_MIN) / (double) (SLIDER_MAX - SLIDER_MIN);
		return GrowthEngine.MIN_TIME_SCALE
				* Math.pow(GrowthEngine.MAX_TIME_SCALE / GrowthEngine.MIN_TIME_SCALE, t);
	}

	private static int timeScaleToSlider(double timeScale) {
		double clamped = Math.max(GrowthEngine.MIN_TIME_SCALE, Math.min(GrowthEngine.MAX_TIME_SCALE, timeScale));
		double t = Math.log(clamped / GrowthEngine.MIN_TIME_SCALE)
				/ Math.log(GrowthEngine.MAX_TIME_SCALE / GrowthEngine.MIN_TIME_SCALE);
		return (int) Math.round(SLIDER_MIN + t * (SLIDER_MAX - SLIDER_MIN));
	}

	private static long generateRandomSeed() {
		return Math.abs(new Random().nextLong() % 1_000_000L) + 1;
	}

	private void setStatus(String message) {
		statusBarLabel.setText(message);
	}

	private void showError(String title, String message) {
		JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
		setStatus(title + ": " + message.replace('\n', ' '));
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			try {
				UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
			} catch (Exception ignored) {
				// Fall back to default Swing look and feel
			}
			BonsaiFrame frame = new BonsaiFrame();
			frame.setVisible(true);
		});
	}
}
