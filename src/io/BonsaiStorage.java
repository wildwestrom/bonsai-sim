package io;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import model.BonsaiTree;

// Saves and loads bonsai simulator state using Java object serialization.
public class BonsaiStorage {
	public static final String DEFAULT_EXTENSION = ".bonsai";

	// Makes sure that when the user types a file path, it always has the .bonsai
	// extension.
	// I don't really care what the extension is when we read.
	public static Path ensureDefaultExtension(Path path) {
		Path fileName = path.getFileName();
		if (fileName == null) {
			return path;
		}
		String name = fileName.toString();
		if (name.toLowerCase(Locale.ROOT).endsWith(DEFAULT_EXTENSION)) {
			return path;
		}
		return path.resolveSibling(name + DEFAULT_EXTENSION);
	}

	public static class LoadedState implements Serializable {
		// Version stamp read via reflection by ObjectInputStream/ObjectOutputStream so
		// minor class edits don't break saved files.
		private static final long serialVersionUID = 1L;

		public final BonsaiTree tree;
		public final double timeScale;

		public LoadedState(BonsaiTree tree, double timeScale) {
			this.tree = tree;
			this.timeScale = timeScale;
		}
	}

	// Saves the given tree and timescale.
	public void save(Path filePath, BonsaiTree tree, double timeScale) throws IOException {
		if (filePath == null) {
			throw new IllegalArgumentException("File path cannot be null.");
		}
		if (tree == null) {
			throw new IllegalArgumentException("BonsaiTree cannot be null.");
		}
		if (Double.isNaN(timeScale) || Double.isInfinite(timeScale) || timeScale < 0.0) {
			throw new IllegalArgumentException("Invalid timeScale: " + timeScale);
		}
		Path parent = filePath.toAbsolutePath().getParent();
		if (parent != null && !Files.exists(parent)) {
			Files.createDirectories(parent);
		}

		try (ObjectOutputStream out = new ObjectOutputStream(
				new BufferedOutputStream(Files.newOutputStream(filePath)))) {
			out.writeObject(new LoadedState(tree, timeScale));
		}
	}

	// Loads a bonsai state file from filePath.
	public LoadedState load(Path filePath) throws IOException {
		if (filePath == null) {
			throw new IllegalArgumentException("File path cannot be null.");
		}
		if (!Files.exists(filePath)) {
			throw new FileNotFoundException("Bonsai save file does not exist: " + filePath);
		}
		if (Files.isDirectory(filePath)) {
			throw new IOException("Expected a file, but path is a directory: " + filePath);
		}

		try (ObjectInputStream in = new ObjectInputStream(
				new BufferedInputStream(Files.newInputStream(filePath)))) {
			LoadedState state = (LoadedState) in.readObject();
			if (state == null || state.tree == null || state.tree.getRoot() == null) {
				throw new IOException("Save file contains an invalid bonsai state.");
			}
			if (Double.isNaN(state.timeScale) || Double.isInfinite(state.timeScale) || state.timeScale < 0.0) {
				throw new IOException("Save file contains an invalid timeScale: " + state.timeScale);
			}
			return state;
		} catch (ClassNotFoundException | ClassCastException e) {
			throw new IOException("Invalid or incompatible bonsai save file.", e);
		}
	}
}
