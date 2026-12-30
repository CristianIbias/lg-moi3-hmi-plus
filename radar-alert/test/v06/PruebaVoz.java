package moi3.radar;
import de.vw.mib.asl.internal.sound.utils.ServiceHelper; import de.vw.mib.rsi.*; import de.vw.mib.asl.internal.speechengine.rsi.tts.*; import de.vw.mib.asl.internal.speechengine.rsi.audiomanagement.*;
import java.lang.reflect.Proxy; import java.nio.file.*; import java.util.*; import java.util.function.*; import java.util.stream.*;
/** Un coche simulado con el servicio de voz: habla solo por ciertos canales, tarda, rechaza o no contesta. */
public class PruebaVoz {
 static int bad; static void ok(String n,boolean b){ System.out.println((b?"OK    ":"FALLO ")+n); if(!b)bad++; }
 static <T> RsiPromise<T> yes(T v){ return new RsiPromise<T>(){ public RsiPromise<Void> thenAccept(Consumer<? super T> c){c.accept(v);return yes(null);} public RsiPromise<T> onError(Consumer<Exception> c){return this;} }; }
 static <T> RsiPromise<T> no(){ return new RsiPromise<T>(){ public RsiPromise<Void> thenAccept(Consumer<? super T> c){return no();} public RsiPromise<T> onError(Consumer<Exception> c){c.accept(new Exception("409"));return this;} }; }
 static <T> RsiPromise<T> mute(){ return new RsiPromise<T>(){ public RsiPromise<Void> thenAccept(Consumer<? super T> c){return mute();} public RsiPromise<T> onError(Consumer<Exception> c){return this;} }; }
 static String mode="", works=""; static int asked; static List<String> spoken=new ArrayList<>(), others=new ArrayList<>(); static Map<String,String> conn=new HashMap<>(), text=new HashMap<>(), st=new HashMap<>(); static Map<String,List<String>> q=new HashMap<>();
 static Object car(java.lang.reflect.Method m,Object[] a){ switch(m.getName()){
  case "getAudioConnection": { String n=((String[])a[0])[0].substring(5); if(mode.equals("sincanal")) return yes((XResource<Connection>)()->Stream.empty()); return yes((XResource<Connection>)()->Stream.of(new Connection(){public String getId(){return n;} public String getUri(){return "/audiomanagement/connections/"+n;}})); }
  case "getServices": asked++; if(mode.equals("mudo")||mode.equals("tarde")&&asked<5) return mute(); return yes((XResource<Services>)()->Stream.of(new Services(){public String getId(){return "s";} public String getVoice(){return "female";} public String getLanguage(){return "es";}}));
  case "createPlayer": if(mode.equals("mudo")) return mute(); { String id="p"+(++seq); if(!((String)a[1]).startsWith("/audiom")||!"idle".equals(a[2])) return no(); conn.put(id,((String)a[1]).substring(29)); st.put(id,"initial"); return yes(player(id)); }
  case "createPrompt": { String id="f"+(++seq), t=(String)a[2]; boolean good=mode.equals("plano")?!t.startsWith("<")&&"synthesizing".equals(a[4]):mode.equals("largo")?"es-ES".equals(a[1])&&"synthesizing".equals(a[4]):mode.equals("nuncaprepara")?false:"synthesizing".equals(a[4])&&"es".equals(a[1]); syn.put(id,good?"synthesizing":mode.equals("largo")?"errorLanguageMismatch":"initialized"); text.put("/tts/prompts/"+id,t.replaceAll("<[^>]*>","")); return yes(prompt(id)); }
  case "all": if(mode.equals("noleer")) return no(); { List<Prompt> l=new ArrayList<>(); for(String u:text.keySet()){ String id=u.substring(13); l.add(prompt(id)); } XResource<Prompt> x=()->l.stream(); RsiPromise<Object> z=yes((Object)x); for(String u:text.keySet()){ String id=u.substring(13); if("synthesizing".equals(syn.get(id))&&!mode.equals("cola")) syn.put(id,"ready"); } return z; }
  case "updateQueue": q.put((String)a[0],(List<String>)a[1]); return yes(null);
  case "updateRequestedState": if(a[1].equals("playing")){ boolean pre=true; for(String u:q.get(a[0])) pre&=mode.equals("noleer")||mode.equals("cola")||"ready".equals(syn.get(u.substring(13))); if(!pre) st.put((String)a[0],"error"); else if(works.equals(conn.get(a[0]))||works.equals("*")){ st.put((String)a[0],mode.equals("parado")?"idle":"playing"); for(String u:q.get(a[0])) if(!mode.equals("parado")) spoken.add(conn.get(a[0])+":"+text.get(u)); } else st.put((String)a[0],"audioConnectionRejected"); } else st.put((String)a[0],"idle"); return yes(null);
  case "getPlayer": { String s=st.get(a[0]); if(s.equals("playing")) st.put((String)a[0],"playing2"); else if(s.equals("playing2")) st.put((String)a[0],"idle"); String r=s.replace("2",""); return yes(new Player(){public String getId(){return (String)a[0];} public String getUri(){return "";} public String getPlayerState(){return r;}}); }
  case "deletePrompt": if(text.remove("/tts/prompts/"+a[0])==null) others.add("borra ajeno"); return yes(null);
  default: others.add(m.getName()); return mute(); } }
 static int seq; static Map<String,String> syn=new HashMap<>(); static Prompt prompt(String id){ String s=syn.get(id); return new Prompt(){public String getId(){return id;} public String getUri(){return "/tts/prompts/"+id;} public String getSynthesisState(){return s;} public String getPlayState(){return null;}}; }
 static Player player(String id){ return new Player(){public String getId(){return id;} public String getUri(){return "/tts/players/"+id;} public String getPlayerState(){return "initial";}}; }
 static long t=0; static String last="";
 static void run(String m,String w,int max) throws Exception { mode=m;works=w;asked=0;spoken.clear();conn.clear();text.clear();st.clear(); Usb.voice=false; Voice.test(t++,true); Usb.voice=true; last=""; for(int i=0;i<max;i++,t+=1000){ String s=Voice.test(t,true); if(s!=null)last=s; Voice.tick(t); if(s!=null&&(s.startsWith("Voz: funciona\n")||s.startsWith("Voz: no ha"))) break; } }
 static Alert al(Alert.Kind k,Alert.Sound s){ return new Alert(k,s,100,200,0,false,false,-1,""); }
 public static void main(String[] a) throws Exception { { java.lang.reflect.Method lm=Class.forName("moi3.i18n.HmiLanguage").getDeclaredMethod("updateLanguage",String.class); lm.setAccessible(true); lm.invoke(null,"es_ES"); }
  RsiProxyFactory f=new RsiProxyFactory(){ public <T> T createRsiAccessProxy(Class<T> c){ return c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class[]{c},(x,m,r)->car(m,r))); } }; ServiceHelper.services=()->f;
  run("","*",200); ok("Habla a la primera y dice las tres frases "+spoken, spoken.size()==3&&spoken.get(0).equals("ANN_AMP_TTS_WARNING:Radar fijo")&&spoken.get(1).endsWith("Radar de tramo")&&spoken.get(2).endsWith("Cámara de semáforo")&&Voice.channel.equals("ANN_AMP_TTS_WARNING"));
  Thread.sleep(300); Voice.channel="x"; Usb.sounds(); ok("Se guarda el canal", Voice.channel.equals("ANN_AMP_TTS_WARNING"));
  Usb.voice=false; Voice.test(t,true); spoken.clear(); t+=1000; Voice.say(al(Alert.Kind.SECTION_AHEAD,Alert.Sound.NOTICE),t); int n=0; while(spoken.isEmpty()&&n<10){ t+=1000;n++;Voice.tick(t); } for(int i=0;i<10;i++){t+=1000;Voice.tick(t);} ok("Aviso real: habla "+n+" s despues del pitido "+spoken, n<=6&&spoken.equals(Arrays.asList("ANN_AMP_TTS_WARNING:Radar de tramo")));
  spoken.clear(); Voice.say(al(Alert.Kind.FIXED,Alert.Sound.NEAR),t); for(int i=0;i<8;i++){t+=1000;Voice.tick(t);} ok("En el segundo aviso no habla", spoken.isEmpty());
  Voice.say(al(Alert.Kind.FIXED,Alert.Sound.NOTICE),t); t+=6000; for(int i=0;i<8;i++){t+=1000;Voice.tick(t);} ok("Si llega tarde ya no lo dice", spoken.isEmpty());
  works="nada"; Voice.say(al(Alert.Kind.FIXED,Alert.Sound.NOTICE),t); for(int i=0;i<20;i++){t+=1000;Voice.tick(t);} works="*"; Voice.say(al(Alert.Kind.FIXED,Alert.Sound.NOTICE),t); for(int i=0;i<12;i++){t+=1000;Voice.tick(t);} ok("Canal ocupado (llamada): se salta y la siguiente vuelve a hablar", spoken.equals(Arrays.asList("ANN_AMP_TTS_WARNING:Radar fijo")));
  run("","ANN_AMP_TTS_READOUT_CONT",300); ok("Si solo va el tercer canal, lo encuentra", Voice.channel.equals("ANN_AMP_TTS_READOUT_CONT")&&spoken.size()==3);
  run("largo","*",300); ok("Si pide el idioma completo, lo encuentra", spoken.size()==3&&Voice.form==2);
  run("parado","*",700); ok("Parado y sin error NO cuenta como hablar (lo que paso en el coche)", Voice.channel.isEmpty()&&last.startsWith("Voz: no ha"));
  run("cola","*",700); ok("Si solo prepara la voz al ponerla en cola, tambien habla", spoken.size()==3);
  Files.createDirectories(Paths.get(System.getProperty("moi3.local.root"),"tmp/radar")); Files.write(Paths.get(System.getProperty("moi3.local.root"),"tmp/radar/ajustes.properties"),"sonido=Dynamic Function Blocking\nvoz=ANN_AMP_TTS_READOUT_CONT\nvoz.forma=3\n".getBytes()); Voice.channel="x"; ok("Olvida el falso funciona de la 1.7 y conserva tu sonido", Usb.sounds()[0].equals("Dynamic Function Blocking")&&Voice.channel.isEmpty());
  run("noleer","*",700); ok("Si no deja leer las frases, prueba igual", spoken.size()==3);
  run("nuncaprepara","*",600); ok("Si no prepara la voz, termina solo", last.startsWith("Voz: no ha"));
  run("tarde","*",200); ok("Espera a que arranque el servicio", spoken.size()==3);
  run("plano","*",200); ok("Si no admite marcas, prueba con texto normal", spoken.size()==3);
  run("","nada",700); ok("Si no puede, lo dice y se queda apagada: "+last.replace("\n"," "), last.startsWith("Voz: no ha")&&Voice.channel.isEmpty());
  run("mudo","*",700); ok("Servicio que no contesta: termina solo", last.startsWith("Voz: no ha"));
  run("sincanal","*",700); ok("Sin canales: termina solo", last.startsWith("Voz: no ha"));
  ok("No toca nada del asistente "+others, others.isEmpty()); ok("No deja frases olvidadas "+text.size(), text.isEmpty());
  System.out.println(bad==0?"TODO OK":bad+" FALLOS"); System.exit(0); } }
