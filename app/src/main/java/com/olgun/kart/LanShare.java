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
import javax.security.auth.x500.X500Principal;

final class LanShare {
 private static final String TYPE="_kartmatch._tcp.", ALIAS="kart-lan-v1", MAGIC="KART-LAN-1";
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
 private NsdManager.RegistrationListener registration;
 private NsdManager.DiscoveryListener discovery;
 private String registeredName="";
 private Network activeNetwork; private String activeAddress=""; private long startedAt; private boolean foreground;
 private final Runnable monitor=new Runnable(){public void run(){if(!foreground)return;refresh();ui.postDelayed(this,2000);}};
 LanShare(MainActivity a){
  activity=a; nsd=(NsdManager)a.getSystemService(Context.NSD_SERVICE);cm=(ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
  prefs=a.getSharedPreferences("kart_lan",Context.MODE_PRIVATE);
  String id=prefs.getString("device",null);
  if(id==null){id=UUID.randomUUID().toString().substring(0,8);prefs.edit().putString("device",id).commit();}
  ownName="Kart-"+id;
 }
 private Network wifi(){
  for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return n;}return null;
 }
 private InetAddress localAddress(Network n)throws IOException{
  LinkProperties p=cm.getLinkProperties(n);if(p!=null)for(LinkAddress a:p.getLinkAddresses())if(a.getAddress() instanceof Inet4Address)return a.getAddress();
  throw new IOException("Wi-Fi IPv4 adresi bulunamadı");
 }
 private void toast(String msg){ui.post(()->{if(running&&!activity.isDestroyed())activity.toast(msg);});}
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
  running=false;generation++;sending=false;peers.clear();registeredName="";activeNetwork=null;activeAddress="";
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
 private static String fingerprint(X509Certificate cert)throws GeneralSecurityException{return hash(cert.getEncoded());}
 private synchronized KeyStore keys()throws Exception{
  KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);
  if(!k.containsAlias(ALIAS)){
   KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
   Calendar end=Calendar.getInstance();end.add(Calendar.YEAR,20);
   gen.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY|KeyProperties.PURPOSE_DECRYPT)
    .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
    .setCertificateSubject(new X500Principal("CN=Kart LAN")).setCertificateNotAfter(end.getTime()).build());gen.generateKeyPair();
  }return k;
 }
 private SSLContext serverContext(KeyStore k)throws Exception{
  final PrivateKey key=(PrivateKey)k.getKey(ALIAS,null);final X509Certificate cert=(X509Certificate)k.getCertificate(ALIAS);
  X509KeyManager km=new X509KeyManager(){
   public String[] getClientAliases(String t,Principal[] i){return null;}
   public String chooseClientAlias(String[] t,Principal[] i,Socket s){return null;}
   public String[] getServerAliases(String t,Principal[] i){return "RSA".equals(t)?new String[]{ALIAS}:null;}
   public String chooseServerAlias(String t,Principal[] i,Socket s){return "RSA".equals(t)?ALIAS:null;}
   public X509Certificate[] getCertificateChain(String a){return ALIAS.equals(a)?new X509Certificate[]{cert}:null;}
   public PrivateKey getPrivateKey(String a){return ALIAS.equals(a)?key:null;}
  };
  SSLContext c=SSLContext.getInstance("TLSv1.2");c.init(new KeyManager[]{km},null,random);return c;
 }
 private SSLContext clientContext(String pin)throws Exception{
  X509TrustManager tm=new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("Client certificate not supported");}
   public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
    if(chain==null||chain.length!=1)throw new CertificateException("Unexpected certificate");
    try{chain[0].checkValidity();if(!MessageDigest.isEqual(pin.getBytes(StandardCharsets.US_ASCII),fingerprint(chain[0]).getBytes(StandardCharsets.US_ASCII)))throw new CertificateException("Device fingerprint mismatch");}catch(GeneralSecurityException e){throw new CertificateException(e);}
   }
  };
  SSLContext c=SSLContext.getInstance("TLSv1.2");c.init(null,new TrustManager[]{tm},random);return c;
 }
 private void serve(Network n,int g){
  SSLServerSocket ss=null;
  try{
   KeyStore k=keys();String pin=fingerprint((X509Certificate)k.getCertificate(ALIAS));
   ss=(SSLServerSocket)serverContext(k).getServerSocketFactory().createServerSocket();
   ss.setEnabledProtocols(new String[]{"TLSv1.2"});ss.bind(new InetSocketAddress(localAddress(n),0));
   if(!alive(g))return;server=ss;if(!alive(g))return;int port=ss.getLocalPort();
   ui.post(()->{if(alive(g))register(port,pin,g);});
   while(alive(g)){SSLSocket s=(SSLSocket)ss.accept();sockets.add(s);try(SSLSocket connection=s){s.setSoTimeout(120000);receive(s,pin,g);}catch(Exception e){if(alive(g))toast("Aktarım tamamlanamadı");}finally{sockets.remove(s);}}
  }catch(Exception e){if(alive(g))toast("Wi-Fi alıcısı başlatılamadı: "+e.getMessage());}
  finally{if(ss!=null)try{ss.close();}catch(IOException ignored){}if(server==ss)server=null;}
 }
 private void register(int port,String pin,int g){
  NsdServiceInfo info=new NsdServiceInfo();info.setServiceName(ownName);info.setServiceType(TYPE);info.setPort(port);info.setAttribute("fp",pin);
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
    .setOnDismissListener(d->latch.countDown()).create();dialog[0].show();
  });
  boolean done=latch.await(90,TimeUnit.SECONDS);if(!done)ui.post(()->{if(dialog[0]!=null)dialog[0].dismiss();});return done&&yes[0]&&alive(g);
 }
 private void receive(SSLSocket s,String pin,int g)throws Exception{
  s.startHandshake();DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
  if(!MAGIC.equals(in.readUTF()))return;String mode=in.readUTF();
  if("SEND".equals(mode)){String token=in.readUTF();boolean valid=token.matches("[A-Za-z0-9_-]{43}")&&prefs.getBoolean("incoming."+hash(token.getBytes(StandardCharsets.US_ASCII)),false);out.writeBoolean(valid);out.flush();if(!valid){mode=in.readUTF();if(!"PAIR2".equals(mode))return;}}
  if("PAIR2".equals(mode)){
   String nonce=in.readUTF(),senderName=in.readUTF(),senderPin=in.readUTF(),reverseToken=in.readUTF();
   if(!nonce.matches("[A-Za-z0-9_-]{22}")||!senderName.matches("Kart-[0-9a-f]{8}")||!senderPin.matches("[0-9a-f]{64}")||!reverseToken.matches("[A-Za-z0-9_-]{43}"))return;
   if(!approve("Cihaz eşleştirme","İki cihazda aynı kodu doğrulayın:\n"+code(pin+senderPin,nonce),"Eşleştir",g,()->true)){out.writeBoolean(false);out.flush();return;}
   String token=randomString(32);if(!prefs.edit().putBoolean("incoming."+hash(token.getBytes(StandardCharsets.US_ASCII)),true).putString("pin."+senderName,senderPin).putString("token."+senderName,reverseToken).commit()){out.writeBoolean(false);out.flush();return;}
   out.writeBoolean(true);out.writeUTF(token);out.flush();
  }else if("PAIR".equals(mode)){
   String nonce=in.readUTF();if(!nonce.matches("[A-Za-z0-9_-]{22}"))return;
   if(!approve("Cihaz eşleştirme","İki cihazda aynı kodu doğrulayın:\n"+code(pin,nonce),"Eşleştir",g,()->true)){out.writeBoolean(false);out.flush();return;}
   String token=randomString(32);if(!prefs.edit().putBoolean("incoming."+hash(token.getBytes(StandardCharsets.US_ASCII)),true).commit()){out.writeBoolean(false);out.flush();return;}
   out.writeBoolean(true);out.writeUTF(token);out.flush();
  }else if(!"SEND".equals(mode))return;
  int len=in.readInt();if(len<=0||len>MAX)throw new IOException("Kayıt boyutu geçersiz");
  byte[] bytes=new byte[len];in.readFully(bytes);JSONObject record=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
  String name=record.getString("name");if(name.trim().isEmpty()||name.length()>200)throw new IOException("Kayıt adı geçersiz");
  boolean saved=approve("Gelen eşleşme",name+"\nBu kayıt gönderildiği isimle kaydedilsin mi?","Al ve Kaydet",g,()->activity.receiveRecord(record));
  out.writeBoolean(saved);out.flush();
 }
 void send(JSONObject record){
  if(sending){toast("Bir aktarım zaten sürüyor");return;}
  if(wifi()==null){toast("İki cihazı aynı Wi-Fi ağına bağlayın");return;}
  refresh();if(!running){toast("Wi-Fi bağlantısı henüz hazır değil");return;}
  final byte[] payload=record.toString().getBytes(StandardCharsets.UTF_8);
  if(payload.length>MAX){toast("Kayıt 8 MB sınırını aşıyor");return;}
  sending=true;int g=generation;toast("Aynı Wi-Fi ağındaki cihazlar aranıyor...");
  awaitPeers(payload,g,SystemClock.elapsedRealtime()+10000);
 }
 private void awaitPeers(byte[] payload,int g,long deadline){if(!alive(g))return;if(!peers.isEmpty()||SystemClock.elapsedRealtime()>=deadline){choosePeer(payload,g);return;}ui.postDelayed(()->awaitPeers(payload,g,deadline),500);}
 private void choosePeer(byte[] payload,int g){
  if(!alive(g))return;
  ArrayList<String> names=new ArrayList<>(peers.keySet());
  if(names.isEmpty()){sending=false;toast("Cihaz bulunamadı. Karşı cihazda uygulamayı açıp tekrar deneyin.");return;}
  ArrayList<String> trusted=new ArrayList<>();for(String n:names)if(prefs.contains("pin."+n))trusted.add(n);
  if(trusted.size()==1){resolve(peers.get(trusted.get(0)),payload,g);return;}
  if(names.size()==1){resolve(peers.get(names.get(0)),payload,g);return;}
  new AlertDialog.Builder(activity).setTitle("Gönderilecek cihazı seçin").setItems(names.toArray(new String[0]),(d,w)->resolve(peers.get(names.get(w)),payload,g))
   .setNegativeButton("İptal",(d,w)->sending=false).setOnCancelListener(d->sending=false).show();
 }
 private void resolve(NsdServiceInfo info,byte[] payload,int g){
  if(info==null){sending=false;toast("Cihaz artık ağda değil");return;}
  try{nsd.resolveService(info,new NsdManager.ResolveListener(){
   public void onResolveFailed(NsdServiceInfo i,int e){ui.post(()->{if(alive(g)){sending=false;toast("Cihaz adresi bulunamadı");}});}
   public void onServiceResolved(NsdServiceInfo i){if(alive(g))new Thread(()->transmit(i,payload,g),"kart-lan-send").start();}
  });}catch(Exception e){sending=false;toast("Cihaz adresi çözülemedi");}
 }
 private void transmit(NsdServiceInfo info,byte[] payload,int g){
  Socket raw=null;
  try{
   String name=info.getServiceName();byte[] fp=info.getAttributes().get("fp");if(fp==null)throw new IOException("Cihaz kimliği yok");
   String advertised=new String(fp,StandardCharsets.US_ASCII);if(!advertised.matches("[0-9a-f]{64}"))throw new IOException("Cihaz kimliği geçersiz");
   String known=prefs.getString("pin."+name,null),token=prefs.getString("token."+name,null);
   if(known!=null&&!known.equals(advertised))throw new IOException("Cihaz kimliği değişmiş; güvenlik nedeniyle durduruldu");
   Network net=wifi();if(net==null||!alive(g))throw new IOException("Wi-Fi bağlantısı yok");
   raw=net.getSocketFactory().createSocket();sockets.add(raw);raw.connect(new InetSocketAddress(info.getHost(),info.getPort()),7000);raw.setSoTimeout(120000);
   try(SSLSocket s=(SSLSocket)clientContext(advertised).getSocketFactory().createSocket(raw,info.getHost().getHostAddress(),info.getPort(),true)){
    s.setEnabledProtocols(new String[]{"TLSv1.2"});s.startHandshake();if(!alive(g))return;
    DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));out.writeUTF(MAGIC);
    boolean needsPair=known==null||token==null;
    if(!needsPair){out.writeUTF("SEND");out.writeUTF(token);out.flush();needsPair=!in.readBoolean();}
    if(needsPair){
     String senderPin=fingerprint((X509Certificate)keys().getCertificate(ALIAS)),nonce=randomString(16),reverseToken=randomString(32);
     out.writeUTF("PAIR2");out.writeUTF(nonce);out.writeUTF(ownName);out.writeUTF(senderPin);out.writeUTF(reverseToken);out.flush();
     if(!approve("Cihaz eşleştirme","Karşı cihazda aynı kodu doğrulayın:\n"+code(advertised+senderPin,nonce),"Eşleştir",g,()->true))return;
     if(!in.readBoolean())throw new IOException("Eşleştirme reddedildi");
     token=in.readUTF();if(!token.matches("[A-Za-z0-9_-]{43}"))throw new IOException("Eşleşme anahtarı geçersiz");
     if(!prefs.edit().putString("pin."+name,advertised).putString("token."+name,token).putBoolean("incoming."+hash(reverseToken.getBytes(StandardCharsets.US_ASCII)),true).commit())throw new IOException("Eşleşme kaydedilemedi");
    }
    if(!alive(g))return;out.writeInt(payload.length);out.write(payload);out.flush();
    toast(in.readBoolean()?"Eşleşme karşı cihazda kaydedildi":"Kayıt kabul edilmedi veya kaydedilemedi");
   }
  }catch(Exception e){toast("Gönderilemedi: "+e.getMessage());}
  finally{if(raw!=null){sockets.remove(raw);try{raw.close();}catch(IOException ignored){}}ui.post(()->{if(alive(g))sending=false;});}
 }
}
