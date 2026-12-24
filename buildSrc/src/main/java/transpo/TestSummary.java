package transpo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

/** Prints one line per target. A target without a report did not run, which counts as failed. */
@DisableCachingByDefault(because = "Only prints")
public abstract class TestSummary extends DefaultTask {
	/** Report files by target. */
	@Input
	public abstract MapProperty<String, String> getReports();

	public TestSummary() {
		getOutputs().upToDateWhen(task -> false);
	}

	@TaskAction
	public void print() throws IOException {
		int failed = 0;
		StringBuilder table = new StringBuilder("\n");
		for (Map.Entry<String, String> entry : new TreeMap<>(getReports().get()).entrySet()) {
			Path report = Path.of(entry.getValue());
			String result = Files.exists(report) ? Files.readString(report).strip() : "failed: did not run";
			if (!result.startsWith("passed")) failed++;
			table.append(String.format("%-18s %s%n", entry.getKey(), result));
		}
		getLogger().lifecycle("{}\n{} of {} targets passed", table, getReports().get().size() - failed, getReports().get().size());
		if (failed > 0) throw new GradleException(failed + " targets failed");
	}
}
