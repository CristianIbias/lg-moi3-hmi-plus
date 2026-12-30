package moi3.radar;
import java.io.*; import java.util.*;
/** Quita el trazado a los radares de Espana y Portugal y conduce por las carreteras reales: mide que se pierde con solo el punto. */
public class PruebaPuntos { public static void main(String[] a) throws Exception {
 RadarDb db=RadarDb.load(new File(a[0])); 
 for(int mode=0;mode<3;mode++){ int n=0,ok=0,late=0,noisy=0,back=0,backN=0,side=0; List<Integer> f=new ArrayList<>();
  for(RadarDb.Radar r:db.radars){ if(r.point||r.light!=(mode==2)) continue; for(RadarDb.Line l:r.approaches){ if(l==null||l.length()<(mode==2?100:250)) continue; double v=r.light?45:r.limit>0?r.limit:80; if(mode==0&&v<80||mode==1&&v>=80) continue;
   RadarDb.Radar p=new RadarDb.Radar(); p.point=true; p.section=r.section; p.light=r.light; p.limit=r.limit; p.bearing=-1; int e=l.lat.length-1; p.lat=l.lat[e]; p.lon=l.lon[e]; p.road=""; p.approaches=new RadarDb.Line[0]; p.minLat=-90;p.maxLat=90;p.minLon=-180;p.maxLon=180; RadarDb one=Simulador.one(db,p);
   n++; int d=-1,s=0; for(Alert x:Simulador.drive(new RadarEngine(one),l,v,4,0,1000)){ if(x.sound!=Alert.Sound.NONE){ s++; if(d<0)d=x.meters; } } if(d>=0){ok++;f.add(d); if(d/(v/3.6)<5)late++; if(s>2)noisy++;}
   backN++; if(Simulador.any(Simulador.drive(new RadarEngine(one),Simulador.rev(l),v,4,0,1000)))back++; if(Simulador.any(Simulador.drive(new RadarEngine(one),l,v,4,60,1000)))side++; } }
  Collections.sort(f); System.out.printf("%s: %d llegadas, avisa %.1f%%, con menos de 5 s %.1f%%, primer aviso p5/mediana %d/%d m, mas de 2 pitidos %d, alejandose %d, paralela a 60 m %.0f%%%n",new String[]{"Carretera (80+)","Ciudad (<80)","Semaforos"}[mode],n,100.0*ok/n,100.0*late/n,f.get(f.size()/20),f.get(f.size()/2),noisy,back,100.0*side/n); } } }
