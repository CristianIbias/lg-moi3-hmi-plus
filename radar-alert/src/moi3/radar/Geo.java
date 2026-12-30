package moi3.radar;

final class Geo {
    static final double M = 111195;
    static double distance(double la1, double lo1, double la2, double lo2) {
        return Math.hypot((la2 - la1) * M, (lo2 - lo1) * M * Math.cos(Math.toRadians((la1 + la2) / 2)));
    }
    static double bearing(double la1, double lo1, double la2, double lo2) {
        double d = Math.toDegrees(Math.atan2((lo2 - lo1) * Math.cos(Math.toRadians((la1 + la2) / 2)), la2 - la1));
        return d < 0 ? d + 360 : d;
    }
    static double turn(double a, double b) { double d = Math.abs(a - b) % 360; return d > 180 ? 360 - d : d; }

    /** Posicion sobre una linea: metros desde el inicio y separacion lateral. NaN si no encaja con el rumbo. */
    static final class Match { double along = Double.NaN, side = Double.POSITIVE_INFINITY; boolean found() { return !Double.isNaN(along); } }

    static Match match(RadarDb.Line line, double la, double lo, double heading, double maxSide, double maxTurn) {
        Match best = new Match();
        double kx = M * Math.cos(Math.toRadians(la));
        for (int i = 1; i < line.lat.length; i++) {
            double ax = (line.lon[i - 1] - lo) * kx, ay = (line.lat[i - 1] - la) * M;
            double dx = (line.lon[i] - lo) * kx - ax, dy = (line.lat[i] - la) * M - ay, l2 = dx * dx + dy * dy;
            if (l2 == 0) continue;
            double raw = -(ax * dx + ay * dy) / l2, t = Math.max(0, Math.min(1, raw));
            // Antes del inicio o pasado el final no se esta en la linea.
            if (i == 1 && raw * Math.sqrt(l2) < -15 || i == line.lat.length - 1 && (raw - 1) * Math.sqrt(l2) > 15) continue;
            double side = Math.hypot(ax + t * dx, ay + t * dy);
            if (side > maxSide || side >= best.side) continue;
            double course = Math.toDegrees(Math.atan2(dx, dy));
            if (turn((course + 360) % 360, heading) > maxTurn) continue;
            best.side = side; best.along = line.at[i - 1] + t * Math.sqrt(l2);
        }
        return best;
    }
    private Geo() {}
}
