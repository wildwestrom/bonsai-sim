package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;
import javax.swing.JPanel;

import model.BonsaiTree;
import model.BranchNode;
import sim.BonsaiStyle;
import sim.GrowthEngine;

/**
 * Custom Swing canvas that renders the ceramic pot, procedural branching trunk,
 * foliage pads, and interactive click-to-prune highlighting using
 * {@link Graphics2D}.
 */
public class BonsaiPanel extends JPanel {
	private static final long serialVersionUID = 1;

	private final GrowthEngine engine;
	private final List<RenderedSegment> renderedSegments = new ArrayList<>();

	private Integer hoveredNodeId = null;
	private IntConsumer pruneListener;

	private static class RenderedSegment {
		final BranchNode node;
		final double x1;
		final double y1;
		final double x2;
		final double y2;
		final double baseRadius;
		final double tipRadius;

		RenderedSegment(
				BranchNode node,
				double x1,
				double y1,
				double x2,
				double y2,
				double baseRadius,
				double tipRadius) {
			this.node = node;
			this.x1 = x1;
			this.y1 = y1;
			this.x2 = x2;
			this.y2 = y2;
			this.baseRadius = baseRadius;
			this.tipRadius = tipRadius;
		}
	}

	private static class PotGeometry {
		final double centerX, tableY, topWidth, bottomWidth, topY, soilSurfaceY;

		private PotGeometry(double centerX, double tableY, double topWidth, double bottomWidth, double height) {
			this.centerX = centerX;
			this.tableY = tableY;
			this.topWidth = topWidth;
			this.bottomWidth = bottomWidth;
			this.topY = tableY - height;
			this.soilSurfaceY = this.topY + 8.0;
		}

		static PotGeometry forCanvas(int width, int height, BonsaiStyle style) {
			return (style == BonsaiStyle.CASCADE)
					? new PotGeometry(width * 0.42, height * 0.80, 148.0, 112.0, 86.0)
					: new PotGeometry(width * 0.50, height * 0.80, 210.0, 162.0, 62.0);
		}
	}

	public BonsaiPanel(GrowthEngine engine) {
		this.engine = engine;
		setPreferredSize(new Dimension(760, 660));
		setBackground(new Color(244, 241, 234));

		MouseAdapter mouseHandler = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				if (e.getButton() != MouseEvent.BUTTON1) {
					return;
				}
				RenderedSegment hit = findNearestSegment(e.getPoint(), 14.0);
				if (hit != null && pruneListener != null) {
					hoveredNodeId = null;
					setCursor(Cursor.getDefaultCursor());
					pruneListener.accept(hit.node.getId());
				}
			}

			@Override
			public void mouseMoved(MouseEvent e) {
				RenderedSegment hit = findNearestSegment(e.getPoint(), 14.0);
				Integer newHover = (hit != null) ? hit.node.getId() : null;
				if (!Objects.equals(hoveredNodeId, newHover)) {
					hoveredNodeId = newHover;
					setCursor(hoveredNodeId != null
							? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
							: Cursor.getDefaultCursor());
					repaint();
				}
			}

