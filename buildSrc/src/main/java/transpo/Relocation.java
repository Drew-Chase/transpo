package transpo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/** Moves our classes to other packages. Names of classes are written with slashes here. */
final class Relocation {
	static final String BASE = "com/github/drewchase/fabric/transpo/";
	private static final int API = Opcodes.ASM9;
	/** The same for every build, so the same input gives the same jar. */
	private static final FileTime TIME = FileTime.fromMillis(315_619_200_000L);

	private Relocation() {
	}

	/** Changes every name that a class mentions, also in its text, where reflection finds classes. */
	static byte[] apply(byte[] bytes, UnaryOperator<String> names, boolean open) {
		ClassWriter writer = new ClassWriter(0);
		Remapper remapper = new Remapper(API) {
			@Override
			public String map(String name) {
				return names.apply(name);
			}

			@Override
			public Object mapValue(Object value) {
				if (!(value instanceof String text)) return super.mapValue(value);
				String name = text.replace('.', '/');
				if (text.indexOf('/') >= 0 || !name.startsWith(BASE)) return value;
				return names.apply(name).replace('/', '.');
			}
		};
		new ClassReader(bytes).accept(new ClassRemapper(API, new Slimmer(open ? new Opener(writer) : writer), remapper) {
		}, 0);
		return writer.toByteArray();
	}

	/** Leaves out the names of parameters and variables, which differ between loaders. Line numbers stay for crash reports. */
	private static final class Slimmer extends ClassVisitor {
		private Slimmer(ClassVisitor next) {
			super(API, next);
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			return new MethodVisitor(API, super.visitMethod(access, name, descriptor, signature, exceptions)) {
				@Override
				public void visitParameter(String parameter, int parameterAccess) {
				}

				@Override
				public void visitLocalVariable(String variable, String type, String generic, Label start, Label end, int index) {
				}
			};
		}
	}

	/**
	 * Lets our classes use each other after some of them moved to another package. Everything that was open to the package or to
	 * subclasses becomes public, and a sealed type gives up its list, which only allows classes of its own package.
	 */
	private static final class Opener extends ClassVisitor {
		private Opener(ClassVisitor next) {
			super(API, next);
		}

		private static int open(int access) {
			return (access & Opcodes.ACC_PRIVATE) != 0 ? access : access & ~Opcodes.ACC_PROTECTED | Opcodes.ACC_PUBLIC;
		}

		@Override
		public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
			super.visit(version, open(access), name, signature, superName, interfaces);
		}

		@Override
		public void visitInnerClass(String name, String outerName, String innerName, int access) {
			super.visitInnerClass(name, outerName, innerName, name.startsWith(BASE) ? open(access) : access);
		}

		@Override
		public void visitPermittedSubclass(String permittedSubclass) {
		}

		@Override
		public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
			return super.visitField(open(access), name, descriptor, signature, value);
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			return super.visitMethod(name.equals("<clinit>") ? access : open(access), name, descriptor, signature, exceptions);
		}
	}

	static Map<String, byte[]> read(Path jar) throws IOException {
		Map<String, byte[]> files = new TreeMap<>();
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			for (ZipEntry entry : zip.stream().collect(Collectors.toList())) {
				if (!entry.isDirectory()) files.put(entry.getName(), zip.getInputStream(entry).readAllBytes());
			}
		}
		return files;
	}

	static void write(Path jar, Map<String, byte[]> files) throws IOException {
		Files.createDirectories(jar.getParent());
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
			zip.setLevel(Deflater.BEST_COMPRESSION);
			// Some loaders only read a manifest that comes first.
			if (files.containsKey("META-INF/MANIFEST.MF")) put(zip, "META-INF/MANIFEST.MF", files.get("META-INF/MANIFEST.MF"));
			files.forEach((name, bytes) -> {
				if (!name.equals("META-INF/MANIFEST.MF")) put(zip, name, bytes);
			});
		}
	}

	private static void put(ZipOutputStream zip, String name, byte[] bytes) {
		try {
			ZipEntry entry = new ZipEntry(name);
			entry.setLastModifiedTime(TIME);
			zip.putNextEntry(entry);
			zip.write(bytes);
			zip.closeEntry();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
