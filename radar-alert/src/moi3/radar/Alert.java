package moi3.radar;

/** Lo que deben mostrar el Virtual Cockpit y el mosaico. Inmutable. */
public final class Alert {
    public enum Kind { NONE, FIXED, SECTION_AHEAD, RED_LIGHT, IN_SECTION }
    public enum Sound { NONE, NOTICE, NEAR }
    public static final Alert NOTHING = new Alert(Kind.NONE, Sound.NONE, -1, 0, 0, false, false, -1, "");
    public final Kind kind;
    public final Sound sound;
    public final int meters;          // hasta el radar o hasta el final del tramo
    public final int total;           // recorrido completo del aviso o del tramo
    public final int limit;           // km/h, 0 = desconocido
    public final boolean estimatedLimit, over;
    public final int average;         // km/h en el tramo, -1 = no se puede medir
    public final String road;
    public boolean miles;             // Reino Unido: distancias en yardas y millas
    Alert(Kind kind, Sound sound, int meters, int total, int limit, boolean estimated, boolean over, int average, String road) {
        this.kind = kind; this.sound = sound; this.meters = meters; this.total = total; this.limit = limit;
        this.estimatedLimit = estimated; this.over = over; this.average = average; this.road = road;
    }
    @Override public String toString() {
        return kind + " " + meters + "m lim=" + limit + (over ? " EXCESO" : "") + (average >= 0 ? " media=" + average : "") + " " + sound;
    }
}
