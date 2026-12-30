package moi3.radar;
import java.io.*; import java.util.*;
/** El coche entrega la posicion con hasta 1 s de edad y el mosaico la mantiene 1 s. Compara los metros del mosaico con los reales. */
public class PruebaRetraso { public static void main(String[] a) throws Exception { RadarDb db=RadarDb.load(new File(a[0])); Random R=new Random(3);
 for(double kmh:new double[]{50,100,120}){ List<Double> err=new ArrayList<>(); int late=0,n=0; double beyond=0;
  for(RadarDb.Radar r:db.radars){ if(r.light||r.point||r.approaches.length==0||r.approaches[0]==null) continue; RadarDb.Line l=r.approaches[0]; if(l.length()<400) continue; RadarEngine e=new RadarEngine(Simulador.one(db,r)); double v=kmh/3.6,age=R.nextDouble(); boolean seen=false,after=false; n++;
   for(double t=1;t*v<l.length()+3*v;t++){ double m=(t-age)*v; Alert x; if(m<=l.length()){ double[] p=Simulador.at(l,m); x=e.update(p[0],p[1],p[2],kmh,(long)(t*1000)); } else { double[] p=Simulador.at(l,l.length()); double h=Math.toRadians(p[2]),o=m-l.length(); x=e.update(p[0]+o*Math.cos(h)/Geo.M,p[1]+o*Math.sin(h)/(Geo.M*Math.cos(Math.toRadians(p[0]))),p[2],kmh,(long)(t*1000)); }
    if(x.kind!=Alert.Kind.NONE&&x.kind!=Alert.Kind.IN_SECTION){ double real=l.length()-(t+.5)*v; if(real<300) err.add(x.meters-real); if(real<-10) after=true; } }
   if(after)late++; }
  Collections.sort(err); System.out.printf("%.0f km/h: el mosaico marca de media %.0f m de mas (p5 %.0f, p95 %.0f); sigue avisando pasado el radar en %d de %d%n",kmh,err.stream().mapToDouble(x->x).average().getAsDouble(),err.get(err.size()/20),err.get(err.size()*19/20),late,n); } } }
