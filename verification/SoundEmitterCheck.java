import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Source-level guard against registered sound events that have no gameplay call site. */
public final class SoundEmitterCheck {
    private static final Path SOURCE_ROOT = Path.of("src/main/java");
    private static final Path REGISTRY = SOURCE_ROOT.resolve("io/github/lexlavelock/vorax/Vorax.java");
    private static final Pattern REGISTRATION =
        Pattern.compile("\\b([A-Z][A-Z0-9_]*)\\s*=\\s*sound\\(\\\"([a-z0-9_]+)\\\"\\)");

    private SoundEmitterCheck() {}

    public static void main(String[] args) throws IOException {
        String registry = stripComments(Files.readString(REGISTRY));
        Map<String, String> events = new LinkedHashMap<>();
        Matcher matcher = REGISTRATION.matcher(registry);
        while (matcher.find()) {
            String constant = matcher.group(1);
            String eventId = matcher.group(2);
            String previous = events.putIfAbsent(constant, eventId);
            if (previous != null) {
                throw new AssertionError("Duplicate sound supplier constant: " + constant);
            }
        }
        if (events.size() != 23) {
            throw new AssertionError("Expected 23 registered sound suppliers, found " + events.size());
        }

        List<Source> sources = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(SOURCE_ROOT)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java"))
                .filter(p -> !p.equals(REGISTRY)).sorted().toList()) {
                sources.add(new Source(path, stripComments(Files.readString(path))));
            }
        }

        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> event : events.entrySet()) {
            Pattern reference = Pattern.compile("\\bVorax\\." + Pattern.quote(event.getKey()) + "\\b");
            List<String> emitters = new ArrayList<>();
            for (Source source : sources) {
                if (reference.matcher(source.code()).find()) {
                    emitters.add(SOURCE_ROOT.relativize(source.path()).toString().replace('\\', '/'));
                }
            }
            if (emitters.isEmpty()) {
                missing.add(event.getValue() + " (Vorax." + event.getKey() + ")");
            }
        }

        if (!missing.isEmpty()) {
            throw new AssertionError("Registered sound events have no production source reference: "
                + String.join(", ", missing));
        }
        System.out.println("PASS " + events.size()
            + " registered sound events have production source references outside Vorax.java");
    }

    private static String stripComments(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", "")
            .replaceAll("(?m)//.*$", "");
    }

    private record Source(Path path, String code) {}
}
