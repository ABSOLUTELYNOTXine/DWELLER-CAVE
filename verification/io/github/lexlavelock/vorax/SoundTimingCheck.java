package io.github.lexlavelock.vorax;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/** Verifies that the procedural jaw envelope uses the same 20 Hz timeline as each OGG clip. */
public final class SoundTimingCheck {
    private static final Pattern SOUND = Pattern.compile("vorax:([a-zA-Z0-9_]+)");
    private static final Pattern EVENT = Pattern.compile(
        "\"([a-zA-Z0-9_]+)\"\\s*:\\s*\\{\\s*\"subtitle\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"sounds\"\\s*:\\s*\\[(.*?)\\]",
        Pattern.DOTALL);
    private static final Pattern EVENT_REFERENCE = Pattern.compile("\\bVorax\\.([A-Z][A-Z0-9_]*)\\b");
    private static final Pattern SOUND_REGISTRATION = Pattern.compile("\\b([A-Z][A-Z0-9_]*)\\s*=\\s*sound\\(\\\"([a-zA-Z0-9_]+)\\\"\\)");
    private static final Pattern SUBTITLE = Pattern.compile(
        "\"(subtitles\\.vorax\\.[a-zA-Z0-9_]+)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Set<String> NO_ENVELOPE = Set.of("bite0", "blow0", "rattle0", "scrape0");

    private SoundTimingCheck() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected the built mod JAR path and Java source directory.");
        Path jar = Path.of(args[0]);
        Path sourceDirectory = Path.of(args[1]);
        Set<String> clips = new LinkedHashSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var soundBank = zip.getEntry("assets/vorax/sounds.json");
            if (soundBank == null) throw new IllegalStateException("Missing sounds.json");
            String json;
            try (var in = zip.getInputStream(soundBank)) {
                json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            verifySoundEvents(zip,json);
            verifySoundEventEmitters(sourceDirectory,json);
            Matcher matcher = SOUND.matcher(json);
            while (matcher.find()) clips.add(matcher.group(1));
            if (clips.size() != 35) throw new IllegalStateException("Expected 35 unique clips, got " + clips.size());

            int checked = 0;
            for (String clip : clips) {
                String resource = "assets/vorax/sounds/" + clip + ".ogg";
                var entry = zip.getEntry(resource);
                if (entry == null || entry.getSize() <= 0) throw new IllegalStateException("Missing audio clip " + resource);
                byte[] ogg;
                try (var in = zip.getInputStream(entry)) {
                    ogg = in.readAllBytes();
                }
                OggInfo info = inspect(ogg, clip);
                String envelope = VoiceLevels.forClip(clip);
                String runtimePath = VoiceLevels.forClip("sounds/" + clip);
                String archivePath = VoiceLevels.forClip(resource);
                if (!envelope.equals(runtimePath) || !envelope.equals(archivePath)) {
                    throw new IllegalStateException(clip + ": runtime, resource and short clip paths resolve to different jaw envelopes");
                }
                if (NO_ENVELOPE.contains(clip)) {
                    if (!envelope.isEmpty()) throw new IllegalStateException(clip + " unexpectedly has a jaw envelope");
                    continue;
                }
                if (envelope.isEmpty()) throw new IllegalStateException("Missing jaw envelope for " + clip);
                for (int i = 0; i < envelope.length(); i++) {
                    if (Character.digit(envelope.charAt(i), 16) < 0) {
                        throw new IllegalStateException("Invalid envelope digit in " + clip + " at tick " + i);
                    }
                }
                long samplesPerTick = info.sampleRate / 20;
                long expectedTicks = (info.samples + samplesPerTick - 1) / samplesPerTick;
                long envelopeTicks = envelope.length() - 1L;
                if (Math.abs(expectedTicks - envelopeTicks) > 1) {
                    throw new IllegalStateException(clip + ": OGG duration is " + expectedTicks +
                        " ticks at 20 Hz, but jaw envelope spans " + envelopeTicks + " ticks");
                }
                checked++;
            }
            if (checked != clips.size() - NO_ENVELOPE.size()) {
                throw new IllegalStateException("Unexpected number of timed voice clips: " + checked);
            }
            System.out.println("Checked 20 Hz jaw timing and short/runtime/resource path resolution for " +
                checked + " voice clips; " + NO_ENVELOPE.size() + " non-vocal effects correctly have no envelope.");
        }
    }

    private static void verifySoundEvents(ZipFile zip,String soundJson)throws IOException{
        var languageEntry=zip.getEntry("assets/vorax/lang/en_us.json");
        if(languageEntry==null)throw new IllegalStateException("Missing English subtitle translations");
        String language;
        try(var in=zip.getInputStream(languageEntry)){
            language=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }

        Set<String> events=new LinkedHashSet<>();
        Set<String> subtitleKeys=new LinkedHashSet<>();
        Matcher eventMatcher=EVENT.matcher(soundJson);
        while(eventMatcher.find()){
            String event=eventMatcher.group(1);
            String subtitle=eventMatcher.group(2);
            String sounds=eventMatcher.group(3);
            if(!events.add(event))throw new IllegalStateException("Duplicate sound event: "+event);
            if(!subtitleKeys.add(subtitle))
                throw new IllegalStateException("A subtitle key is shared by multiple sound events: "+subtitle);
            if(!SOUND.matcher(sounds).find())
                throw new IllegalStateException("Sound event has no referenced clips: "+event);
        }
        if(events.size()!=23)
            throw new IllegalStateException("Expected 23 registered sound event definitions, got "+events.size());

        Set<String> translatedKeys=new LinkedHashSet<>();
        Matcher translationMatcher=SUBTITLE.matcher(language);
        while(translationMatcher.find()){
            String key=translationMatcher.group(1);
            String value=translationMatcher.group(2);
            if(value.isBlank())throw new IllegalStateException("Empty subtitle translation: "+key);
            if(!translatedKeys.add(key))throw new IllegalStateException("Duplicate subtitle translation: "+key);
        }
        for(String key:subtitleKeys){
            if(!translatedKeys.contains(key))
                throw new IllegalStateException("Sound event has no English subtitle: "+key);
        }
        for(String key:translatedKeys){
            if(!subtitleKeys.contains(key))
                throw new IllegalStateException("Orphan English sound subtitle: "+key);
        }
        System.out.println("Verified "+events.size()+" sound events and exact English subtitle coverage.");
    }