			@Override
			public void mouseExited(MouseEvent e) {
				if (hoveredNodeId != null) {
					hoveredNodeId = null;
					setCursor(Cursor.getDefaultCursor());
					repaint();
				}
			}
		};
		addMouseListener(mouseHandler);
		addMouseMotionListener(mouseHandler);
	}

	public void setPruneListener(IntConsumer listener) {
		this.pruneListener = listener;
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		Graphics2D g2 = (Graphics2D) g.create();
		try {
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

			int width = getWidth();
			int height = getHeight();

			drawBackgroundAndTable(g2, width, height);

			// Snapshot tree geometry and state under the engine lock so rendering
			// never races with the background simulation thread.
			renderedSegments.clear();
			String styleName;
			double waterLevel;
			PotGeometry pot;
			synchronized (engine) {
				BonsaiStyle style = engine.getStyle();
				styleName = style.getDisplayName();
				pot = PotGeometry.forCanvas(width, height, style);
				BonsaiTree tree = engine.getTree();
				waterLevel = (tree != null) ? tree.getWaterLevel() : 80.0;
				if (tree != null && tree.getRoot() != null && !tree.getRoot().isPruned()) {
					double scale = Math.min(width, height) / 620.0;
					scale = Math.max(0.70, Math.min(1.45, scale));
					buildGeometry(tree.getRoot(), pot.centerX, pot.soilSurfaceY, -90.0, scale);
				}
			}

			drawPot(g2, pot);

			// Pass 1: Woody branches
			for (RenderedSegment seg : renderedSegments) {
				if (!seg.node.isFoliage()) {
					drawWoodBranch(g2, seg);
				}
			}

			// Pass 2: Foliage pads
			for (RenderedSegment seg : renderedSegments) {
				if (seg.node.isFoliage()) {
					drawFoliagePad(g2, seg, waterLevel);
				}
			}

			// Pass 3: Hover highlight
			drawHoverHighlight(g2);
			drawCanvasHint(g2, width, styleName, waterLevel);
		} finally {
			g2.dispose();
		}
	}

	private void drawBackgroundAndTable(Graphics2D g2, int width, int height) {
		GradientPaint skyGrad = new GradientPaint(
				0, 0, new Color(246, 243, 236),
				0, height, new Color(228, 222, 210));
		g2.setPaint(skyGrad);
		g2.fillRect(0, 0, width, height);

		// Subtle sunlit halo behind the tree
		float haloRadius = Math.min(width, height) * 0.48f;
		g2.setColor(new Color(255, 252, 244, 95));
		g2.fill(new Ellipse2D.Double(
				width * 0.5 - haloRadius,
				height * 0.44 - haloRadius,
				haloRadius * 2,
				haloRadius * 2));

		// Wooden display surface
		int tableTop = (int) (height * 0.80);
		GradientPaint tableGrad = new GradientPaint(
				0, tableTop, new Color(135, 102, 72),
				0, height, new Color(92, 66, 44));
		g2.setPaint(tableGrad);
		g2.fillRect(0, tableTop, width, height - tableTop);

		g2.setColor(new Color(168, 134, 100));
		g2.setStroke(new BasicStroke(2.0f));
		g2.drawLine(0, tableTop, width, tableTop);
	}

	private void drawPot(Graphics2D g2, PotGeometry pot) {
		// Soft cast shadow under pot
		g2.setColor(new Color(45, 30, 18, 70));
		g2.fill(new Ellipse2D.Double(
				pot.centerX - pot.bottomWidth * 0.62,
				pot.tableY - 8.0,
				pot.bottomWidth * 1.24,
				18.0));

		// Pot feet
		g2.setColor(new Color(48, 63, 74));
		double footW = 16.0;
		double footH = 7.0;
		g2.fill(new RoundRectangle2D.Double(pot.centerX - pot.bottomWidth * 0.42, pot.tableY - footH, footW, footH, 4,
				4));
		g2.fill(new RoundRectangle2D.Double(pot.centerX + pot.bottomWidth * 0.42 - footW, pot.tableY - footH, footW,
				footH, 4, 4));

		// Main ceramic trapezoid body
		Path2D body = new Path2D.Double();
		body.moveTo(pot.centerX - pot.topWidth / 2.0, pot.topY + 10.0);
		body.lineTo(pot.centerX + pot.topWidth / 2.0, pot.topY + 10.0);
		body.lineTo(pot.centerX + pot.bottomWidth / 2.0, pot.tableY - 5.0);
		body.lineTo(pot.centerX - pot.bottomWidth / 2.0, pot.tableY - 5.0);
		body.closePath();

		GradientPaint glaze = new GradientPaint(
				(float) (pot.centerX - pot.topWidth / 2.0), (float) pot.topY, new Color(68, 92, 108),
				(float) (pot.centerX + pot.topWidth / 2.0), (float) pot.tableY, new Color(40, 56, 68));
		g2.setPaint(glaze);
		g2.fill(body);

		// Ceramic rim
		RoundRectangle2D rim = new RoundRectangle2D.Double(
				pot.centerX - pot.topWidth / 2.0 - 6.0,
				pot.topY,
				pot.topWidth + 12.0,
				14.0,
				8.0,
				8.0);
		g2.setColor(new Color(82, 110, 128));
		g2.fill(rim);

		g2.setColor(new Color(34, 48, 58));
		g2.setStroke(new BasicStroke(1.5f));
		g2.draw(body);
		g2.draw(rim);

		// Soil mound inside pot rim
		g2.setColor(new Color(74, 56, 42));
		g2.fill(new Ellipse2D.Double(
				pot.centerX - pot.topWidth * 0.44,
				pot.topY - 3.0,
				pot.topWidth * 0.88,
				16.0));
		// Subtle moss patch on soil
		g2.setColor(new Color(86, 114, 62, 175));
		g2.fill(new Ellipse2D.Double(
				pot.centerX - pot.topWidth * 0.28,
				pot.topY + 1.0,
				pot.topWidth * 0.44,
				8.0));
	}

	private void buildGeometry(
			BranchNode node,
			double startX,
			double startY,
			double parentWorldAngleDeg,
			double scale) {
		if (node == null || node.isPruned()) {
			return;
		}
		double worldAngleDeg = parentWorldAngleDeg + node.getAngleDeg();
		double rad = Math.toRadians(worldAngleDeg);
		double scaledLen = node.getLength() * scale;
		double endX = startX + Math.cos(rad) * scaledLen;
		double endY = startY + Math.sin(rad) * scaledLen;

		double baseR = Math.max(0.8, node.getRadius() * scale);
		double tipR = node.isFoliage() ? baseR : Math.max(0.6, baseR * 0.72);

		renderedSegments.add(new RenderedSegment(node, startX, startY, endX, endY, baseR, tipR));

		for (BranchNode child : node.getChildren()) {
			buildGeometry(child, endX, endY, worldAngleDeg, scale);
		}
	}

	private void drawWoodBranch(Graphics2D g2, RenderedSegment seg) {
		double dx = seg.x2 - seg.x1;
		double dy = seg.y2 - seg.y1;
		double len = Math.hypot(dx, dy);
		if (len < 0.01) {
			return;
		}

		double nx = -dy / len;
		double ny = dx / len;

		Path2D quad = new Path2D.Double();
		quad.moveTo(seg.x1 + nx * seg.baseRadius, seg.y1 + ny * seg.baseRadius);
		quad.lineTo(seg.x2 + nx * seg.tipRadius, seg.y2 + ny * seg.tipRadius);
		quad.lineTo(seg.x2 - nx * seg.tipRadius, seg.y2 - ny * seg.tipRadius);
		quad.lineTo(seg.x1 - nx * seg.baseRadius, seg.y1 - ny * seg.baseRadius);
		quad.closePath();

		// Warm bark tone lightens subtly with depth
		int depth = seg.node.getDepth();
		int r = Math.min(138, 84 + depth * 9);
		int gr = Math.min(104, 58 + depth * 7);
		int b = Math.min(78, 40 + depth * 5);

		g2.setColor(new Color(r, gr, b));
		g2.fill(quad);

		// Rounded joint cap at branch tip for seamless bends
		g2.fill(new Ellipse2D.Double(
				seg.x2 - seg.tipRadius,
				seg.y2 - seg.tipRadius,
				seg.tipRadius * 2.0,
				seg.tipRadius * 2.0));

		// Subtle dark bark edge for crisp silhouette
		g2.setColor(new Color(52, 36, 24, 130));
		g2.setStroke(new BasicStroke(0.9f));
		g2.draw(quad);
	}

	private void drawFoliagePad(Graphics2D g2, RenderedSegment seg, double waterLevel) {
		// Draw tiny twig connecting parent to foliage pad
		g2.setColor(new Color(102, 76, 52));
		g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g2.draw(new Line2D.Double(seg.x1, seg.y1, seg.x2, seg.y2));

		// Health tint shifts gently toward warm olive when water is low
		double health = Math.max(0.0, Math.min(1.0, waterLevel / 40.0));
		int baseR = (int) (124 - health * 72);
		int baseG = (int) (118 + health * 24);
		int baseB = (int) (54 + health * 10);

		double padW = Math.max(18.0, seg.baseRadius * 3.0);
		double padH = Math.max(11.0, seg.baseRadius * 1.75);

		// Deterministic micro-offsets per node ID for organic layered cloud
		int id = seg.node.getId();
		double ox1 = ((id * 17) % 7 - 3) * 1.6;
		double oy1 = ((id * 29) % 5 - 2) * 1.2;

		// Shadow underside of foliage cloud
		g2.setColor(new Color(Math.max(20, baseR - 22), Math.max(40, baseG - 30), Math.max(20, baseB - 18), 215));
		g2.fill(new Ellipse2D.Double(
				seg.x2 - padW * 0.52 + ox1,
				seg.y2 - padH * 0.35 + oy1,
				padW * 1.04,
				padH * 0.90));

		// Main foliage cushion
		g2.setColor(new Color(baseR, baseG, baseB, 225));
		g2.fill(new Ellipse2D.Double(
				seg.x2 - padW * 0.56,
				seg.y2 - padH * 0.58,
				padW * 1.12,
				padH * 0.92));

		// Sunlit top highlight cluster
		g2.setColor(new Color(
				Math.min(220, baseR + 34),
				Math.min(225, baseG + 38),
				Math.min(160, baseB + 22),
				205));
		g2.fill(new Ellipse2D.Double(
				seg.x2 - padW * 0.36 - 2.0,
				seg.y2 - padH * 0.66,
				padW * 0.72,
				padH * 0.56));
	}

	private void drawHoverHighlight(Graphics2D g2) {
		if (hoveredNodeId == null) {
			return;
		}
		for (RenderedSegment seg : renderedSegments) {
			if (seg.node.getId() == hoveredNodeId) {
				g2.setColor(new Color(235, 92, 42, 185));
				g2.setStroke(new BasicStroke((float) Math.max(3.0, seg.baseRadius * 2.1),
						BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g2.draw(new Line2D.Double(seg.x1, seg.y1, seg.x2, seg.y2));
				break;
			}
		}
	}

	private void drawCanvasHint(Graphics2D g2, int width, String styleName, double waterLevel) {
		String hint = "Style: " + styleName
				+ "  •  Click any branch to prune";
		g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		int tw = g2.getFontMetrics().stringWidth(hint);
		g2.setColor(new Color(255, 255, 255, 175));
		g2.fill(new RoundRectangle2D.Double(14, 14, tw + 20, 26, 10, 10));
		g2.setColor(new Color(72, 66, 58));
		g2.drawString(hint, 24, 31);

		if (waterLevel <= 10.0) {
			String warn = "Soil is dry! Water the tree to resume growth.";
			int ww = g2.getFontMetrics().stringWidth(warn);
			g2.setColor(new Color(195, 65, 38, 220));
			g2.fill(new RoundRectangle2D.Double(width - ww - 34, 14, ww + 20, 26, 10, 10));
			g2.setColor(Color.WHITE);
			g2.drawString(warn, width - ww - 24, 31);
		}
	}

	private RenderedSegment findNearestSegment(Point p, double maxDistance) {
		RenderedSegment best = null;
		double bestDist = maxDistance;
		// Iterate in reverse draw order so topmost child branches and foliage pads
		// are hit ahead of underlying thicker segments. Skip the root trunk since
		// it cannot be pruned.
		for (int i = renderedSegments.size() - 1; i >= 0; i--) {
			RenderedSegment seg = renderedSegments.get(i);
			if (seg.node.isRoot()) {
				continue;
			}
			double d = Line2D.ptSegDist(seg.x1, seg.y1, seg.x2, seg.y2, p.x, p.y);
			double effectiveDist = Math.max(0.0, d - seg.baseRadius * 0.7);
			if (effectiveDist < bestDist) {
				bestDist = effectiveDist;
				best = seg;
			}
		}
		return best;
	}
}
