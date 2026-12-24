package com.keey.x;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Deterministic match replay snapshots.
 *
 * Records the actual 60 Hz AI simulation at 20 samples/second. Replay playback interpolates
 * snapshots and feeds the same 3D scene/pose renderer used by live spectator mode.
 */
public final class MatchReplay {
    private static final int MAGIC = 0x4B585250; // KXRP
    private static final int VERSION = 2;
    private static final int SAMPLE_EVERY_TICKS = 3; // 20 fps from the fixed 60 Hz simulation
    private static final int MAX_FRAMES = 12005;
    private static final int MAX_EVENTS = 512;
    private static final String DIRECTORY = "match-replays";

    private MatchReplay() { }

    public static final class Event {
        /** Absolute 60 Hz simulation tick, including goal celebrations and half-time stoppage. */
        public final int tick;
        private final int matchMinute;
        public final String text;
        Event(int tick, String text) { this(tick, -1, text); }
        Event(int tick, int matchMinute, String text) {
            this.tick = Math.max(0, tick);
            this.matchMinute = matchMinute;
            this.text = text == null ? "" : text;
        }
        public int minute() {
            return matchMinute >= 0 ? Math.min(90, matchMinute) : Math.min(90, tick / 200 + 1);
        }
    }

    public static final class Recording {
        public final String id, homeName, awayName;
        public final long createdAtMillis, seed;
        public final List<MatchWorldFrame> frames;
        public final List<Event> events;

        Recording(String id, String homeName, String awayName, long createdAtMillis, long seed,
                  List<MatchWorldFrame> frames, List<Event> events) {
            this.id = id == null ? "" : id;
            this.homeName = safeName(homeName, "Kandang");
            this.awayName = safeName(awayName, "Tandang");
            this.createdAtMillis = Math.max(0L, createdAtMillis);
            this.seed = seed;
            this.frames = Collections.unmodifiableList(new ArrayList<>(frames));
            this.events = Collections.unmodifiableList(new ArrayList<>(events));
        }

        public int durationTicks() {
            return frames.isEmpty() ? 0 : frames.get(frames.size() - 1).simulationTick;
        }

        public int homeGoals() {
            return frames.isEmpty() ? 0 : frames.get(frames.size() - 1).homeGoals;
        }

        public int awayGoals() {
            return frames.isEmpty() ? 0 : frames.get(frames.size() - 1).awayGoals;
        }
    }

    /** Attached to PlayMatch so watch, skip and early-exit completion all record the same engine. */
    public static final class Recorder {
        private final String homeName, awayName;
        private final long seed;
        private final boolean firstTeamIsHome;
        private final MatchWorldFrame working = new MatchWorldFrame();
        private final List<MatchWorldFrame> frames = new ArrayList<>();
        private final List<Event> events = new ArrayList<>();
        private int lastFrameTick = Integer.MIN_VALUE;
        private String lastEvent = "";
        private int lastGoalSequence;
        private boolean eventBaselineCaptured;

        public Recorder(String homeName, String awayName, long seed, PlayMatch initialState) {
            this(homeName, awayName, seed, true, initialState);
        }

        public Recorder(String homeName, String awayName, long seed,
                boolean firstTeamIsHome, PlayMatch initialState) {
            this.homeName = safeName(homeName, "Kandang");
            this.awayName = safeName(awayName, "Tandang");
            this.seed = seed;
            this.firstTeamIsHome = firstTeamIsHome;
            capture(initialState);
        }