    private static void verifySoundEventEmitters(Path sourceDirectory,String soundJson)throws IOException{
        if(!Files.isDirectory(sourceDirectory))
            throw new IllegalStateException("Missing Java source directory: "+sourceDirectory);
        Set<String> events=new LinkedHashSet<>();
        Matcher eventMatcher=EVENT.matcher(soundJson);
        while(eventMatcher.find())events.add(eventMatcher.group(1));

        Path registrySource=sourceDirectory.resolve("Vorax.java");
        if(!Files.isRegularFile(registrySource))
            throw new IllegalStateException("Missing sound registration source: "+registrySource);
        Map<String,String> registered=new LinkedHashMap<>();
        Matcher registration=SOUND_REGISTRATION.matcher(Files.readString(registrySource,StandardCharsets.UTF_8));
        while(registration.find())registered.put(registration.group(1),registration.group(2));
        Set<String> registeredEvents=new LinkedHashSet<>(registered.values());
        Set<String> missingRegistrations=new LinkedHashSet<>(events);
        missingRegistrations.removeAll(registeredEvents);
        if(!missingRegistrations.isEmpty())
            throw new IllegalStateException("Sound events have no Vorax registration: "+missingRegistrations);

        Set<String> emitted=new LinkedHashSet<>();
        try(var sourceFiles=Files.walk(sourceDirectory)){
            for(Path source:sourceFiles.filter(Files::isRegularFile)
                    .filter(path->path.toString().endsWith(".java")).toList()){
                String java=Files.readString(source,StandardCharsets.UTF_8);
                Matcher references=EVENT_REFERENCE.matcher(java);
                while(references.find()){
                    String event=registered.get(references.group(1));
                    if(event!=null&&events.contains(event))emitted.add(event);
                }
            }
        }
        Set<String> unused=new LinkedHashSet<>(events);
        unused.removeAll(emitted);
        if(!unused.isEmpty())
            throw new IllegalStateException("Sound events have no gameplay emitter references: "+unused);
        System.out.println("Verified gameplay emitter references for all "+events.size()+" sound events.");
    }
    private record OggInfo(int sampleRate, int channels, long samples) {}

    private static OggInfo inspect(byte[] data, String clip) throws IOException {
        int offset = 0;
        long finalGranule = -1;
        ByteArrayOutputStream firstPacket = new ByteArrayOutputStream();
        boolean packetComplete = false;
        while (offset < data.length) {
            if (data.length - offset < 27 || data[offset] != 'O' || data[offset + 1] != 'g' ||
                data[offset + 2] != 'g' || data[offset + 3] != 'S') {
                throw new IOException("Invalid OGG page in " + clip + " at byte " + offset);
            }
            if (data[offset + 4] != 0) throw new IOException("Unsupported OGG version in " + clip);
            long granule = ByteBuffer.wrap(data, offset + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();
            if (granule >= 0) finalGranule = Math.max(finalGranule, granule);
            int segments = Byte.toUnsignedInt(data[offset + 26]);
            int table = offset + 27;
            int body = table + segments;
            if (body > data.length) throw new IOException("Truncated OGG segment table in " + clip);
            int payloadLength = 0;
            for (int i = 0; i < segments; i++) payloadLength += Byte.toUnsignedInt(data[table + i]);
            int pageEnd = body + payloadLength;
            if (pageEnd > data.length) throw new IOException("Truncated OGG payload in " + clip);
            if (!packetComplete) {
                int cursor = body;
                for (int i = 0; i < segments; i++) {
                    int length = Byte.toUnsignedInt(data[table + i]);
                    firstPacket.write(data, cursor, length);
                    cursor += length;
                    if (length < 255) {
                        packetComplete = true;
                        break;
                    }
                }
            }
            offset = pageEnd;
        }
        byte[] header = firstPacket.toByteArray();
        if (!packetComplete || header.length < 16 || header[0] != 1 ||
            !new String(header, 1, 6, StandardCharsets.US_ASCII).equals("vorbis")) {
            throw new IOException("Missing Vorbis identification packet in " + clip);
        }
        int channels = Byte.toUnsignedInt(header[11]);
        long rate = Integer.toUnsignedLong(ByteBuffer.wrap(header, 12, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());
        if (channels != 1) throw new IOException(clip + " must be mono for jaw.py envelope generation, got " + channels + " channels");
        if (rate < 20 || rate > Integer.MAX_VALUE || finalGranule <= 0) {
            throw new IOException("Invalid Vorbis duration metadata for " + clip);
        }
        return new OggInfo((int) rate, channels, finalGranule);
    }
}
