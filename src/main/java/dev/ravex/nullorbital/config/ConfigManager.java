package dev.ravex.nullorbital.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads config/nullorbital.json. {@link #current()} is what every Orbital activation reads, so a changed
 * file (picked up automatically via modification time) or /nullorbital reload applies to the NEXT use.
 * A broken file never replaces a working config.
 */
public final class ConfigManager {
	private static final Logger LOG = LoggerFactory.getLogger("nullorbital");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

	private static volatile OrbitalConfig current = new OrbitalConfig();
	private static volatile FileTime loadedAt = null;
	private static volatile long lastBadMtime = -1L;

	public record Result(boolean ok, List<String> messages) {}

	private ConfigManager() {}

	public static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("nullorbital.json");
	}

	/** Config snapshot for one activation. Cheap: one mtime check, reload only if the file changed. */
	public static OrbitalConfig current() {
		try {
			Path p = file();
			if (Files.exists(p)) {
				FileTime t = Files.getLastModifiedTime(p);
				if (!t.equals(loadedAt) && t.toMillis() != lastBadMtime) {
					Result r = reload();
					if (!r.ok()) lastBadMtime = t.toMillis();
					for (String m : r.messages()) LOG.warn("[config] {}", m);
				}
			}
		} catch (IOException ignored) {
			// keep using the last good config
		}
		return current;
	}

	public static synchronized Result reload() {
		Path p = file();
		List<String> msgs = new ArrayList<>();
		if (!Files.exists(p)) {
			OrbitalConfig d = new OrbitalConfig();
			try {
				write(d);
				current = d;
				loadedAt = Files.getLastModifiedTime(p);
				msgs.add("Created default config at " + p);
				return new Result(true, msgs);
			} catch (IOException e) {
				current = d;
				msgs.add("Could not write default config: " + e.getMessage());
				return new Result(false, msgs);
			}
		}
		try (Reader r = Files.newBufferedReader(p)) {
			OrbitalConfig c = GSON.fromJson(r, OrbitalConfig.class);
			if (c == null) throw new JsonParseException("file is empty");
			msgs.addAll(c.sanitize());
			current = c;
			loadedAt = Files.getLastModifiedTime(p);
			lastBadMtime = -1L;
			return new Result(true, msgs);
		} catch (IOException | JsonParseException e) {
			msgs.add("Could not read nullorbital.json (" + e.getMessage() + "). Previous values stay active.");
			return new Result(false, msgs);
		}
	}

	/** Applies an edit to a copy, validates it, saves it, then swaps it in atomically. */
	public static synchronized List<String> update(Consumer<OrbitalConfig> edit) throws IOException {
		OrbitalConfig copy = GSON.fromJson(GSON.toJson(current), OrbitalConfig.class);
		edit.accept(copy);
		List<String> notes = copy.sanitize();
		write(copy);
		current = copy;
		loadedAt = Files.getLastModifiedTime(file());
		return notes;
	}

	private static void write(OrbitalConfig c) throws IOException {
		Path p = file();
		Files.createDirectories(p.getParent());
		try (Writer w = Files.newBufferedWriter(p)) {
			GSON.toJson(c, w);
		}
	}
}
