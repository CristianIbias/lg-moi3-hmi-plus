package moi3.radar;
import java.io.File; import java.util.*;
public final class Diag { public static void main(String[] a) throws Exception {
 RadarDb db=RadarDb.load(new File(a[0])); int[] n=new int[6]; int secs=0,single=0,k=0;
 for(RadarDb.Radar r:db.radars)for(RadarDb.Line l:r.approaches){ if(l==null||l.length()<150)continue; double v=r.limit>0?r.limit:80;
  int c=0;for(Alert x:Simulador.drive(new RadarEngine(Simulador.one(db,r)),l,v,4,60,1000))if(x.kind!=Alert.Kind.NONE)c++;
  if(c>0){n[Math.min(5,c)]++;if(r.approaches.length==1)single++; if(r.section)secs++;}
  if(r.approaches.length==1){c=0;Alert w=null;for(Alert x:Simulador.drive(new RadarEngine(Simulador.one(db,r)),Simulador.rev(l),v,4,0,1000))if(x.kind!=Alert.Kind.NONE){c++;w=x;}
   if(c>0&&k++<8)System.out.println("contrario "+r.lat+","+r.lon+" n="+c+" "+w+" long="+Math.round(l.length()));}
 }
 System.out.println("paralela por duracion s "+Arrays.toString(n)+" un solo camino="+single+" tramo="+secs);
 k=0;for(RadarDb.Radar r:db.radars){if(r.route==null||r.limit==0||r.approaches.length==0||r.approaches[0]==null||r.route.length()<1500)continue;
  RadarDb.Line p=r.approaches[0];List<Alert> o=Simulador.drive(new RadarEngine(Simulador.one(db,r)),Simulador.join(p,r.route),r.limit*1.1,4,0,1000);
  Alert w=null;boolean m=false;for(Alert x:o){if(x.kind==Alert.Kind.IN_SECTION){w=x;if(x.average>=0)m=true;}}
  if(!m&&k++<14)System.out.println("tramo "+r.road+" "+r.lat+","+r.lon+" aprox="+Math.round(p.length())+" ruta="+Math.round(r.route.length())+" caminos="+r.approaches.length+" salto="+Math.round(Geo.distance(p.lat[p.lat.length-1],p.lon[p.lon.length-1],r.route.lat[0],r.route.lon[0]))+" ult="+w);}
}}
