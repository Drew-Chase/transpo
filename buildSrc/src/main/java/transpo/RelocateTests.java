package transpo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Makes the tests of one target use its classes where {@link FlatJar} has put them. */
@CacheableTask
public abstract class RelocateTests extends DefaultTask {
	@Input
	public abstract Property<String> getTarget();

	@InputFile
	@PathSensitive(PathSensitivity.NONE)
	public abstract RegularFileProperty getTests();

	@InputDirectory
	@PathSensitive(PathSensitivity.RELATIVE)
	public abstract DirectoryProperty getNames();

	@OutputFile
	public abstract RegularFileProperty getOutput();

	@TaskAction
	public void relocate() throws IOException {
		Map<String, String> moved = new HashMap<>();
		for (String line : Files.readAllLines(getNames().file(getTarget().get() + ".txt").get().getAsFile().toPath())) {
			String[] parts = line.split(" ");
			moved.put(parts[0], parts[1]);
		}
		Map<String, byte[]> files = Relocation.read(getTests().get().getAsFile().toPath());
		files.replaceAll((path, bytes) -> path.endsWith(".class") ? Relocation.apply(bytes, name -> moved.getOrDefault(name, name), false) : bytes);
		Path output = getOutput().get().getAsFile().toPath();
		Relocation.write(output, files);
	}
}
