package moi3.radar;
import java.io.File; import java.util.*;
public final class Casos {
 static int bad; static void ok(String n,boolean v){System.out.println((v?"OK    ":"FALLO ")+n);if(!v)bad++;}
 public static void main(String[] a) throws Exception { RadarDb db=RadarDb.load(new File(a[0])); RadarDb.Radar r=null;
  for(RadarDb.Radar x:db.radars)if(x.route!=null&&x.limit>=90&&x.route.length()>6000&&x.approaches.length==1&&x.approaches[0].length()>1500){r=x;break;}
  RadarDb one=Simulador.one(db,r);RadarDb.Line l=Simulador.join(r.approaches[0],r.route);double v=100,ap=r.approaches[0].length();
  System.out.println("Tramo "+r.road+" limite "+r.limit+" longitud "+Math.round(r.route.length()));
  // Tunel: 60 s sin posicion dentro del tramo
  RadarEngine e=new RadarEngine(one);Alert w=null;long t=0;for(double m=0;m<l.length()-100;m+=v/3.6,t+=1000){boolean gap=m>ap+1500&&m<ap+1500+60*v/3.6;double[] p=Simulador.at(l,m);w=gap?e.lost(t):e.update(p[0],p[1],p[2],v,t);if(gap&&w.kind!=Alert.Kind.NONE)bad++;}
  ok("Tunel de 60 s: la media se conserva ("+w+")",w.kind==Alert.Kind.IN_SECTION&&Math.abs(w.average-v)<=2);
  // Incorporacion a mitad
  e=new RadarEngine(one);boolean avg=false,in=false;t=0;for(double m=ap+3000;m<l.length();m+=v/3.6,t+=1000){double[] p=Simulador.at(l,m);w=e.update(p[0],p[1],p[2],v,t);in|=w.kind==Alert.Kind.IN_SECTION;avg|=w.average>=0;}
  ok("Entrar a mitad: avisa del tramo sin inventar media",in&&!avg);
  // Salida antes del final: se aleja en perpendicular
  e=new RadarEngine(one);t=0;double[] p=null;for(double m=0;m<ap+3000;m+=v/3.6,t+=1000){p=Simulador.at(l,m);w=e.update(p[0],p[1],p[2],v,t);}
  double h=(p[2]+90)%360;for(int i=1;i<40;i++,t+=1000)w=e.update(p[0]+i*25*Math.cos(Math.toRadians(h))/Geo.M,p[1]+i*25*Math.sin(Math.toRadians(h))/(Geo.M*Math.cos(Math.toRadians(p[0]))),h,v,t);
  ok("Salir antes del final: el tramo se cierra",w.kind==Alert.Kind.NONE);
  // Valores invalidos
  e=new RadarEngine(db);ok("Datos no validos no fallan",e.update(Double.NaN,0,0,0,0).kind==Alert.Kind.NONE&&e.update(0,0,0,50,1).kind==Alert.Kind.NONE&&e.update(40,-3,-1,50,2).kind==Alert.Kind.NONE);
  // Exceso en fijo
  for(RadarDb.Radar x:db.radars)if(!x.section&&x.limit==100&&x.approaches.length==1&&x.approaches[0].length()>1500){int n=0;for(Alert q:Simulador.drive(new RadarEngine(Simulador.one(db,x)),x.approaches[0],115,4,0,0))if(q.sound!=Alert.Sound.NONE)n++;ok("Fijo a 115 en 100: solo los 2 avisos normales ("+n+")",n==2);break;}
  // Archivo cortado
  byte[] b=java.nio.file.Files.readAllBytes(new File(a[0]).toPath());File f=File.createTempFile("radar",".bin");java.nio.file.Files.write(f.toPath(),Arrays.copyOf(b,b.length/2));boolean c=false;try{RadarDb.load(f);}catch(java.io.IOException x){c=true;}f.delete();ok("Archivo cortado se rechaza",c);
  if(bad>0)System.exit(1);
 }}
