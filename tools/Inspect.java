import com.sun.source.util.JavacTask;

import javax.tools.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;

/** Type-check the Android sources without invoking Gradle, code generation, dexing or packaging. */
public final class Inspect {
    public static void main(String[] args) throws Exception {
        Path sdk = Path.of(args[0]);
        if (!Files.isRegularFile(sdk)) throw new IllegalArgumentException("Supply the API 37 android.jar path");
        var compiler = ToolProvider.getSystemJavaCompiler();
        var issues = new DiagnosticCollector<JavaFileObject>();
        try (var paths = Files.walk(Path.of("app/src/main/java"));
             var manager = compiler.getStandardFileManager(issues, null, StandardCharsets.UTF_8)) {
            var sources = paths.filter(path -> path.toString().endsWith(".java")).sorted().toList();
            var task = (JavacTask)compiler.getTask(null, manager, issues,
                    List.of("--release","17","-proc:none","-Xlint:all","-classpath", sdk.toString()),
                    null, manager.getJavaFileObjectsFromPaths(sources));
            task.parse();
            task.analyze();
            issues.getDiagnostics().forEach(System.err::println);
            if (issues.getDiagnostics().stream().anyMatch(d -> d.getKind() == Diagnostic.Kind.ERROR))
                System.exit(1);
            System.out.println("Analyzed " + sources.size() + " Java sources, " +
                    issues.getDiagnostics().size() + " diagnostics. No Android classes generated.");
        }
    }
}
