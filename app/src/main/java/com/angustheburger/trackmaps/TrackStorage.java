package com.angustheburger.trackmaps;

import android.content.Context;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.zip.*;

public class TrackStorage {
    public static final String HEADER = "timestamp,track,lap,time_ms,time,top_speed_kmh,avg_speed_kmh,max_g\n";

    public static class LapRow {
        public final int lap;
        public final long timeMs;
        public final double topSpeedKmh;
        public final double avgSpeedKmh;
        public final double maxG;
        public LapRow(int lap, long timeMs) {
            this(lap, timeMs, 0, 0, 0);
        }
        public LapRow(int lap, long timeMs, double topSpeedKmh, double avgSpeedKmh, double maxG) {
            this.lap = lap;
            this.timeMs = timeMs;
            this.topSpeedKmh = topSpeedKmh;
            this.avgSpeedKmh = avgSpeedKmh;
            this.maxG = maxG;
        }
    }

    private final Context context;
    private final File tracks, logs, sessions;

    public TrackStorage(Context c) {
        context = c;
        tracks = new File(c.getFilesDir(), "tracks");
        logs = new File(c.getFilesDir(), "logs");
        sessions = new File(logs, "sessions");
        tracks.mkdirs();
        logs.mkdirs();
        sessions.mkdirs();
    }

    private static final String[] SEED_NAMES = {"Canadian-Tire-Motorsports-Park.json"};

    public void seed() {
        for (String n : SEED_NAMES) {
            File dest = new File(tracks, n);
            if (!dest.exists()) {
                try {
                    copy(context.getAssets().open("tracks/" + n), new FileOutputStream(dest));
                } catch (Exception ignored) {}
            }
            String png = n.substring(0, n.length() - 5) + ".png";
            File pngDest = new File(tracks, png);
            if (!pngDest.exists()) {
                try {
                    copy(context.getAssets().open("tracks/" + png), new FileOutputStream(pngDest));
                } catch (Exception ignored) {}
            }
        }
    }

    public boolean isBuiltIn(File track) {
        if (track == null) return false;
        for (String n : SEED_NAMES) {
            if (n.equalsIgnoreCase(track.getName())) return true;
        }
        return false;
    }

    public boolean deleteTrack(File track) {
        if (track == null || isBuiltIn(track) || !track.exists()) return false;
        File png = pngFor(track);
        boolean removed = track.delete();
        if (png != null) png.delete();
        return removed;
    }

    /** Mounted USB drive roots where track zips can be placed. */
    public List<File> findUsbRoots() {
        String[] candidates = {
                "/storage/usb0", "/storage/usb1", "/storage/usb2", "/storage/usb3",
                "/mnt/usb0", "/mnt/usb1", "/mnt/usb", "/mnt/media_rw/usb0",
                "/storage/UsbDriveA", "/storage/UsbDriveB"
        };
        ArrayList<File> roots = new ArrayList<File>();
        for (String path : candidates) {
            File f = new File(path);
            if (f.isDirectory() && !roots.contains(f)) roots.add(f);
        }
        File storageDir = new File("/storage");
        File[] children = storageDir.listFiles();
        if (children != null) {
            for (File child : children) {
                String n = child.getName().toLowerCase(java.util.Locale.US);
                if (child.isDirectory() && n.startsWith("usb") && !roots.contains(child)) {
                    roots.add(child);
                }
            }
        }
        return roots;
    }

