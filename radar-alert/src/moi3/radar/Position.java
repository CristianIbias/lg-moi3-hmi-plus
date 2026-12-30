package moi3.radar;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.navigation.baseservice.CarPosition;
import de.vw.mib.asl.clientapi.navigation.baseservice.NavigationBaseServiceAPI;
import de.vw.mib.asl.internal.sound.utils.ServiceHelper;

/** Solo lectura de la posicion del navegador de fabrica. */
final class Position {
    static final class Fix { double lat, lon, heading; }
    private static NavigationBaseServiceAPI api;
    // La suscripcion mantiene vivo el atributo; el valor se lee en tick().
    private static final NavigationBaseServiceAPI.Listener listener = new NavigationBaseServiceAPI.Listener.Adapter() {};

    static boolean ready() { return api != null; }

    static void connect() {
        ASLClientAPIRegistry registry = ServiceHelper.getASLClientAPIRegistry();
        if (registry == null) return;
        NavigationBaseServiceAPI candidate = (NavigationBaseServiceAPI)registry.getAPI(NavigationBaseServiceAPI.class, 0);
        if (candidate == null) return;
        if (candidate == api) return;
        candidate.attributes().subscribe(listener, attribute());
        api = candidate;
    }

    /** El identificador se lee del firmware, no se copia en la compilacion. */
    private static int attribute() {
        try { return NavigationBaseServiceAPI.Attributes.class.getField("CarPosition").getInt(null); }
        catch (ReflectiveOperationException absent) { throw new IllegalStateException("CarPosition no existe", absent); }
    }

    static Fix read() {
        if (!api.attributes().isCarPositionValid()) return null;
        CarPosition p = api.attributes().getCarPosition();
        if (p == null || !p.isLatitudeSet() || !p.isLongitudeSet() || !p.isHeadingSet()) return null;
        try {
            Fix fix = new Fix();
            fix.lat = Double.parseDouble(p.getLatitude().trim()); fix.lon = Double.parseDouble(p.getLongitude().trim());
            fix.heading = p.getHeading();
            boolean ok = Math.abs(fix.lat) <= 90 && Math.abs(fix.lon) <= 180 && !(fix.lat == 0 && fix.lon == 0)
                && fix.heading >= 0 && fix.heading <= 360;
            return ok ? fix : null;
        } catch (NumberFormatException | NullPointerException malformed) { return null; }
    }
    private Position() {}
}
