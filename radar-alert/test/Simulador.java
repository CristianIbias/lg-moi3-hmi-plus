package moi3.radar;
import java.io.File; import java.util.*;
/** Conduce por cada radar real con ruido de GPS y comprueba los avisos. */
public final class Simulador {
    static final Random R = new Random(7);
    static double[] at(RadarDb.Line l, double m) {
        int i = 1; while (i < l.at.length - 1 && l.at[i] < m) i++;
        double t = (m - l.at[i-1]) / Math.max(1e-6, l.at[i] - l.at[i-1]);
        return new double[]{l.lat[i-1]+t*(l.lat[i]-l.lat[i-1]), l.lon[i-1]+t*(l.lon[i]-l.lon[i-1]), Geo.bearing(l.lat[i-1],l.lon[i-1],l.lat[i],l.lon[i])};
    }
    static RadarDb.Line rev(RadarDb.Line l){int n=l.lat.length;double[] a=new double[n],o=new double[n];for(int i=0;i<n;i++){a[i]=l.lat[n-1-i];o[i]=l.lon[n-1-i];}return new RadarDb.Line(a,o);}
    static RadarDb.Line join(RadarDb.Line x,RadarDb.Line y){int n=x.lat.length,m=y.lat.length;double[] a=Arrays.copyOf(x.lat,n+m),o=Arrays.copyOf(x.lon,n+m);System.arraycopy(y.lat,0,a,n,m);System.arraycopy(y.lon,0,o,n,m);return new RadarDb.Line(a,o);}
    static List<Alert> drive(RadarEngine e, RadarDb.Line l, double kmh, double noise, double offset, long t0) {
        List<Alert> out = new ArrayList<>(); long t = t0;
        for (double m = 0; m < l.length(); m += kmh / 3.6, t += 1000) {
            double[] p = at(l, m); double r = Math.toRadians(p[2] + 90);
            double n = offset * Math.cos(r) + noise * R.nextGaussian(), x = offset * Math.sin(r) + noise * R.nextGaussian();
            out.add(e.update(p[0] + n / Geo.M, p[1] + x / (Geo.M * Math.cos(Math.toRadians(p[0]))), (p[2] + 5 * R.nextGaussian() + 360) % 360, kmh, t));
        }
        return out;
    }
    public static void main(String[] a) throws Exception {
        long s = System.nanoTime(); RadarDb db = RadarDb.load(new File(a[0]));
        System.out.printf("Carga: %d radares (%s) en %d ms%n", db.size(), db.version(), (System.nanoTime()-s)/1000000);
        int paths=0, warned=0, back=0, backWarn=0, side=0, sideWarn=0, noisy=0; List<Integer> first = new ArrayList<>(); long steps=0, ns=0; List<String> miss=new ArrayList<>();
        for (RadarDb.Radar r : db.radars) for (RadarDb.Line l : r.approaches) {
            if (l == null || l.length() < 150) continue;
            RadarDb only = one(db, r); double v = r.limit > 0 ? r.limit : 80;
            paths++; long q=System.nanoTime(); List<Alert> o = drive(new RadarEngine(db), l, v, 4, 0, 1000); ns+=System.nanoTime()-q; steps+=o.size();
            List<Alert> mine = drive(new RadarEngine(only), l, v, 4, 0, 1000);
            int d = -1, sounds=0; for (Alert x : mine) { if (d < 0 && x.kind != Alert.Kind.NONE) d = x.meters; if (x.sound != Alert.Sound.NONE) sounds++; }
            if (d >= 0) { warned++; first.add(d); if (sounds > 2) noisy++; } else miss.add(r.lat+","+r.lon+" "+Math.round(l.length())+"m");
            if (r.approaches.length == 1) { back++; if (any(drive(new RadarEngine(only), rev(l), v, 4, 0, 1000))) backWarn++; }
            side++; if (any(drive(new RadarEngine(only), l, v, 4, 60, 1000))) sideWarn++;
        }
        Collections.sort(first);
        System.out.printf("Aproximaciones: %d, avisadas %d (%.1f%%); primer aviso p5/mediana/p95 = %d/%d/%d m%n", paths, warned, 100.0*warned/paths, first.get(first.size()/20), first.get(first.size()/2), first.get(first.size()*19/20));
        System.out.printf("Sin aviso: %s%n", miss.subList(0, Math.min(5, miss.size())));
        System.out.printf("Mas de 2 pitidos por radar respetando el limite: %d%n", noisy);
        System.out.printf("Sentido contrario: %d de %d con aviso falso%n", backWarn, back);
        System.out.printf("Via paralela a 60 m: %d de %d con aviso falso%n", sideWarn, side);
        System.out.printf("Coste medio por posicion: %.1f us%n", ns/1000.0/steps);
        for (double f : new double[]{.95, 1.10}) {
            int n=0, started=0, ended=0, okOver=0; double err=0, worst=0;
            for (RadarDb.Radar r : db.radars) {
                if (r.route == null || r.limit == 0 || r.approaches.length == 0 || r.approaches[0] == null || r.route.length() < 1500) continue;
                n++; double v = r.limit * f; RadarEngine e = new RadarEngine(one(db, r));
                RadarDb.Line whole = join(r.approaches[0], r.route); List<Alert> o = drive(e, whole, v, 4, 0, 1000);
                Alert last = null; for (Alert x : o) if (x.kind == Alert.Kind.IN_SECTION && x.average >= 0) last = x;
                if (last == null) continue; started++;
                double d = Math.abs(last.average - v); err += d; worst = Math.max(worst, d); if (last.meters < 200) ended++; if (last.over == (f > 1)) okOver++;
            }
            System.out.printf("Tramos al %.0f%% del limite: %d, medidos %d, seguidos hasta el final %d, exceso bien indicado %d, error medio %.1f y maximo %.1f km/h%n", f*100, n, started, ended, okOver, err/Math.max(1,started), worst);
        }
    }
    static boolean any(List<Alert> l) { for (Alert x : l) if (x.kind != Alert.Kind.NONE) return true; return false; }
    static RadarDb one(RadarDb db, RadarDb.Radar r) throws Exception {
        java.lang.reflect.Constructor<RadarDb> c = RadarDb.class.getDeclaredConstructor(String.class, RadarDb.Radar[].class); c.setAccessible(true); return c.newInstance("t", new RadarDb.Radar[]{r});
    }
}
