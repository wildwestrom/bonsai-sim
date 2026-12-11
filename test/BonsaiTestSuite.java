import io.BonsaiStorage;
import model.BonsaiTree;
import model.BranchNode;
import sim.BonsaiStyle;
import sim.GrowthEngine;
import sim.SimulationThread;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Zero-dependency test suite for Bonsai Sim covering model, simulation,
 * background thread lifecycle, and file persistence.
 */
public class BonsaiTestSuite {
	@FunctionalInterface
	private interface TestCase {
		void run() throws Exception;
	}

	private static int passed = 0;
	private static int failed = 0;

	public static void main(String[] args) {
		// Model tests
		run("deterministicSeeding", BonsaiTestSuite::testDeterministicSeeding);
		run("growthAndWaterConsumption", BonsaiTestSuite::testGrowthAndWaterConsumption);
		run("wateringAndClamping", BonsaiTestSuite::testWateringAndClamping);
		run("droughtPausesGrowth", BonsaiTestSuite::testDroughtPausesGrowth);
		run("pruningSubtreeAndVigorShift", BonsaiTestSuite::testPruningSubtreeAndVigorShift);
		run("pruningProtectsRootAndInvalidIds", BonsaiTestSuite::testPruningProtectsRootAndInvalidIds);
		run("invalidStepDtIgnored", BonsaiTestSuite::testInvalidStepDtIgnored);
		run("nullStyleRejected", BonsaiTestSuite::testNullStyleRejected);
		run("bonsaiStyleFromName", BonsaiTestSuite::testBonsaiStyleFromName);

		// Simulation & strategy tests
		run("classicVsCascadeStrategies", BonsaiTestSuite::testClassicVsCascadeStrategies);
		run("engineAdvanceTimeChunkingAndNotify", BonsaiTestSuite::testEngineAdvanceTimeChunkingAndNotify);
		run("engineTimeScaleBoundsAndValidation", BonsaiTestSuite::testEngineTimeScaleBoundsAndValidation);
		run("engineAutoWaterMode", BonsaiTestSuite::testEngineAutoWaterMode);
		run("engineResetAndStyleSwitch", BonsaiTestSuite::testEngineResetAndStyleSwitch);
		run("engineLoadStateRejectsNullTree", BonsaiTestSuite::testEngineLoadStateRejectsNullTree);
		run("simulationThreadLifecycle", BonsaiTestSuite::testSimulationThreadLifecycle);

		// Storage & I/O tests
		run("saveAndLoadRoundtrip", BonsaiTestSuite::testSaveAndLoadRoundtrip);
		run("ensureDefaultExtension", BonsaiTestSuite::testEnsureDefaultExtension);
		run("storageRejectsInvalidFilesAndPayloads", BonsaiTestSuite::testStorageRejectsInvalidFilesAndPayloads);
		run("storageSaveRejectsNullTree", BonsaiTestSuite::testStorageSaveRejectsNullTree);

		int total = passed + failed;
		System.out.println("\nResult: " + passed + "/" + total + " tests passed.");
		if (failed > 0) {
			System.exit(1);
		}
	}

	private static void run(String name, TestCase test) {
		try {
			test.run();
			passed++;
			System.out.println("[PASS] " + name);
		} catch (Throwable t) {
			failed++;
			System.out.println("[FAIL] " + name + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage());
		}
	}