        public synchronized void capture(PlayMatch simulation) {
            if (simulation == null) return;
            // PlayMatch.clock pauses during goals and half-time; idle advances on every fixed tick.
            // Use absolute simulation time for replay samples so celebrations are recorded too.
            int tick = Math.max(0, simulation.simulationTick());
            String currentEvent = simulation.event == null ? "" : simulation.event;
            if (!eventBaselineCaptured) {
                // The recorder's first snapshot is a baseline, not a new match event.
                // In particular, goalSeq starts at zero and event starts as "Sepak mula".
                lastEvent = currentEvent;
                lastGoalSequence = simulation.goalSeq;
                eventBaselineCaptured = true;
            } else {
                boolean newGoal = simulation.goalSeq != lastGoalSequence;
                boolean newEvent = !currentEvent.isEmpty() && !currentEvent.equals(lastEvent);
                if (newEvent || newGoal) {
                    String caption = currentEvent.isEmpty() && newGoal ? "Gol!" : currentEvent;
                    if (!caption.isEmpty() && events.size() < MAX_EVENTS) {
                        String text = simulation.minute() + "'  " + caption;
                        events.add(new Event(tick, simulation.minute(), text));
                    }
                }
                lastEvent = currentEvent;
                lastGoalSequence = simulation.goalSeq;
            }
            if (tick == lastFrameTick) return;
            if (!simulation.finished && tick % SAMPLE_EVERY_TICKS != 0) return;
            if (frames.size() >= MAX_FRAMES) return;
            working.capture(simulation, 1f);
            working.simulationTick = tick;
            // Engine team zero is the user's club; away fixtures must reverse the display order.
            working.homeGoals = firstTeamIsHome ? simulation.score[0] : simulation.score[1];
            working.awayGoals = firstTeamIsHome ? simulation.score[1] : simulation.score[0];
            frames.add(new MatchWorldFrame().copyFrom(working));
            lastFrameTick = tick;
        }

        public synchronized Recording snapshot() {
            List<MatchWorldFrame> copied = new ArrayList<>(frames.size());
            for (MatchWorldFrame frame : frames) copied.add(new MatchWorldFrame().copyFrom(frame));
            return new Recording("", homeName, awayName, System.currentTimeMillis(), seed,
                    copied, new ArrayList<>(events));
        }

        public synchronized int frameCount() { return frames.size(); }
    }

    public static final class Store {
        private Store() { }

