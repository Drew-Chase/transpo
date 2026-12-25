package transpo;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/** Finds pictures that look different from those of another version. */
final class Pictures {
	/** A panel or a pump area that is not drawn changes 8 to 10 percent of the pixels. */
	private static final double LIMIT = 0.03;
	/** Clouds, grass and shadows look a bit different in every version, but hardly ever by more than this. */
	private static final int TOLERANCE = 64;
	/** Moves all the time, so it never looks the same twice. */
	private static final List<String> MOVING = List.of("world_portal_waves.png");

	/** From 1.20.5 on, the game blurs what is behind a screen without slots. Only the panel in the middle can be compared. */
	private static final String PANEL = "settings";
	private static final double PANEL_WIDTH = 0.44, PANEL_HEIGHT = 0.48;

	private Pictures() {
	}

	static List<String> compare(Path pictures, Path reference) throws IOException {
		try (Stream<Path> files = Files.list(pictures)) {
			return files.filter(file -> !MOVING.contains(file.getFileName().toString())).sorted().toList().parallelStream()
				.map(file -> compareOne(file, reference.resolve(file.getFileName()))).filter(problem -> !problem.isEmpty()).toList();
		}
	}

	private static String compareOne(Path file, Path expected) {
		if (!Files.exists(expected)) return "";
		double share = difference(crop(file), crop(expected));
		return share <= LIMIT ? "" : String.format(Locale.ROOT, "%s: %.1f%% differs from %s", file, share * 100, expected);
	}

	private static BufferedImage read(Path file) {
		try {
			return ImageIO.read(file.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static BufferedImage crop(Path file) {
		BufferedImage picture = read(file);
		if (!file.getFileName().toString().startsWith(PANEL)) return picture;
		int width = (int) (picture.getWidth() * PANEL_WIDTH), height = (int) (picture.getHeight() * PANEL_HEIGHT);
		return picture.getSubimage((picture.getWidth() - width) / 2, (picture.getHeight() - height) / 2, width, height);
	}

	private static double difference(BufferedImage first, BufferedImage second) {
		int width = first.getWidth(), height = first.getHeight();
		if (width != second.getWidth() || height != second.getHeight()) return 1;
		int[] a = first.getRGB(0, 0, width, height, null, 0, width), b = second.getRGB(0, 0, width, height, null, 0, width);
		int different = 0;
		for (int i = 0; i < a.length; i++) {
			// The corner with the hand, because the skin of a new player differs between versions.
			if (i % width > width * 0.65 && i / width > height * 0.65) continue;
			if (far(a[i] >> 16, b[i] >> 16) || far(a[i] >> 8, b[i] >> 8) || far(a[i], b[i])) different++;
		}
		return (double) different / a.length;
	}

	private static boolean far(int first, int second) {
		return Math.abs((first & 0xFF) - (second & 0xFF)) > TOLERANCE;
	}
}
