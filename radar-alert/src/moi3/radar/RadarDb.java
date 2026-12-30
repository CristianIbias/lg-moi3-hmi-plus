package moi3.radar;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Base de radares de solo lectura (formato RDR1, generado por convertir.py). */
public final class RadarDb {
    static final int MAX_RADARS = 60000, MAX_POINTS = 20000;

    static final class Radar {
        boolean section, estimatedLimit, light;   // light: camara de semaforo en rojo
        boolean point, miles;     // point: solo se conoce el punto, no la carretera de llegada
        int limit;            // km/h, 0 = desconocido
        int bearing;          // -1 = desconocido
        double lat, lon;
        String road;
        Line[] approaches;
        Line route;           // null si no es de tramo o no se conoce el recorrido
        double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;

        void extend(Line line) {
            if (line == null) return;
            for (int i = 0; i < line.lat.length; i++) {
                minLat = Math.min(minLat, line.lat[i]); maxLat = Math.max(maxLat, line.lat[i]);
                minLon = Math.min(minLon, line.lon[i]); maxLon = Math.max(maxLon, line.lon[i]);
            }
        }
        boolean near(double la, double lo) {
            return la > minLat - .001 && la < maxLat + .001 && lo > minLon - .0015 && lo < maxLon + .0015;
        }
    }

    /** Polilinea en el sentido de circulacion, con metros acumulados. */
    static final class Line {
        final double[] lat, lon, at;
        Line(double[] lat, double[] lon) {
            this.lat = lat; this.lon = lon; at = new double[lat.length];
            for (int i = 1; i < at.length; i++) at[i] = at[i - 1] + Geo.distance(lat[i - 1], lon[i - 1], lat[i], lon[i]);
        }
        double length() { return at[at.length - 1]; }
    }

    private static final Line[] NO_LINES = {};
    final String version;
    final Radar[] radars;
    private RadarDb(String version, Radar[] radars) { this.version = version; this.radars = radars; }
    public String version() { return version; }
    public int size() { return radars.length; }

    public static RadarDb load(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return load(in); }
    }
    public static RadarDb load(InputStream source) throws IOException {
        if (source == null) throw new FileNotFoundException("Faltan los datos de radares");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(source, 65536))) {
            if (in.readInt() != 0x52445231) throw new IOException("Formato desconocido");
            String version = text(in);
            int count = in.readInt();
            if (count < 0 || count > MAX_RADARS) throw new IOException("Numero de radares no valido");
            Radar[] all = new Radar[count];
            for (int i = 0; i < count; i++) {
                Radar r = all[i] = new Radar();
                int flags = in.readUnsignedByte();
                r.section = (flags & 1) != 0; r.estimatedLimit = (flags & 2) != 0; r.light = (flags & 4) != 0;
                r.point = (flags & 8) != 0; r.miles = (flags & 16) != 0;
                r.limit = in.readUnsignedByte(); r.bearing = in.readShort();
                r.lat = in.readInt() / 1e5; r.lon = in.readInt() / 1e5;
                r.road = text(in);
                int lines = in.readUnsignedByte();
                r.approaches = lines == 0 ? NO_LINES : new Line[lines];
                for (int a = 0; a < r.approaches.length; a++) r.extend(r.approaches[a] = line(in));
                r.extend(r.route = line(in));
                if (r.point) {
                    double la = RadarEngine.POINT_RANGE / Geo.M, lo = la / Math.max(.2, Math.cos(Math.toRadians(r.lat)));
                    r.minLat = r.lat - la; r.maxLat = r.lat + la; r.minLon = r.lon - lo; r.maxLon = r.lon + lo;
                }
            }
            if (in.read() != -1) throw new IOException("Sobran datos al final");
            return new RadarDb(version, all);
        }
    }
    private static String text(DataInputStream in) throws IOException {
        int n = in.readUnsignedByte(); if (n == 0) return "";
        byte[] b = new byte[n]; in.readFully(b); return new String(b, StandardCharsets.UTF_8);
    }
    private static Line line(DataInputStream in) throws IOException {
        int n = in.readUnsignedShort();
        if (n > MAX_POINTS) throw new IOException("Trazado no valido");
        double[] la = new double[n], lo = new double[n];
        for (int i = 0; i < n; i++) { la[i] = in.readInt() / 1e5; lo[i] = in.readInt() / 1e5; }
        return n < 2 ? null : new Line(la, lo);
    }
}
