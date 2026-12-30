package moi3.radar;

/**
 * Si un radar que se estaba viendo se pierde un instante (atasco, GPS poco fino), el aviso sigue dibujado unos segundos con los
 * metros que quedan. Solo cambia lo que se ve: el motor decide igual y aqui no suena nada.
 */
final class Hold {
    private static final long KEEP = 8000;
    private static final int NEAREST = 60;       // mas cerca, lo normal es que se haya pasado
    private static Alert seen = Alert.NOTHING;
    private static double left;
    private static long lostAt = -1;

    /** @param moved metros recorridos desde la llamada anterior */
    static Alert show(Alert alert, double moved, long now) {
        if (alert.kind != Alert.Kind.NONE) {
            seen = alert.kind == Alert.Kind.IN_SECTION ? Alert.NOTHING : alert; left = alert.meters; lostAt = -1;
            return alert;
        }
        if (seen.kind == Alert.Kind.NONE) return alert;
        if (lostAt < 0) lostAt = now;
        left -= moved;
        if (now - lostAt >= KEEP || left < NEAREST) { clear(); return alert; }
        Alert kept = new Alert(seen.kind, Alert.Sound.NONE, (int)Math.round(left), seen.total, seen.limit, seen.estimatedLimit, seen.over, seen.average, seen.road);
        kept.miles = seen.miles;
        return kept;
    }
    static void clear() { seen = Alert.NOTHING; lostAt = -1; }
    private Hold() {}
}
