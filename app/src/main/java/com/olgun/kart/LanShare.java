package com.olgun.kart;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.*;
import android.net.nsd.*;
import android.os.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import android.util.Log;
import javax.security.auth.x500.X500Principal;

final class LanShare {
 private static final String TYPE="_kartmatch._tcp.", WRAP_ALIAS="kart-lan-wrap-v3", MAGIC="KART-LAN-3";
 private static final String IDENTITY_AAD="Kart LAN identity v3";
 private static final int MAX=8*1024*1024;
 private final MainActivity activity;
 private final NsdManager nsd;
 private final ConnectivityManager cm;
 private final SharedPreferences prefs;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final SecureRandom random=new SecureRandom();
 private final Map<String,NsdServiceInfo> peers=new LinkedHashMap<>();
 private final Set<Socket> sockets=Collections.synchronizedSet(new HashSet<>());
 private final String ownName;
 private volatile boolean running=false, sending=false;
 private volatile int generation=0;
 private volatile SSLServerSocket server;
 private final Set<AlertDialog> dialogs=new HashSet<>();
 private NsdManager.RegistrationListener registration;
 private NsdManager.DiscoveryListener discovery;
 private String registeredName="";
 private Network activeNetwork; private String activeAddress=""; private long startedAt; private boolean foreground;
 private final Runnable monitor=new Runnable(){public void run(){if(!foreground)return;refresh();ui.postDelayed(this,2000);}};
 LanShare(MainActivity a){
  activity=a; nsd=(NsdManager)a.getSystemService(Context.NSD_SERVICE);cm=(ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
  prefs=a.getSharedPreferences("kart_lan",Context.MODE_PRIVATE);
  String id=prefs.getString("device",null);
  if(id==null||!prefs.getBoolean("ec_identity_v3",false)){id=UUID.randomUUID().toString().substring(0,8);prefs.edit().clear().putString("device",id).putBoolean("ec_identity_v3",true).commit();}
  ownName="Kart-"+id;
 }
 private Network wifi(){
  for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return n;}return null;
 }
 private InetAddress localAddress(Network n)throws IOException{
  LinkProperties p=cm.getLinkProperties(n);if(p!=null)for(LinkAddress a:p.getLinkAddresses())if(a.getAddress() instanceof Inet4Address)return a.getAddress();
  throw new IOException("Wi-Fi IPv4 adresi bulunamadı");
 }
 private void toast(String msg){ui.post(()->{if(foreground&&!activity.isDestroyed())activity.toast(msg);});}
 void start(){if(foreground)return;foreground=true;ui.removeCallbacks(monitor);monitor.run();}
 private void refresh(){
  Network n=wifi();String address="";if(n!=null)try{address=localAddress(n).getHostAddress();}catch(IOException ignored){}
  if(n==null||address.isEmpty()){if(running)stopNetwork();return;}
  if(!running||!n.equals(activeNetwork)||!address.equals(activeAddress)||(server==null&&SystemClock.elapsedRealtime()-startedAt>10000)||(registration==null&&SystemClock.elapsedRealtime()-startedAt>10000)){
   stopNetwork();activeNetwork=n;activeAddress=address;running=true;startedAt=SystemClock.elapsedRealtime();int g=++generation;
   startDiscovery(g);Network network=n;new Thread(()->serve(network,g),"kart-lan-server").start();
  }else if(discovery==null)startDiscovery(generation);
 }
 void stop(){foreground=false;ui.removeCallbacks(monitor);stopNetwork();}
 private void stopNetwork(){
  running=false;generation++;sending=false;for(AlertDialog d:new ArrayList<>(dialogs))d.dismiss();dialogs.clear();peers.clear();registeredName="";activeNetwork=null;activeAddress="";
  if(discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){}discovery=null;}
  if(registration!=null){try{nsd.unregisterService(registration);}catch(Exception ignored){}registration=null;}
  SSLServerSocket old=server;server=null;if(old!=null)try{old.close();}catch(IOException ignored){}
  synchronized(sockets){for(Socket s:sockets)try{s.close();}catch(IOException ignored){}sockets.clear();}
 }
 private boolean alive(int g){return running&&generation==g;}
 private void startDiscovery(int g){
  if(discovery!=null)return;
  discovery=new NsdManager.DiscoveryListener(){
   public void onDiscoveryStarted(String t){}
   public void onDiscoveryStopped(String t){}
   public void onStartDiscoveryFailed(String t,int e){ui.post(()->{if(alive(g)){discovery=null;toast("Wi-Fi cihaz araması başlatılamadı");}});}
   public void onStopDiscoveryFailed(String t,int e){}
   public void onServiceFound(NsdServiceInfo i){ui.post(()->{if(alive(g)&&!ownName.equals(i.getServiceName())&&!registeredName.equals(i.getServiceName()))peers.put(i.getServiceName(),i);});}
   public void onServiceLost(NsdServiceInfo i){ui.post(()->{if(alive(g))peers.remove(i.getServiceName());});}
  };
  try{nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,discovery);}catch(Exception e){discovery=null;toast("Wi-Fi araması açılamadı");}
 }
 private static String hash(byte[] b)throws GeneralSecurityException{
  byte[] d=MessageDigest.getInstance("SHA-256").digest(b);StringBuilder s=new StringBuilder();for(byte x:d)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();
 }
 private static String code(String pin,String nonce)throws GeneralSecurityException{return hash((pin+":"+nonce).getBytes(StandardCharsets.US_ASCII)).substring(0,12).toUpperCase(Locale.ROOT);}
 private String randomString(int bytes){byte[] b=new byte[bytes];random.nextBytes(b);return Base64.encodeToString(b,Base64.NO_WRAP|Base64.URL_SAFE|Base64.NO_PADDING);}
 private static String fingerprint(X509Certificate cert)throws GeneralSecurityException{return LanTls.fingerprint(cert);}
 private static final Object ID_LOCK=new Object();
 private LanTls.Identity identity()throws Exception{
  synchronized(ID_LOCK){
   KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
   String encoded=prefs.getString("ec.key",null),iv=prefs.getString("ec.iv",null),cert=prefs.getString("ec.cert",null);
   boolean stored=encoded!=null||iv!=null||cert!=null;
   if(!store.containsAlias(WRAP_ALIAS)){
    if(stored)throw new GeneralSecurityException("Yerel cihaz anahtarı erişilemiyor; eşleştirme ayarları sıfırlanmalı");
    KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
    gen.init(new KeyGenParameterSpec.Builder(WRAP_ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());gen.generateKey();
   }
   SecretKey wrap=(SecretKey)store.getKey(WRAP_ALIAS,null);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
   if(stored){
    if(encoded==null||iv==null||cert==null)throw new GeneralSecurityException("Yerel cihaz kimliği eksik");
    cipher.init(Cipher.DECRYPT_MODE,wrap,new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
    cipher.updateAAD(IDENTITY_AAD.getBytes(StandardCharsets.UTF_8));byte[] plain=cipher.doFinal(Base64.decode(encoded,Base64.NO_WRAP));
    try{return LanTls.decode(plain,Base64.decode(cert,Base64.NO_WRAP));}finally{Arrays.fill(plain,(byte)0);}
   }
   LanTls.Identity created=LanTls.generate();
   cipher.init(Cipher.ENCRYPT_MODE,wrap);cipher.updateAAD(IDENTITY_AAD.getBytes(StandardCharsets.UTF_8));
   byte[] plain=created.key.getEncoded(),encrypted;
   try{encrypted=cipher.doFinal(plain);}finally{Arrays.fill(plain,(byte)0);}
   if(!prefs.edit().putString("ec.key",Base64.encodeToString(encrypted,Base64.NO_WRAP)).putString("ec.iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)).putString("ec.cert",Base64.encodeToString(created.cert.getEncoded(),Base64.NO_WRAP)).commit())throw new IOException("Cihaz kimliği kaydedilemedi");
   return created;
  }
 }
 private void serve(Network n,int g){
  SSLServerSocket ss=null;
  try{
   LanTls.Identity k=identity();String pin=fingerprint(k.cert);
   ss=(SSLServerSocket)LanTls.server(k).getServerSocketFactory().createServerSocket();
   LanTls.configure(ss);ss.bind(new InetSocketAddress(localAddress(n),0));
   if(!alive(g))return;server=ss;if(!alive(g))return;int port=ss.getLocalPort();
   ui.post(()->{if(alive(g))register(port,pin,g);});
   while(alive(g)){SSLSocket s=(SSLSocket)ss.accept();sockets.add(s);try(SSLSocket connection=s){s.setSoTimeout(180000);receive(s,pin,g);}catch(Exception e){Log.w("KartLan","Receive",e);if(alive(g))toast("Alıcı: "+reason(e));}finally{sockets.remove(s);}}
  }catch(Exception e){if(alive(g))toast("Wi-Fi alıcısı başlatılamadı: "+e.getMessage());}
  finally{if(ss!=null)try{ss.close();}catch(IOException ignored){}if(server==ss)server=null;}
 }
 private void register(int port,String pin,int g){
  NsdServiceInfo info=new NsdServiceInfo();info.setServiceName(ownName);info.setServiceType(TYPE);info.setPort(port);info.setAttribute("fp",pin);info.setAttribute("id",ownName);info.setAttribute("v","3");
  registration=new NsdManager.RegistrationListener(){
   public void onServiceRegistered(NsdServiceInfo s){ui.post(()->{if(alive(g)){registeredName=s.getServiceName();peers.remove(registeredName);}});}
   public void onRegistrationFailed(NsdServiceInfo s,int e){ui.post(()->{if(alive(g)){registration=null;toast("Wi-Fi cihazı duyurulamadı");}});}
   public void onServiceUnregistered(NsdServiceInfo s){}
   public void onUnregistrationFailed(NsdServiceInfo s,int e){}
  };
  try{nsd.registerService(info,NsdManager.PROTOCOL_DNS_SD,registration);}catch(Exception e){registration=null;toast("Wi-Fi cihazı duyurulamadı");}
 }
 private boolean approve(String title,String msg,String positive,int g,Callable<Boolean> action)throws Exception{
  CountDownLatch latch=new CountDownLatch(1);boolean[] yes={false};AlertDialog[] dialog={null};
  ui.post(()->{if(!alive(g)||activity.isFinishing()||activity.isDestroyed()){latch.countDown();return;}
   dialog[0]=new AlertDialog.Builder(activity).setTitle(title).setMessage(msg).setNegativeButton("Reddet",(d,w)->{})
    .setPositiveButton(positive,(d,w)->{if(alive(g)){try{yes[0]=action.call();}catch(Exception ignored){}}})
    .setOnDismissListener(d->{dialogs.remove(dialog[0]);latch.countDown();}).create();dialogs.add(dialog[0]);dialog[0].show();
  });
  boolean done=latch.await(90,TimeUnit.SECONDS);if(!done)ui.post(()->{if(dialog[0]!=null)dialog[0].dismiss();});return done&&yes[0]&&alive(g);
 }
 private static String reason(Exception e){
  if(e instanceof SSLException)return "Güvenli bağlantı kurulamadı ("+e.getClass().getSimpleName()+"): "+String.valueOf(e.getMessage());
  if(e instanceof SocketTimeoutException)return "Bağlantı veya onay zaman aşımı";
  if(e instanceof EOFException)return "Karşı cihaz bağlantıyı kapattı; iki cihazda da 1.7 sürümünü açın";
  return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
 }
 private static boolean validToken(String token){return token!=null&&token.matches("[A-Za-z0-9_-]{43}");}
 private static String tokenKey(String token)throws GeneralSecurityException{return "incoming."+hash(token.getBytes(StandardCharsets.US_ASCII));}
 private boolean pairedToken(String token)throws GeneralSecurityException{return validToken(token)&&prefs.getBoolean(tokenKey(token),false);}
 private boolean remember(String name,String pin,String outgoing,String incoming)throws GeneralSecurityException{
  SharedPreferences.Editor editor=prefs.edit().putString("pin."+name,pin).putString("token."+name,outgoing).putBoolean(tokenKey(incoming),true);
  String previous=prefs.getString("reverse."+name,null);
  if(validToken(previous)&&!previous.equals(incoming))editor.remove(tokenKey(previous));
  return editor.putString("reverse."+name,incoming).commit();
 }
 private void receive(SSLSocket s,String pin,int g)throws Exception{
  s.startHandshake();DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
  if(!MAGIC.equals(in.readUTF()))throw new IOException("Karşı cihazın uygulamasını 1.7 sürümüne güncelleyin");
  String token=in.readUTF();boolean trusted=pairedToken(token);out.writeBoolean(trusted);out.flush();
  if(!trusted){
   String nonce=in.readUTF(),senderName=in.readUTF(),senderPin=in.readUTF(),reverseToken=in.readUTF();
   if(!nonce.matches("[A-Za-z0-9_-]{22}")||!senderName.matches("Kart-[0-9a-f]{8}")||!senderPin.matches("[0-9a-f]{64}")||!validToken(reverseToken))throw new IOException("Eşleşme bilgisi geçersiz");
   String known=prefs.getString("pin."+senderName,null);
   if(known!=null&&!known.equals(senderPin)){out.writeBoolean(false);out.flush();throw new IOException("Cihaz kimliği değişmiş");}
   boolean accepted=approve("Cihaz eşleştirme",senderName+"\nİki cihazda aynı kodu doğrulayın:\n"+code(pin+senderPin,nonce),"Eşleştir",g,()->true);
   out.writeBoolean(accepted);out.flush();if(!accepted)return;
   if(!in.readBoolean())return;
   String issued=randomString(32);
   boolean committed=remember(senderName,senderPin,reverseToken,issued);
   out.writeBoolean(committed);if(committed)out.writeUTF(issued);out.flush();if(!committed)return;
   if(!in.readBoolean())return;toast(senderName+" eşleştirildi");
  }
  int len=in.readInt();
  if(len==0){out.writeBoolean(true);out.flush();return;}
  if(len<0||len>MAX)throw new IOException("Kayıt boyutu geçersiz");
  byte[] bytes=new byte[len];in.readFully(bytes);JSONObject record=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
  String name=record.getString("name");if(name.trim().isEmpty()||name.length()>200)throw new IOException("Kayıt adı geçersiz");
  boolean saved=approve("Gelen eşleşme",name+"\nBu kayıt gönderildiği isimle kaydedilsin mi?","Al ve Kaydet",g,()->activity.receiveRecord(record));
  out.writeBoolean(saved);out.flush();
 }
 void pair(){begin(null);}
 void send(JSONObject record){begin(record);}
 private void begin(JSONObject record){
  if(sending){toast("Bir bağlantı işlemi zaten sürüyor");return;}
  if(wifi()==null){toast("İki cihazı aynı Wi-Fi ağına bağlayın");return;}
  refresh();if(!running){toast("Wi-Fi bağlantısı henüz hazır değil");return;}
  final byte[] payload=record==null?new byte[0]:record.toString().getBytes(StandardCharsets.UTF_8);
  if(payload.length>MAX){toast("Kayıt 8 MB sınırını aşıyor");return;}
  sending=true;int g=generation;toast("Aynı Wi-Fi ağındaki cihazlar aranıyor...");
  awaitPeers(payload,g,SystemClock.elapsedRealtime()+15000);
 }
 private void awaitPeers(byte[] payload,int g,long deadline){if(!alive(g))return;if(!peers.isEmpty()||SystemClock.elapsedRealtime()>=deadline){choosePeer(payload,g);return;}ui.postDelayed(()->awaitPeers(payload,g,deadline),500);}
 private void choosePeer(byte[] payload,int g){
  if(!alive(g))return;
  ArrayList<String> names=new ArrayList<>(peers.keySet());
  if(names.isEmpty()){sending=false;toast("Cihaz bulunamadı. Karşı cihazda uygulamayı açıp tekrar deneyin.");return;}
  ArrayList<String> trusted=new ArrayList<>();for(String n:names)if(prefs.contains("pin."+n))trusted.add(n);
  if(payload.length>0&&trusted.size()==1){resolve(peers.get(trusted.get(0)),payload,g);return;}
  if(names.size()==1){resolve(peers.get(names.get(0)),payload,g);return;}
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(payload.length==0?"Eşleştirilecek cihazı seçin":"Gönderilecek cihazı seçin").setItems(names.toArray(new String[0]),(d,w)->resolve(peers.get(names.get(w)),payload,g))
   .setNegativeButton("İptal",(d,w)->sending=false).setOnCancelListener(d->sending=false).create();dialogs.add(dialog);dialog.setOnDismissListener(d->dialogs.remove(dialog));dialog.show();
 }
 private void resolve(NsdServiceInfo info,byte[] payload,int g){
  if(info==null){sending=false;toast("Cihaz artık ağda değil");return;}
  try{nsd.resolveService(info,new NsdManager.ResolveListener(){
   public void onResolveFailed(NsdServiceInfo i,int e){ui.post(()->{if(alive(g)){sending=false;toast("Cihaz adresi bulunamadı");}});}
   public void onServiceResolved(NsdServiceInfo i){if(alive(g))new Thread(()->transmit(i,payload,g),"kart-lan-send").start();}
  });}catch(Exception e){sending=false;toast("Cihaz adresi çözülemedi");}
 }
 private InetAddress address(NsdServiceInfo info)throws IOException{
  if(Build.VERSION.SDK_INT>=34){for(InetAddress a:info.getHostAddresses())if(a instanceof Inet4Address)return a;}
  InetAddress a=info.getHost();if(a instanceof Inet4Address)return a;
  throw new IOException("Karşı cihazın Wi-Fi IPv4 adresi bulunamadı");
 }
 private void transmit(NsdServiceInfo info,byte[] payload,int g){
  Socket raw=null;String stage="Cihaz bilgisi";
  try{
   byte[] fp=info.getAttributes().get("fp"),id=info.getAttributes().get("id"),v=info.getAttributes().get("v");
   if(fp==null||id==null||v==null||!"3".equals(new String(v,StandardCharsets.US_ASCII)))throw new IOException("İki cihazda da Kart-Eşleşme 1.7 sürümü gerekli");
   String name=new String(id,StandardCharsets.US_ASCII),advertised=new String(fp,StandardCharsets.US_ASCII);
   if(!name.matches("Kart-[0-9a-f]{8}")||!advertised.matches("[0-9a-f]{64}")||name.equals(ownName))throw new IOException("Cihaz kimliği geçersiz");
   String known=prefs.getString("pin."+name,null),token=prefs.getString("token."+name,null);
   if(known!=null&&!known.equals(advertised))throw new IOException("Cihaz kimliği değişmiş; güvenlik nedeniyle durduruldu");
   Network net=wifi();if(net==null||!alive(g))throw new IOException("Wi-Fi bağlantısı yok");
   InetAddress host=address(info);stage="Wi-Fi bağlantısı";
   raw=net.getSocketFactory().createSocket();sockets.add(raw);raw.connect(new InetSocketAddress(host,info.getPort()),10000);raw.setSoTimeout(180000);
   stage="TLS";
   try(SSLSocket s=(SSLSocket)LanTls.client(advertised).getSocketFactory().createSocket(raw,host.getHostAddress(),info.getPort(),true)){
    LanTls.configure(s);s.startHandshake();if(!alive(g))return;
    DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
    stage="Eşleşme";
    out.writeUTF(MAGIC);out.writeUTF(known!=null&&validToken(token)?token:"");out.flush();
    if(!in.readBoolean()){
     String senderPin=fingerprint(identity().cert),nonce=randomString(16),reverseToken=randomString(32);
     out.writeUTF(nonce);out.writeUTF(ownName);out.writeUTF(senderPin);out.writeUTF(reverseToken);out.flush();
     boolean confirmed=approve("Cihaz eşleştirme",name+"\nKarşı cihazda aynı kodu doğrulayın:\n"+code(advertised+senderPin,nonce),"Eşleştir",g,()->true);
     if(!in.readBoolean()){toast("Eşleştirme karşı cihazda reddedildi");return;}
     out.writeBoolean(confirmed);out.flush();if(!confirmed){toast("Eşleştirme iptal edildi");return;}
     if(!in.readBoolean())throw new IOException("Karşı cihaz eşleşmeyi kaydedemedi");
     token=in.readUTF();if(!validToken(token))throw new IOException("Eşleşme anahtarı geçersiz");
     boolean committed=remember(name,advertised,token,reverseToken);
     out.writeBoolean(committed);out.flush();if(!committed)throw new IOException("Eşleşme kaydedilemedi");
    }
    if(!alive(g))return;stage="Kayıt aktarımı";out.writeInt(payload.length);if(payload.length>0)out.write(payload);out.flush();
    boolean ok=in.readBoolean();
    toast(payload.length==0?(ok?name+" eşleştirildi; yeniden bağlantıda tanınacak":"Eşleşme tamamlanamadı"):(ok?"Eşleşme karşı cihazda kaydedildi":"Kayıt kabul edilmedi veya kaydedilemedi"));
   }
  }catch(Exception e){Log.w("KartLan",stage,e);if(alive(g))toast(stage+": "+reason(e));}
  finally{if(raw!=null){sockets.remove(raw);try{raw.close();}catch(IOException ignored){}}ui.post(()->{if(alive(g))sending=false;});}
 }
}
