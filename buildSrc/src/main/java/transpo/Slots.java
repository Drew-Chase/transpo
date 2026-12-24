package transpo;

import org.gradle.api.services.BuildService;
import org.gradle.api.services.BuildServiceParameters;

/** Limits how many tasks that use it run at the same time. */
public abstract class Slots implements BuildService<BuildServiceParameters.None> {
}