	private static void assertTrue(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	private static void assertEquals(Object expected, Object actual, String message) {
		if (expected == null ? actual != null : !expected.equals(actual)) {
			throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
		}
	}

	private static void assertNear(double expected, double actual, double eps, String message) {
		if (Math.abs(expected - actual) > eps) {
			throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
		}
	}

	private static <T extends Throwable> void assertThrows(
			Class<T> expectedType, TestCase action, String message) {
		try {
			action.run();
		} catch (Throwable t) {
			if (expectedType.isInstance(t)) {
				return;
			}
			throw new AssertionError(message + " (expected " + expectedType.getSimpleName()
					+ ", got " + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
		}
		throw new AssertionError(message + " (expected " + expectedType.getSimpleName() + ", but nothing was thrown)");
	}

	// --- Model tests ---

	private static void testDeterministicSeeding() {
		BonsaiTree a = new BonsaiTree(42L, BonsaiStyle.CLASSIC);
		BonsaiTree b = new BonsaiTree(42L, BonsaiStyle.CLASSIC);
		BonsaiTree c = new BonsaiTree(99L, BonsaiStyle.CLASSIC);

		for (int i = 0; i < 400; i++) {
			a.step(0.25, false);
			b.step(0.25, false);
			c.step(0.25, false);
		}

		assertEquals(a.getActiveBranchCount(), b.getActiveBranchCount(), "Same seed should have identical branch count");
		assertEquals(a.getActiveFoliageCount(), b.getActiveFoliageCount(), "Same seed should have identical foliage count");
		assertNear(a.getRoot().getAngleDeg(), b.getRoot().getAngleDeg(), 1e-9, "Same seed should have identical root angle");
		assertTrue(Math.abs(a.getRoot().getAngleDeg() - c.getRoot().getAngleDeg()) > 1e-6,
				"Different seeds should produce different root angles");
	}

	private static void testGrowthAndWaterConsumption() {
		BonsaiTree tree = new BonsaiTree(123L, BonsaiStyle.CLASSIC);
		double initialWater = tree.getWaterLevel();
		double initialRootLen = tree.getRoot().getLength();
		double initialRootRadius = tree.getRoot().getRadius();
		int initialNodes = tree.getActiveNodes().size();

		for (int i = 0; i < 200; i++) {
			tree.step(0.25, true);
		}

		assertNear(50.0, tree.getAgeHours(), 1e-6, "Age should advance by total dtHours");
		assertTrue(tree.getWaterLevel() < initialWater, "Water level should decrease when consumeWater is true");
		assertTrue(tree.getRoot().getLength() > initialRootLen, "Root segment should elongate");
		assertTrue(tree.getRoot().getRadius() > initialRootRadius, "Root segment should thicken");
		assertTrue(tree.getActiveNodes().size() > initialNodes, "Tree should sprout new branches over time");
	}

	private static void testWateringAndClamping() {
		BonsaiTree tree = new BonsaiTree(7L, BonsaiStyle.CLASSIC);
		tree.addWater(50.0);
		assertNear(BonsaiTree.MAX_WATER, tree.getWaterLevel(), 1e-9, "Water should clamp at MAX_WATER");

		// Drain some water
		for (int i = 0; i < 100; i++) {
			tree.step(0.25, true);
		}
		double afterDrain = tree.getWaterLevel();
		assertTrue(afterDrain < BonsaiTree.MAX_WATER, "Water should have drained");

		tree.addWater(-10.0);
		tree.addWater(0.0);
		tree.addWater(Double.NaN);
		assertNear(afterDrain, tree.getWaterLevel(), 1e-9, "Invalid water amounts should be ignored");

		tree.fillWater();
		assertNear(BonsaiTree.MAX_WATER, tree.getWaterLevel(), 1e-9, "fillWater should restore water to 100%");
	}

	private static void testDroughtPausesGrowth() {
		BonsaiTree tree = new BonsaiTree(55L, BonsaiStyle.CLASSIC);
		// Step with water consumption until soil dries out
		for (int i = 0; i < 4000 && tree.getWaterLevel() > 0.0; i++) {
			tree.step(0.25, true);
		}
		assertNear(0.0, tree.getWaterLevel(), 1e-9, "Tree should eventually reach 0% water");

		int branchesAtDrought = tree.getActiveBranchCount();
		int foliageAtDrought = tree.getActiveFoliageCount();
		double rootLenAtDrought = tree.getRoot().getLength();
		double ageAtDrought = tree.getAgeHours();

		for (int i = 0; i < 200; i++) {
			tree.step(0.25, true);
		}

		assertEquals(branchesAtDrought, tree.getActiveBranchCount(), "Branches should not grow at 0% water");
		assertEquals(foliageAtDrought, tree.getActiveFoliageCount(), "Foliage should not grow at 0% water");
		assertNear(rootLenAtDrought, tree.getRoot().getLength(), 1e-9, "Root length should freeze at 0% water");
		assertTrue(tree.getAgeHours() > ageAtDrought, "Age should still advance while dry");

		// Watering resumes growth
		tree.fillWater();
		for (int i = 0; i < 200; i++) {
			tree.step(0.25, false);
		}
		assertTrue(tree.getRoot().getLength() > rootLenAtDrought
				|| tree.getActiveNodes().size() > branchesAtDrought + foliageAtDrought,
				"Growth should resume after watering");
	}

	private static void testPruningSubtreeAndVigorShift() {
		BonsaiTree tree = new BonsaiTree(42L, BonsaiStyle.CLASSIC);
		// Starter structure: root (0) -> midTrunk (1) -> two children (2, 3)
		BranchNode midTrunk = tree.getNodeById(1);
		BranchNode firstChild = tree.getNodeById(2);
		BranchNode sibling = tree.getNodeById(3);
		assertTrue(midTrunk != null && firstChild != null && sibling != null, "Expected starter nodes 1, 2, 3");

		double parentVigorBefore = midTrunk.getVigor();
		double siblingVigorBefore = sibling.getVigor();

		// Add a grandchild under firstChild to verify recursive subtree pruning
		BranchNode grandchild = tree.addChildNode(firstChild, 10.0, 1.5, 20.0, false);

		int prunedCount = tree.prune(firstChild.getId());
		assertEquals(2, prunedCount, "Pruning branch with one child should prune 2 nodes");
		assertTrue(firstChild.isPruned() && grandchild.isPruned(), "Target and descendant must be marked pruned");
		assertEquals(2, tree.getPrunedNodeCount(), "Pruned node count should reflect removed subtree");
		assertTrue(midTrunk.getVigor() > parentVigorBefore, "Parent vigor should increase after pruning");
		assertTrue(sibling.getVigor() > siblingVigorBefore, "Surviving sibling vigor should increase after pruning");
	}

	private static void testPruningProtectsRootAndInvalidIds() {
		BonsaiTree tree = new BonsaiTree(10L, BonsaiStyle.CLASSIC);
		int activeBefore = tree.getActiveNodes().size();

		assertEquals(0, tree.prune(0), "Root trunk must not be prunable");
		assertTrue(!tree.getRoot().isPruned(), "Root must remain unpruned");
		assertEquals(0, tree.prune(-1), "Negative node ID should return 0");
		assertEquals(0, tree.prune(9999), "Out-of-range node ID should return 0");
		assertEquals(activeBefore, tree.getActiveNodes().size(), "Active node count should be unchanged");

		int firstPrune = tree.prune(2);
		assertTrue(firstPrune > 0, "Valid non-root node should be prunable");
		assertEquals(0, tree.prune(2), "Pruning an already-pruned node should return 0");
	}

	private static void testInvalidStepDtIgnored() {
		BonsaiTree tree = new BonsaiTree(11L, BonsaiStyle.CLASSIC);
		double waterBefore = tree.getWaterLevel();

		tree.step(0.0, true);
		tree.step(-5.0, true);
		tree.step(Double.NaN, true);
		tree.step(Double.POSITIVE_INFINITY, true);

		assertNear(0.0, tree.getAgeHours(), 1e-9, "Invalid dtHours should not change age");
		assertNear(waterBefore, tree.getWaterLevel(), 1e-9, "Invalid dtHours should not change water");
	}

	private static void testNullStyleRejected() {
		assertThrows(IllegalArgumentException.class,
				() -> new BonsaiTree(1L, null),
				"Constructor should reject null BonsaiStyle");
		BonsaiTree tree = new BonsaiTree(1L, BonsaiStyle.CLASSIC);
		assertThrows(IllegalArgumentException.class,
				() -> tree.setStyle(null),
				"setStyle should reject null BonsaiStyle");
	}

	private static void testBonsaiStyleFromName() {
		assertEquals(BonsaiStyle.CLASSIC, BonsaiStyle.fromName("classic"), "Lowercase name should parse");
		assertEquals(BonsaiStyle.CASCADE, BonsaiStyle.fromName("  CASCADE  "), "Trimmed uppercase name should parse");
		assertThrows(IllegalArgumentException.class, () -> BonsaiStyle.fromName(null), "Null name should throw");
		assertThrows(IllegalArgumentException.class, () -> BonsaiStyle.fromName("   "), "Blank name should throw");
		assertThrows(IllegalArgumentException.class, () -> BonsaiStyle.fromName("windswept"), "Unknown style should throw");
	}

	// --- Simulation & strategy tests ---

	private static void testClassicVsCascadeStrategies() {
		BonsaiTree classic = new BonsaiTree(77L, BonsaiStyle.CLASSIC);
		BonsaiTree cascade = new BonsaiTree(77L, BonsaiStyle.CASCADE);

		assertTrue(Math.abs(classic.getRoot().getLength() - cascade.getRoot().getLength()) > 1.0,
				"Classic and Cascade should have distinct starter root lengths");
		assertTrue(cascade.getRoot().getAngleDeg() >= 14.0,
				"Cascade root should lean sharply as designed");
		assertEquals(1, classic.getRoot().getActiveChildCount(), "Classic starter has 1 mid-trunk child on root");
		assertEquals(2, cascade.getRoot().getActiveChildCount(), "Cascade starter has 2 children on root");

		for (int i = 0; i < 300; i++) {
			classic.step(0.25, false);
			cascade.step(0.25, false);
		}
		assertTrue(classic.getRoot().getLength() > cascade.getRoot().getLength(),
				"Grown Classic trunk should elongate further than Cascade trunk");
		assertTrue(classic.getActiveNodes().size() > 4 && cascade.getActiveNodes().size() > 4,
				"Both strategies should grow new branches over time");
	}

	private static void testEngineAdvanceTimeChunkingAndNotify() {
		GrowthEngine engine = new GrowthEngine(101L, BonsaiStyle.CLASSIC);
		AtomicInteger notifications = new AtomicInteger(0);
		engine.setOnChange(notifications::incrementAndGet);

		int steps = engine.advanceTime(1.0);
		assertEquals(4, steps, "1.0 sim hour should split into 4 steps of MAX_STEP_HOURS (0.25)");
		assertEquals(1, notifications.get(), "advanceTime should fire onChange once per call");
		assertNear(1.0, engine.getTree().getAgeHours(), 1e-9, "Tree age should be 1.0 hour");

		assertEquals(0, engine.advanceTime(0.0), "Zero simHours should perform 0 steps");
		assertEquals(0, engine.advanceTime(-2.0), "Negative simHours should perform 0 steps");
		assertEquals(0, engine.update(Double.NaN), "NaN dt should perform 0 steps");
		assertEquals(0, engine.update(Double.POSITIVE_INFINITY), "Infinite dt should perform 0 steps");
		assertEquals(1, notifications.get(), "No-op updates should not fire onChange");
	}

	private static void testEngineTimeScaleBoundsAndValidation() {
		GrowthEngine engine = new GrowthEngine(5L, BonsaiStyle.CLASSIC);
		engine.setTimeScale(9999.0);
		assertNear(GrowthEngine.MAX_TIME_SCALE, engine.getTimeScale(), 1e-9, "timeScale should clamp to MAX_TIME_SCALE");

		engine.setTimeScale(0.0);
		assertNear(0.0, engine.getTimeScale(), 1e-9, "timeScale of 0.0 should be allowed");

		assertThrows(IllegalArgumentException.class, () -> engine.setTimeScale(-1.0), "Negative timeScale should throw");
		assertThrows(IllegalArgumentException.class, () -> engine.setTimeScale(Double.NaN), "NaN timeScale should throw");
		assertThrows(IllegalArgumentException.class, () -> engine.setTimeScale(Double.POSITIVE_INFINITY),
				"Infinite timeScale should throw");
	}

	private static void testEngineAutoWaterMode() {
		GrowthEngine engine = new GrowthEngine(88L, BonsaiStyle.CASCADE);
		engine.autoWaterEnable(true);
		assertTrue(engine.isAutoWaterEnabled(), "Auto water should be enabled");
		assertNear(BonsaiTree.MAX_WATER, engine.getTree().getWaterLevel(), 1e-9, "Enabling auto-water fills soil");

		engine.advanceTime(100.0);
		assertNear(BonsaiTree.MAX_WATER, engine.getTree().getWaterLevel(), 1e-9,
				"Auto-water should keep water at 100% during growth");
	}

	private static void testEngineResetAndStyleSwitch() {
		GrowthEngine engine = new GrowthEngine(10L, BonsaiStyle.CLASSIC);
		engine.setStyle(BonsaiStyle.CASCADE);
		assertEquals(BonsaiStyle.CASCADE, engine.getStyle(), "Style should switch to Cascade");

		engine.autoWaterEnable(true);
		engine.advanceTime(25.0);
		engine.resetTree(20L, null);
		assertEquals(20L, engine.getTree().getSeed(), "resetTree should apply new seed");
		assertEquals(BonsaiStyle.CASCADE, engine.getStyle(), "resetTree with null style should preserve current style");
		assertNear(0.0, engine.getTree().getAgeHours(), 1e-9, "resetTree should reset age to 0");
		assertNear(BonsaiTree.MAX_WATER, engine.getTree().getWaterLevel(), 1e-9,
				"resetTree should keep water full when auto-water is enabled");
	}

	private static void testEngineLoadStateRejectsNullTree() {
		GrowthEngine engine = new GrowthEngine(1L, BonsaiStyle.CLASSIC);
		BonsaiTree original = engine.getTree();
		assertThrows(IllegalArgumentException.class,
				() -> engine.loadState(null, 10.0),
				"loadState should reject a null BonsaiTree");
		assertThrows(IllegalArgumentException.class,
				() -> engine.loadState(new BonsaiTree(2L, BonsaiStyle.CASCADE), -1.0),
				"loadState should reject negative timeScale");
		assertEquals(original, engine.getTree(), "Failed loadState should leave active tree untouched");
	}

	private static void testSimulationThreadLifecycle() throws Exception {
		GrowthEngine engine = new GrowthEngine(33L, BonsaiStyle.CLASSIC);
		engine.setTimeScale(100.0);
		SimulationThread thread = new SimulationThread(engine, 5);
		try {
			thread.start();

			// Wait up to 1 second for background ticks to advance tree age
			long deadline = System.currentTimeMillis() + 1000;
			while (engine.getTree().getAgeHours() <= 0.0 && System.currentTimeMillis() < deadline) {
				Thread.sleep(10);
			}
			assertTrue(engine.getTree().getAgeHours() > 0.0, "SimulationThread should advance tree age");

			// Pause and verify age freezes
			thread.setPaused(true);
			assertTrue(thread.isPaused(), "Thread should report paused");
			Thread.sleep(30);
			double pausedAge = engine.getTree().getAgeHours();
			Thread.sleep(60);
			assertNear(pausedAge, engine.getTree().getAgeHours(), 1e-9, "Age must not advance while paused");

			// Resume and verify age advances again
			thread.setPaused(false);
			deadline = System.currentTimeMillis() + 1000;
			while (engine.getTree().getAgeHours() <= pausedAge && System.currentTimeMillis() < deadline) {
				Thread.sleep(10);
			}
			assertTrue(engine.getTree().getAgeHours() > pausedAge, "Age should resume advancing after unpause");
		} finally {
			thread.finish();
			thread.join(1000);
		}
		assertTrue(!thread.isAlive(), "SimulationThread should terminate cleanly after finish()");
	}

	// --- Storage & I/O tests ---

	private static void testSaveAndLoadRoundtrip() throws Exception {
		BonsaiStorage storage = new BonsaiStorage();
		Path tempDir = Files.createTempDirectory("bonsai-test-");
		Path saveFile = tempDir.resolve("nested").resolve("roundtrip.bonsai");

		try {
			BonsaiTree original = new BonsaiTree(2026L, BonsaiStyle.CASCADE);
			for (int i = 0; i < 120; i++) {
				original.step(0.25, true);
			}
			original.prune(2);

			double savedScale = 42.5;
			storage.save(saveFile, original, savedScale);
			assertTrue(Files.exists(saveFile), "Save file should be created (including parent dirs)");

			BonsaiStorage.LoadedState loaded = storage.load(saveFile);
			assertNear(savedScale, loaded.timeScale, 1e-9, "Loaded timeScale should match saved value");
			assertEquals(original.getSeed(), loaded.tree.getSeed(), "Seed should survive roundtrip");
			assertEquals(original.getStyle(), loaded.tree.getStyle(), "Style should survive roundtrip");
			assertNear(original.getAgeHours(), loaded.tree.getAgeHours(), 1e-9, "Age should survive roundtrip");
			assertNear(original.getWaterLevel(), loaded.tree.getWaterLevel(), 1e-9, "Water should survive roundtrip");
			assertEquals(original.getActiveBranchCount(), loaded.tree.getActiveBranchCount(),
					"Active branch count should survive roundtrip");
			assertEquals(original.getPrunedNodeCount(), loaded.tree.getPrunedNodeCount(),
					"Pruned node count should survive roundtrip");

			// Verify transient GrowthStrategy was restored by stepping the reloaded tree
			double ageBefore = loaded.tree.getAgeHours();
			loaded.tree.step(0.25, false);
			assertTrue(loaded.tree.getAgeHours() > ageBefore, "Reloaded tree should continue growing without NPE");
		} finally {
			deleteRecursively(tempDir);
		}
	}

	private static void testEnsureDefaultExtension() {
		Path plain = Path.of("my_tree");
		assertEquals(Path.of("my_tree.bonsai"), BonsaiStorage.ensureDefaultExtension(plain),
				"Missing extension should append .bonsai");

		Path already = Path.of("my_tree.bonsai");
		assertEquals(already, BonsaiStorage.ensureDefaultExtension(already),
				"Existing .bonsai extension should not be duplicated");

		Path upper = Path.of("my_tree.BONSAI");
		assertEquals(upper, BonsaiStorage.ensureDefaultExtension(upper),
				"Case-insensitive .BONSAI extension should not be duplicated");
	}

	private static void testStorageRejectsInvalidFilesAndPayloads() throws Exception {
		BonsaiStorage storage = new BonsaiStorage();
		Path tempDir = Files.createTempDirectory("bonsai-err-");

		try {
			// 0. Null file path
			assertThrows(IllegalArgumentException.class, () -> storage.load(null),
					"Null file path should throw IllegalArgumentException");

			// 1. Non-existent file
			Path missing = tempDir.resolve("does_not_exist.bonsai");
			assertThrows(FileNotFoundException.class, () -> storage.load(missing),
					"Missing file should throw FileNotFoundException");

			// 2. Directory instead of file
			assertThrows(IOException.class, () -> storage.load(tempDir),
					"Directory path should throw IOException");

			// 3. Empty file
			Path emptyFile = tempDir.resolve("empty.bonsai");
			Files.write(emptyFile, new byte[0]);
			assertThrows(IOException.class, () -> storage.load(emptyFile),
					"Empty file should throw IOException");

			// 4. Corrupted / plain-text file
			Path corruptFile = tempDir.resolve("corrupt.bonsai");
			Files.write(corruptFile, "not a serialized bonsai".getBytes(StandardCharsets.UTF_8));
			assertThrows(IOException.class, () -> storage.load(corruptFile),
					"Corrupted file should throw IOException");

			// 5. Wrong serialized class (String instead of LoadedState)
			Path wrongTypeFile = tempDir.resolve("wrong_type.bonsai");
			writeSerialized(wrongTypeFile, "not a LoadedState");
			assertThrows(IOException.class, () -> storage.load(wrongTypeFile),
					"Wrong serialized class should throw IOException");

			// 6. LoadedState with null tree
			Path nullTreeFile = tempDir.resolve("null_tree.bonsai");
			writeSerialized(nullTreeFile, new BonsaiStorage.LoadedState(null, 1.0));
			assertThrows(IOException.class, () -> storage.load(nullTreeFile),
					"LoadedState with null tree should throw IOException");

			// 7. LoadedState with invalid timeScale (negative, NaN, Infinity)
			for (double badScale : new double[] { -5.0, Double.NaN, Double.POSITIVE_INFINITY }) {
				Path badScaleFile = tempDir.resolve("bad_scale_" + Double.doubleToRawLongBits(badScale) + ".bonsai");
				writeSerialized(badScaleFile, new BonsaiStorage.LoadedState(new BonsaiTree(1L, BonsaiStyle.CLASSIC), badScale));
				assertThrows(IOException.class, () -> storage.load(badScaleFile),
						"LoadedState with invalid timeScale (" + badScale + ") should throw IOException");
			}
		} finally {
			deleteRecursively(tempDir);
		}
	}

	private static void testStorageSaveRejectsNullTree() throws Exception {
		BonsaiStorage storage = new BonsaiStorage();
		Path tempDir = Files.createTempDirectory("bonsai-null-");
		try {
			Path target = tempDir.resolve("bad.bonsai");
			BonsaiTree validTree = new BonsaiTree(1L, BonsaiStyle.CLASSIC);
			assertThrows(IllegalArgumentException.class,
					() -> storage.save(null, validTree, 1.0),
					"save should reject a null file path");
			assertThrows(IllegalArgumentException.class,
					() -> storage.save(target, null, 1.0),
					"save should reject a null BonsaiTree");
			assertThrows(IllegalArgumentException.class,
					() -> storage.save(target, validTree, Double.NaN),
					"save should reject NaN timeScale");
			assertTrue(!Files.exists(target), "Failed save should not leave a corrupt file on disk");
		} finally {
			deleteRecursively(tempDir);
		}
	}

	private static void writeSerialized(Path file, Object obj) throws IOException {
		try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file))) {
			out.writeObject(obj);
		}
	}

	private static void deleteRecursively(Path root) throws IOException {
		if (!Files.exists(root)) {
			return;
		}
		try (var stream = Files.walk(root)) {
			stream.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
				try {
					Files.deleteIfExists(p);
				} catch (IOException ignored) {
				}
			});
		}
	}
}
