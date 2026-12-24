package transpo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Writes the file that says which model an item uses, one for each item model. Minecraft wants them since 1.21.4 and ignores them before. */
@CacheableTask
public abstract class ItemDefinitions extends DefaultTask {
	@InputDirectory
	@PathSensitive(PathSensitivity.NAME_ONLY)
	public abstract DirectoryProperty getModels();

	@OutputDirectory
	public abstract DirectoryProperty getOutput();

	@TaskAction
	public void write() throws IOException {
		Path output = getOutput().get().getAsFile().toPath();
		GameFiles.delete(output);
		Files.createDirectories(output);
		List<Path> models;
		try (Stream<Path> found = Files.list(getModels().get().getAsFile().toPath())) {
			models = found.toList();
		}
		for (Path model : models) {
			String file = model.getFileName().toString();
			String name = file.substring(0, file.length() - ".json".length());
			Files.writeString(output.resolve(file), "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"transpo:item/" + name + "\"}}");
		}
	}
}
