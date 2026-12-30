package moi3.radar;
import java.io.File; import java.util.*;
/** Posicion lenta, viaje largo y memoria. */
public final class PruebaViajeLargo { public static void main(String[] a) throws Exception { RadarDb db=RadarDb.load(new File(a[0]));
 for(int step:new int[]{1,2,3,5}){int n=0,w=0,late=0;List<Integer> d=new ArrayList<>();for(RadarDb.Radar r:db.radars){RadarDb one=Simulador.one(db,r);for(RadarDb.Line l:r.approaches){if(l==null||l.length()<500)continue;n++;double v=r.limit>0?r.limit:80;RadarEngine e=new RadarEngine(one);long t=1000;int f=-1;for(double m=0;m<l.length();m+=v/3.6*step,t+=1000*step){double[] p=Simulador.at(l,m);Alert x=e.update(p[0],p[1],p[2],v,t);if(f<0&&x.sound!=Alert.Sound.NONE)f=x.meters;}if(f>=0){w++;d.add(f);if(f<150)late++;}}}
  Collections.sort(d);System.out.printf("Posicion cada %d s: avisados %d de %d; mediana %d m; a menos de 150 m: %d%n",step,w,n,d.get(d.size()/2),late);}
 RadarEngine e=new RadarEngine(db);long t=0;int al=0;Runtime rt=Runtime.getRuntime();System.gc();long m0=rt.totalMemory()-rt.freeMemory();
 for(int k=0;k<6;k++)for(RadarDb.Radar r:db.radars)for(RadarDb.Line l:r.approaches){if(l==null)continue;for(double m=0;m<l.length();m+=30,t+=1000){double[] p=Simulador.at(l,m);if(e.update(p[0],p[1],p[2],108,t).sound!=Alert.Sound.NONE)al++;}}
 System.gc();long m1=rt.totalMemory()-rt.freeMemory();java.lang.reflect.Field f=RadarEngine.class.getDeclaredField("tracks");f.setAccessible(true);
 System.out.printf("Viaje de %d horas: %d avisos, memoria %.1f -> %.1f MB, radares en seguimiento %d%n",t/3600000,al,m0/1e6,m1/1e6,((Map<?,?>)f.get(e)).size()); } }