        public static String save(Context context, Recorder recorder) throws IOException {
            if (context == null || recorder == null) throw new IllegalArgumentException("Replay tidak tersedia.");
            Recording source = recorder.snapshot();
            if (source.frames.size() < 2) throw new IOException("Data replay pertandingan belum cukup.");
            String base = Long.toString(source.createdAtMillis) + "-"
                    + Integer.toHexString((source.homeName + "|" + source.awayName + "|" + source.seed).hashCode());
            String id = base.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
            File directory = new File(context.getFilesDir(), DIRECTORY);
            if (!directory.exists() && !directory.mkdirs()) throw new IOException("Folder replay gagal dibuat.");
            File target = new File(directory, id + ".kxreplay");
            File temp = new File(directory, id + ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                    new GZIPOutputStream(new FileOutputStream(temp))))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeLong(source.createdAtMillis);
                out.writeLong(source.seed);
                out.writeUTF(source.homeName);
                out.writeUTF(source.awayName);
                out.writeInt(source.frames.size());
                for (MatchWorldFrame frame : source.frames) writeFrame(out, frame);
                out.writeInt(Math.min(MAX_EVENTS, source.events.size()));
                for (int i = 0; i < source.events.size() && i < MAX_EVENTS; i++) {
                    Event event = source.events.get(i);
                    out.writeInt(event.tick);
                    out.writeInt(event.minute());
                    out.writeUTF(limit(event.text, 512));
                }
            } catch (IOException failure) {
                // A partial temporary file must never be exposed as a valid replay.
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                throw failure;
            }
            if (target.exists() && !target.delete()) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                throw new IOException("Replay lama tidak dapat diganti.");
            }
            if (!temp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                throw new IOException("Replay gagal disimpan secara atomik.");
            }
            return id;
        }

        public static Recording load(Context context, String id) throws IOException {
            if (context == null || id == null || !id.matches("[a-zA-Z0-9-]{8,100}"))
                throw new IOException("ID replay tidak valid.");
            File file = new File(new File(context.getFilesDir(), DIRECTORY), id + ".kxreplay");
            if (!file.isFile() || file.length() <= 0 || file.length() > 32L * 1024L * 1024L)
                throw new IOException("File replay tidak ditemukan atau ukurannya tidak valid.");
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                    new GZIPInputStream(new FileInputStream(file))))) {
                if (in.readInt() != MAGIC) throw new IOException("Format replay tidak dikenali.");
                int version = in.readInt();
                if (version != 1 && version != VERSION)
                    throw new IOException("Versi replay tidak didukung.");
                long created = in.readLong(), seed = in.readLong();
                String home = safeName(in.readUTF(), "Kandang");
                String away = safeName(in.readUTF(), "Tandang");
                int count = in.readInt();
                if (count < 2 || count > MAX_FRAMES) throw new IOException("Jumlah frame replay tidak valid.");
                List<MatchWorldFrame> frames = new ArrayList<>(count);
                int previousTick = -1;
                for (int i = 0; i < count; i++) {
                    MatchWorldFrame frame = readFrame(in, version);
                    int orderedTick = version >= 2 ? frame.simulationTick : frame.matchTick;
                    if (orderedTick < previousTick) throw new IOException("Urutan waktu replay rusak.");
                    previousTick = orderedTick;
                    frames.add(frame);
                }
                int eventCount = in.readInt();
                if (eventCount < 0 || eventCount > MAX_EVENTS) throw new IOException("Daftar kejadian replay tidak valid.");
                List<Event> events = new ArrayList<>(eventCount);
                for (int i = 0; i < eventCount; i++) {
                    int tick = in.readInt();
                    if (version >= 2) events.add(new Event(tick, in.readInt(), in.readUTF()));
                    else events.add(new Event(tick, in.readUTF()));
                }
                return new Recording(id, home, away, created, seed, frames, events);
            } catch (java.io.EOFException failure) {
                throw new IOException("File replay terpotong.", failure);
            }
        }

        public static List<String> listIds(Context context) {
            if (context == null) return Collections.emptyList();
            File directory = new File(context.getFilesDir(), DIRECTORY);
            File[] files = directory.listFiles((dir, name) -> name.endsWith(".kxreplay"));
            if (files == null || files.length == 0) return Collections.emptyList();
            List<String> ids = new ArrayList<>();
            for (File file : files) ids.add(file.getName().substring(0, file.getName().length() - 9));
            Collections.sort(ids, Collections.reverseOrder());
            return ids;
        }

        public static boolean delete(Context context, String id) {
            if (context == null || id == null || !id.matches("[a-zA-Z0-9-]{8,100}")) return false;
            return new File(new File(context.getFilesDir(), DIRECTORY), id + ".kxreplay").delete();
        }
    }

    private static void writeFrame(DataOutputStream out, MatchWorldFrame f) throws IOException {
        writeFloats(out, f.playerX); writeFloats(out, f.playerZ); writeFloats(out, f.playerYawRadians);
        writeFloats(out, f.playerSpeedMetersPerSecond); writeFloats(out, f.playerAccelerationForward);
        writeFloats(out, f.playerAccelerationLateral); writeFloats(out, f.playerGaitPhase);
        writeInts(out, f.playerHairStyle); writeInts(out, f.playerVisualSeed);
        writeInts(out, f.playerMovementStyle);
        writeInts(out, f.playerSleeveStyle); writeInts(out, f.playerSocksStyle);
        writeInts(out, f.playerKitPrimaryColor); writeInts(out, f.playerKitSecondaryColor);
        writeInts(out, f.playerBootColor);
        writeInts(out, f.playerState);
        for (boolean value : f.playerHasBall) out.writeBoolean(value);
        writeFloats(out, f.officialX); writeFloats(out, f.officialZ);
        writeFloats(out, f.officialYawRadians); writeFloats(out, f.officialSpeedMetersPerSecond);
        out.writeInt(f.raisedAssistant);
        out.writeFloat(f.ballX); out.writeFloat(f.ballY); out.writeFloat(f.ballZ); out.writeFloat(f.ballSpin);
        out.writeBoolean(f.ballAirborne); out.writeBoolean(f.ballInPlay); out.writeBoolean(f.finished);
        out.writeInt(f.homeGoals); out.writeInt(f.awayGoals);
        out.writeInt(f.matchTick); out.writeInt(f.simulationTick);
        out.writeInt(f.celebrationSequence); out.writeInt(f.celebrationPlayer); out.writeFloat(f.celebrationSeconds);
        out.writeInt(f.actionSequence); out.writeInt(f.actionPlayer); out.writeInt(f.actionType);
        out.writeFloat(f.actionSeconds); out.writeFloat(f.actionDirection);
        out.writeInt(f.contactVictim); out.writeFloat(f.contactVictimSeconds); out.writeFloat(f.contactVictimDirection);
    }

    private static MatchWorldFrame readFrame(DataInputStream in, int version) throws IOException {
        MatchWorldFrame f = new MatchWorldFrame();
        readFloats(in, f.playerX); readFloats(in, f.playerZ); readFloats(in, f.playerYawRadians);
        readFloats(in, f.playerSpeedMetersPerSecond); readFloats(in, f.playerAccelerationForward);
        readFloats(in, f.playerAccelerationLateral); readFloats(in, f.playerGaitPhase);
        readInts(in, f.playerHairStyle); readInts(in, f.playerVisualSeed);
        readInts(in, f.playerMovementStyle);
        if (version >= 2) {
            readInts(in, f.playerSleeveStyle); readInts(in, f.playerSocksStyle);
            readInts(in, f.playerKitPrimaryColor); readInts(in, f.playerKitSecondaryColor);
            readInts(in, f.playerBootColor);
        }
        readInts(in, f.playerState);
        for (int i = 0; i < f.playerHasBall.length; i++) f.playerHasBall[i] = in.readBoolean();
        readFloats(in, f.officialX); readFloats(in, f.officialZ);
        readFloats(in, f.officialYawRadians); readFloats(in, f.officialSpeedMetersPerSecond);
        f.raisedAssistant = in.readInt();
        f.ballX = in.readFloat(); f.ballY = in.readFloat(); f.ballZ = in.readFloat(); f.ballSpin = in.readFloat();
        f.ballAirborne = in.readBoolean(); f.ballInPlay = in.readBoolean(); f.finished = in.readBoolean();
        f.homeGoals = in.readInt(); f.awayGoals = in.readInt(); f.matchTick = in.readInt();
        f.simulationTick = version >= 2 ? in.readInt() : f.matchTick;
        f.celebrationSequence = in.readInt(); f.celebrationPlayer = in.readInt(); f.celebrationSeconds = in.readFloat();
        f.actionSequence = in.readInt(); f.actionPlayer = in.readInt(); f.actionType = in.readInt();
        f.actionSeconds = in.readFloat(); f.actionDirection = in.readFloat();
        f.contactVictim = in.readInt(); f.contactVictimSeconds = in.readFloat(); f.contactVictimDirection = in.readFloat();
        return f;
    }

    private static void writeFloats(DataOutputStream out, float[] values) throws IOException {
        out.writeInt(values.length);
        for (float value : values) out.writeFloat(Float.isFinite(value) ? value : 0f);
    }

    private static void readFloats(DataInputStream in, float[] values) throws IOException {
        if (in.readInt() != values.length) throw new IOException("Ukuran data float replay tidak cocok.");
        for (int i = 0; i < values.length; i++) values[i] = in.readFloat();
    }

    private static void writeInts(DataOutputStream out, int[] values) throws IOException {
        out.writeInt(values.length);
        for (int value : values) out.writeInt(value);
    }

    private static void readInts(DataInputStream in, int[] values) throws IOException {
        if (in.readInt() != values.length) throw new IOException("Ukuran data integer replay tidak cocok.");
        for (int i = 0; i < values.length; i++) values[i] = in.readInt();
    }

    private static String safeName(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) return fallback;
        return limit(value.trim(), 64);
    }

    private static String limit(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