    public List<File> list() {
        File[] fs = tracks.listFiles();
        ArrayList<File> out = new ArrayList<File>();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase(java.util.Locale.US).endsWith(".json")) {
                    out.add(f);
                }
            }
        }
        Collections.sort(out, new Comparator<File>() {
            public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
        });
        return out;
    }

    public File pngFor(File trackJson) {
        if (trackJson == null) return null;
        String name = trackJson.getName();
        if (!name.toLowerCase(java.util.Locale.US).endsWith(".json")) return null;
        File png = new File(trackJson.getParentFile(), name.substring(0, name.length() - 5) + ".png");
        return png.isFile() ? png : null;
    }

    public TrackModel load(File f) throws Exception {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            StringBuilder s = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) s.append(line);
            return TrackModel.parse(s.toString());
        } finally {
            if (r != null) {
                try { r.close(); } catch (Exception ignored) {}
            }
        }
    }

    /**
     * Imports track zips found directly in the given USB root directory. Each zip must
     * contain a matching .json and .png pair; a zip missing either file (or with an
     * invalid JSON track) is skipped entirely.
     */
    public int importUsb(File source) throws Exception {
        int count = 0;
        File[] files = source.listFiles();
        if (files == null) return 0;
        for (File file : files) {
            if (!file.isFile()) continue;
            String lower = file.getName().toLowerCase(java.util.Locale.US);
            if (lower.endsWith(".zip")) {
                try {
                    count += importZip(file);
                } catch (Exception ignored) {
                }
            }
        }
        return count;
    }

    private int importZip(File zipFile) throws Exception {
        java.util.HashMap<String, byte[]> jsons = new java.util.HashMap<String, byte[]>();
        java.util.HashMap<String, byte[]> pngs = new java.util.HashMap<String, byte[]>();
        java.util.HashMap<String, String> jsonNames = new java.util.HashMap<String, String>();
        java.util.HashMap<String, String> pngNames = new java.util.HashMap<String, String>();
        ZipFile zip = new ZipFile(zipFile);
        try {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String rawName = entry.getName();
                String name = rawName.substring(Math.max(rawName.lastIndexOf('/'), rawName.lastIndexOf('\\')) + 1);
                if (name.length() == 0) continue;
                String lower = name.toLowerCase(java.util.Locale.US);
                InputStream in = zip.getInputStream(entry);
                byte[] data;
                try {
                    data = readAll(in);
                } finally {
                    try { in.close(); } catch (Exception ignored) {}
                }
                if (lower.endsWith(".json")) {
                    String base = lower.substring(0, lower.length() - 5);
                    jsons.put(base, data);
                    jsonNames.put(base, name);
                } else if (lower.endsWith(".png")) {
                    String base = lower.substring(0, lower.length() - 4);
                    pngs.put(base, data);
                    pngNames.put(base, name);
                }
            }
        } finally {
            try { zip.close(); } catch (Exception ignored) {}
        }
        if (jsons.isEmpty() || !jsons.keySet().equals(pngs.keySet())) return 0;
        for (byte[] data : jsons.values()) {
            try {
                TrackModel.parse(new String(data, "UTF-8"));
            } catch (Exception invalid) {
                return 0;
            }
        }
        int count = 0;
        for (String base : jsons.keySet()) {
            try {
                boolean jsonOk = writeRaw(jsons.get(base), new File(tracks, jsonNames.get(base)));
                boolean pngOk = writeRaw(pngs.get(base), new File(tracks, pngNames.get(base)));
                if (jsonOk && pngOk) count++;
            } catch (Exception ignored) {
            }
        }
        return count;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toByteArray();
    }

    private boolean writeValidated(byte[] data, File dest) throws Exception {
        try {
            TrackModel.parse(new String(data, "UTF-8"));
        } catch (Exception invalid) {
            return false;
        }
        return writeRaw(data, dest);
    }

    private boolean writeRaw(byte[] data, File dest) throws Exception {
        File tmp = new File(tracks, dest.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(data);
        } finally {
            try { out.close(); } catch (Exception ignored) {}
        }
        if (dest.exists()) dest.delete();
        if (!tmp.renameTo(dest)) {
            tmp.delete();
            return false;
        }
        return true;
    }

    public void log(String name, int number, long time, long timestamp) throws Exception {
        File f = new File(logs, "laps.csv");
        boolean head = !f.exists() || f.length() == 0;
        FileOutputStream o = new FileOutputStream(f, true);
        try {
            o.write(((head ? HEADER : "") + lapRow(name, number, time, timestamp, 0, 0, 0)).getBytes("UTF-8"));
        } finally {
            try { o.close(); } catch (Exception ignored) {}
        }
    }

    public File startSession(String trackName, long now) throws Exception {
        sessions.mkdirs();
        String sanitized = sanitizeTrackName(trackName);
        File file = new File(sessions, sanitized + "_" + now + ".csv");
        FileOutputStream o = new FileOutputStream(file);
        try {
            o.write(HEADER.getBytes("UTF-8"));
        } finally {
            try { o.close(); } catch (Exception ignored) {}
        }
        return file;
    }

    public void logLap(File sessionFile, String trackName, int number, long timeMs, long timestamp,
                       double topSpeedKmh, double avgSpeedKmh, double maxG) throws Exception {
        File lapsFile = new File(logs, "laps.csv");
        boolean lapsHead = !lapsFile.exists() || lapsFile.length() == 0;
        FileOutputStream lapsOut = new FileOutputStream(lapsFile, true);
        try {
            lapsOut.write(((lapsHead ? HEADER : "")
                    + lapRow(trackName, number, timeMs, timestamp, topSpeedKmh, avgSpeedKmh, maxG))
                    .getBytes("UTF-8"));
        } finally {
            try { lapsOut.close(); } catch (Exception ignored) {}
        }
        if (sessionFile == null) return;
        boolean head = !sessionFile.exists() || sessionFile.length() == 0;
        FileOutputStream o = new FileOutputStream(sessionFile, true);
        try {
            o.write(((head ? HEADER : "")
                    + lapRow(trackName, number, timeMs, timestamp, topSpeedKmh, avgSpeedKmh, maxG))
                    .getBytes("UTF-8"));
        } finally {
            try { o.close(); } catch (Exception ignored) {}
        }
    }

    public List<File> listSessions() {
        ArrayList<File> out = new ArrayList<File>();
        File[] fs = sessions.listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase(java.util.Locale.US).endsWith(".csv")) out.add(f);
            }
        }
        Collections.sort(out, new Comparator<File>() {
            public int compare(File a, File b) {
                long diff = b.lastModified() - a.lastModified();
                if (diff != 0) return diff > 0 ? 1 : -1;
                return b.getName().compareTo(a.getName());
            }
        });
        return out;
    }

    public boolean deleteSession(File session) {
        if (session == null || !session.isFile()) return false;
        File parent = session.getParentFile();
        if (parent == null || !parent.equals(sessions)) return false;
        if (!session.getName().toLowerCase(java.util.Locale.US).endsWith(".csv")) return false;
        return session.delete();
    }

    public List<LapRow> readSession(File f) {
        ArrayList<LapRow> rows = new ArrayList<LapRow>();
        if (f == null || !f.isFile()) return rows;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("timestamp,")) continue;
                String[] parts = line.split(",");
                if (parts.length < 4) continue;
                try {
                    double top = 0, avg = 0, maxG = 0;
                    if (parts.length >= 6) {
                        try { top = Double.parseDouble(parts[5].trim()); } catch (NumberFormatException ignored) {}
                    }
                    if (parts.length >= 7) {
                        try { avg = Double.parseDouble(parts[6].trim()); } catch (NumberFormatException ignored) {}
                    }
                    if (parts.length >= 8) {
                        try { maxG = Double.parseDouble(parts[7].trim()); } catch (NumberFormatException ignored) {}
                    }
                    rows.add(new LapRow(Integer.parseInt(parts[2].trim()),
                            Long.parseLong(parts[3].trim()), top, avg, maxG));
                } catch (NumberFormatException ignored) {}
            }
        } catch (Exception ignored) {
        } finally {
            if (r != null) {
                try { r.close(); } catch (Exception ignored) {}
            }
        }
        return rows;
    }

    public String sessionLabel(File f) {
        if (f == null) return "";
        String base = f.getName();
        if (base.toLowerCase(java.util.Locale.US).endsWith(".csv")) base = base.substring(0, base.length() - 4);
        String namePart = base;
        long epoch = f.lastModified();
        int cut = base.lastIndexOf('_');
        if (cut > 0 && cut < base.length() - 1) {
            try {
                epoch = Long.parseLong(base.substring(cut + 1));
            } catch (NumberFormatException ignored) {
            }
            namePart = base.substring(0, cut);
        }
        String label = namePart.replace('_', ' ');
        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new Date(epoch));
        return label + " — " + date;
    }

    private static String sanitizeTrackName(String trackName) {
        if (trackName == null || trackName.trim().length() == 0) return "Session";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < trackName.length(); i++) {
            char c = trackName.charAt(i);
            out.append(Character.isLetterOrDigit(c) ? c : '_');
        }
        String result = out.toString().trim();
        return result.length() == 0 ? "Session" : result;
    }

    private static String lapRow(String name, int number, long time, long timestamp) {
        return lapRow(name, number, time, timestamp, 0, 0, 0);
    }

    private static String lapRow(String name, int number, long time, long timestamp,
                                 double topSpeedKmh, double avgSpeedKmh, double maxG) {
        String safe = name == null ? "" : name.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"");
        return timestamp + ",\"" + safe + "\"," + number + "," + time + "," + format(time) + ","
                + String.format(java.util.Locale.US, "%.2f", topSpeedKmh) + ","
                + String.format(java.util.Locale.US, "%.2f", avgSpeedKmh) + ","
                + String.format(java.util.Locale.US, "%.2f", maxG) + "\n";
    }

    public int export(File destination) throws Exception {
        destination.mkdirs();
        File src = new File(logs, "laps.csv");
        if (!src.exists()) return 0;
        copy(new FileInputStream(src), new FileOutputStream(new File(destination, "laps.csv")));
        return 1;
    }

    public static String format(long ms) {
        return String.format(java.util.Locale.US, "%d:%02d.%03d", ms / 60000, (ms / 1000) % 60, ms % 1000);
    }

    private static void copy(InputStream i, OutputStream o) throws Exception {
        byte[] b = new byte[4096];
        int n;
        while ((n = i.read(b)) > 0) o.write(b, 0, n);
        i.close();
        o.close();
    }
}
