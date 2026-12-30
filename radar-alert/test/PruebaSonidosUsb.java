package moi3.radar;
import de.vw.mib.asl.internal.sound.rsi.*; import de.vw.mib.asl.internal.sound.rsi.resource.*; import de.vw.mib.asl.internal.sound.utils.ServiceHelper; import de.vw.mib.rsi.*;
import java.lang.reflect.Proxy; import java.nio.file.*; import java.util.*; import java.util.function.*; import java.util.stream.*;
public class PruebaSonidosUsb {
 static List<String> played=new ArrayList<>(); static Set<String> bad=new HashSet<>(); static boolean listFails; static int busy; static int failures;
 static void ok(String n,boolean b){ System.out.println((b?"OK    ":"FALLO ")+n); if(!b)failures++; }
 static <T> RsiPromise<T> done(T v){ return new RsiPromise<T>(){ public RsiPromise<Void> thenAccept(Consumer<? super T> c){c.accept(v);return done(null);} public RsiPromise<T> onError(Consumer<Exception> c){return this;} }; }
 static <T> RsiPromise<T> fail(){ return new RsiPromise<T>(){ public RsiPromise<Void> thenAccept(Consumer<? super T> c){return fail();} public RsiPromise<T> onError(Consumer<Exception> c){c.accept(new Exception("x"));return this;} }; }
 static Wavefile w(String n){ return new Wavefile(){ public boolean getIsDefault(){return true;} public String getName(){return n;} }; }
 static void reset() throws Exception { for(String f:new String[]{"asked"}){ java.lang.reflect.Field x=Tone.class.getDeclaredField(f); x.setAccessible(true); x.setBoolean(null,false);} Tone.listed=false; Tone.files.clear(); Tone.use(new String[]{"","","",""}); played.clear(); bad.clear(); }
 static Alert al(Alert.Kind k,Alert.Sound s){ return new Alert(k,s,100,200,0,false,false,-1,""); }
 static void until(BooleanSupplier c) throws Exception { for(int i=0;i<80&&!c.getAsBoolean();i++) Thread.sleep(100); }
 public static void main(String[] a) throws Exception {{ java.lang.reflect.Method lm=Class.forName("moi3.i18n.HmiLanguage").getDeclaredMethod("updateLanguage",String.class); lm.setAccessible(true); lm.invoke(null,"es_ES"); }
  Path root=Paths.get(System.getProperty("moi3.local.root")), part=root.resolve("tmp/USB/PORT1/PART1"), dir=part.resolve("HMI+/Radar"), home=root.resolve("tmp/radar"); byte[] real=Files.readAllBytes(Paths.get(a[0]));
  Waveplayer pl=new Waveplayer(){ public boolean hasFile(){return busy>0&&busy-->0;} public Wavefile getFile(){return w("x");} public String getId(){return "h";} };
  WaveplayerRsi wr=new WaveplayerRsi(){ public RsiPromise<Waveplayer> getWaveplayerHmi(){return done(pl);} public RsiPromise<XResource<Wavefile>> getWavefilesByProperties(String[] q){ if(q.length==0) return listFails?fail():done(()->Stream.of(w("a.wav"),w("b.wav"),w("c.wav"))); return done(()->Stream.of(w("GOODBYE"))); } public RsiPromise<Void> playToneSingle(String i,Wavefile f,Connection c){ if(bad.contains(f.getName())) return fail(); played.add(f.getName()); return done(null);} };
  RsiProxyFactory f=new RsiProxyFactory(){ public <T> T createRsiAccessProxy(Class<T> c){ return c==WaveplayerRsi.class?c.cast(wr):c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class[]{c},(x,m,r)->done(new Connection(){}))); } }; ServiceHelper.services=()->f;
  // --- sonidos
  long t=0; Usb.testing=1; for(;t<=10000;t+=1000) Audition.tick(t,true);
  ok("Prueba: empieza por la despedida y sigue con los del coche "+played, played.equals(Arrays.asList("GOODBYE","a.wav")));
  for(;t<=13000;t+=1000) Audition.tick(t,true); Usb.testing=0; String r=Audition.tick(t,true); ok("Quitar el USB elige el que sonaba: "+r, "a.wav".equals(Tone.chosen.get(0))&&r.equals("Aviso: elegido\na"));
  until(()->Usb.sounds()[0].equals("a.wav")); ok("La eleccion queda guardada", Usb.sounds()[0].equals("a.wav"));
  played.clear(); Tone.play(al(Alert.Kind.FIXED,Alert.Sound.NOTICE)); ok("El aviso usa el sonido elegido", played.equals(Arrays.asList("a.wav")));
  bad.add("a.wav"); played.clear(); Tone.play(al(Alert.Kind.FIXED,Alert.Sound.NOTICE)); ok("Si el elegido falla, suena la despedida", played.equals(Arrays.asList("GOODBYE")));
  Tone.files.clear(); played.clear(); Tone.play(al(Alert.Kind.FIXED,Alert.Sound.NOTICE)); ok("Si el elegido ya no existe, suena la despedida", played.equals(Arrays.asList("GOODBYE")));
  reset(); Usb.testing=1; t=100000; String s=null; int n=0; for(;t<100000+1000*9;t+=1000) s=Audition.tick(t,true); Usb.testing=0; Audition.tick(t,true); ok("Quitarlo justo al cambiar elige el anterior", Tone.chosen.get(0).equals(""));
  reset(); bad.add("b.wav"); Usb.testing=1; t=200000; for(;t<260000;t+=1000){ String q=Audition.tick(t,true); if(q!=null)s=q; } ok("Un sonido que no se puede tocar se salta "+played, played.equals(Arrays.asList("GOODBYE","a.wav","c.wav"))&&s.equals("Fin de la prueba")); Usb.testing=0; Audition.tick(t,true); ok("Quitar el USB al final no cambia nada", Tone.chosen.get(0).equals(""));
  reset(); busy=4; Usb.testing=1; t=300000; for(;t<308000;t+=1000) s=Audition.tick(t,true); ok("Si el reproductor esta ocupado, espera y no se lo salta", played.equals(Arrays.asList("GOODBYE"))&&s.startsWith("Aviso 1/")); busy=0;
  Audition.tick(t,false); int c=played.size(); for(;t<340000;t+=1000) Audition.tick(t,false); ok("Al ponerse en marcha se para", played.size()==c); Usb.testing=0; Audition.tick(t,true); ok("... y no elige nada", Tone.chosen.get(0).equals(""));
  reset(); listFails=true; Usb.testing=1; Audition.tick(400000,true); s=Audition.tick(401000,true); ok("Sin lista de sonidos lo dice: "+s, s.equals("No hay otros sonidos")); Usb.testing=0; Audition.tick(402000,true);
  // --- un sonido por aviso
  listFails=false; reset(); Tone.use(new String[]{"a.wav","","",""}); Tone.catalogue(); t=500000;
  for(Alert x:new Alert[]{al(Alert.Kind.FIXED,Alert.Sound.NOTICE),al(Alert.Kind.SECTION_AHEAD,Alert.Sound.NOTICE),al(Alert.Kind.FIXED,Alert.Sound.NEAR),al(Alert.Kind.RED_LIGHT,Alert.Sound.NOTICE)}) Tone.play(x);
  ok("Sin elegir mas, todos usan el tuyo "+played, played.equals(Arrays.asList("a.wav","a.wav","a.wav","a.wav")));
  String seen=""; for(int k=0;k<3;k++){ Usb.testing=2|4|8; for(int e=0;e<13+7*k;e++,t+=1000) s=Audition.tick(t,true); seen+=s.replace("\n"," ")+"; "; Usb.testing=0; Audition.tick(t++,true); }
  ok("Tres archivos: un aviso cada vez que se pone el USB: "+seen, seen.startsWith("Tramo 2/4 a; Ya cerca 3/4 b; Sem")&&seen.contains("4/4 c")); 
  played.clear(); for(Alert x:new Alert[]{al(Alert.Kind.FIXED,Alert.Sound.NOTICE),al(Alert.Kind.SECTION_AHEAD,Alert.Sound.NOTICE),al(Alert.Kind.SECTION_AHEAD,Alert.Sound.NEAR),al(Alert.Kind.RED_LIGHT,Alert.Sound.NOTICE)}) Tone.play(x);
  ok("Cada aviso con el suyo "+played, played.equals(Arrays.asList("a.wav","a.wav","b.wav","c.wav")));
  until(()->Usb.sounds()[3].equals("c.wav")); ok("Se guardan los cuatro "+Arrays.toString(Usb.sounds()), Arrays.equals(Usb.sounds(),new String[]{"a.wav","a.wav","b.wav","c.wav"}));
  for(Thread h:Thread.getAllStackTraces().keySet()) if(h.getName().equals("Radar-ajustes")) h.join();
  Files.write(home.resolve("ajustes.properties"),"sonido=Dynamic Function Blocking\n".getBytes()); ok("Respeta el sonido elegido con la 0.6", Usb.sounds()[0].equals("Dynamic Function Blocking"));
  // --- sonido de serie
  Files.delete(home.resolve("ajustes.properties")); ok("Sin elegir nada, el de serie", Arrays.equals(Usb.sounds(),new String[]{Tone.DEFAULT,"","",""}));
  Alert[] todos={al(Alert.Kind.FIXED,Alert.Sound.NOTICE),al(Alert.Kind.SECTION_AHEAD,Alert.Sound.NOTICE),al(Alert.Kind.FIXED,Alert.Sound.NEAR),al(Alert.Kind.RED_LIGHT,Alert.Sound.NOTICE)};
  for(String z:new String[]{Tone.DEFAULT,Tone.DEFAULT+".wav","/x/dynamic function  blocking co-driver switch back.WAV"}){ reset(); Tone.use(Usb.sounds()); Tone.files.put("a.wav",w("a.wav")); Tone.files.put(z,w(z)); for(Alert x:todos) Tone.play(x); ok("Suena el de serie en los cuatro avisos: "+z, played.equals(Arrays.asList(z,z,z,z))); }
  reset(); Tone.use(Usb.sounds()); Tone.files.put("a.wav",w("a.wav")); Tone.play(todos[0]); ok("Si el coche no lo tiene, despedida", played.equals(Arrays.asList("GOODBYE")));
  reset(); Tone.use(new String[]{"","","",""}); Usb.saveSounds(); ok("Quien elige la despedida la conserva", Usb.sounds()[0].equals("")); played.clear(); Tone.play(todos[0]); ok("... y suena", played.equals(Arrays.asList("GOODBYE")));
  Files.write(home.resolve("ajustes.properties"),"sonido=a.wav\n".getBytes()); reset(); Tone.use(Usb.sounds()); Tone.files.put("a.wav",w("a.wav")); Tone.files.put(Tone.DEFAULT,w(Tone.DEFAULT)); Tone.play(todos[0]); ok("Quien eligio otro lo conserva", played.equals(Arrays.asList("a.wav")));
  // --- datos
  ok("Sin datos importados usa los del modulo", Usb.stored()==null);
  Files.createDirectories(dir); Files.createDirectories(root.resolve("proc")); Files.write(root.resolve("proc/mounts"),"/dev/sda /tmp/USB/PORT1/PART1 vfat rw 0 0\n".getBytes()); Usb.start();
  until(()->!Usb.state.equals("no")); ok("Detecta el USB: "+Usb.state, Usb.state.equals("HMI+ visto"));
  Files.write(dir.resolve("radares.bin"),Arrays.copyOf(real,real.length/2)); until(()->!Usb.news.isEmpty()); ok("Archivo cortado: "+Usb.news, Usb.news.contains("no válido")&&Usb.stored()==null&&Usb.fresh==null); Usb.news="";
  Files.write(dir.resolve("radares.bin"),new byte[0]); until(()->!Usb.news.isEmpty()); ok("Archivo vacio rechazado", Usb.news.contains("no válido")); Usb.news="";
  Files.write(dir.resolve("radares.bin"),real); until(()->!Usb.news.isEmpty()); ok("Archivo bueno: "+Usb.news, Usb.fresh!=null&&Usb.fresh.size()==24993&&Usb.stored().size()==24993); Usb.news="";
  Thread.sleep(2500); ok("No lo repite mientras sigue puesto", Usb.news.isEmpty());
  Files.write(dir.resolve("radares.bin"),new byte[100]); until(()->!Usb.news.isEmpty()); ok("Uno malo despues no pisa el guardado", Usb.stored()!=null&&Usb.stored().size()==24993); Usb.news="";
  Files.write(home.resolve("radares.bin"),new byte[50]); ok("Guardado danado: vuelve a los del modulo", Usb.stored()==null);
  Files.write(dir.resolve("probar-sonidos.txt"),new byte[0]); until(()->Usb.testing==1); ok("Ve probar-sonidos.txt",Usb.testing==1); Files.delete(dir.resolve("probar-sonidos.txt")); until(()->Usb.testing==0); ok("Ve que se ha quitado",Usb.testing==0);
  System.out.println(failures==0?"TODO OK":failures+" FALLOS"); System.exit(0);
 } }
