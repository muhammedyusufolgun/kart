package com.olgun.kart;

import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.security.spec.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.net.ssl.*;

/** Standard software EC identity; private bytes must be protected by the platform at rest. */
final class LanTls {
 static final class Identity {
  final PrivateKey key; final X509Certificate cert;
  Identity(PrivateKey k,X509Certificate c){key=k;cert=c;}
 }
 static Identity generate() throws Exception {
  KeyPairGenerator generator=KeyPairGenerator.getInstance("EC");
  generator.initialize(new ECGenParameterSpec("secp256r1"));
  KeyPair kp=generator.generateKeyPair();
  byte[] algorithm=seq(oid(42,134,72,206,61,4,3,2)); // ecdsa-with-SHA256, 1.2.840.10045.4.3.2
  byte[] name=seq(der(0x31,seq(oid(85,4,3),der(0x0c,"Kart LAN".getBytes(StandardCharsets.UTF_8)))));
  Calendar start=Calendar.getInstance(TimeZone.getTimeZone("UTC")),end=(Calendar)start.clone();
  start.add(Calendar.DAY_OF_YEAR,-1);end.add(Calendar.YEAR,20);
  byte[] serial=new byte[16];new SecureRandom().nextBytes(serial);
  byte[] tbs=seq(der(0xa0,der(2,new byte[]{2})),der(2,new BigInteger(1,serial).add(BigInteger.ONE).toByteArray()),algorithm,name,seq(time(start.getTime()),time(end.getTime())),name,kp.getPublic().getEncoded());
  Signature signer=Signature.getInstance("SHA256withECDSA");signer.initSign(kp.getPrivate());signer.update(tbs);
  byte[] signed=seq(tbs,algorithm,der(3,join(new byte[]{0},signer.sign())));
  return decode(kp.getPrivate().getEncoded(),signed);
 }
 static Identity decode(byte[] key,byte[] certificate)throws Exception{
  PrivateKey privateKey=KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(key));
  X509Certificate cert=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(certificate));
  cert.checkValidity();cert.verify(cert.getPublicKey());
  byte[] proof={1,4,9,16};
  Signature signature=Signature.getInstance("SHA256withECDSA");signature.initSign(privateKey);signature.update(proof);byte[] signed=signature.sign();signature.initVerify(cert);signature.update(proof);if(!signature.verify(signed))throw new GeneralSecurityException("Private key does not match certificate");
  return new Identity(privateKey,cert);
 }
 static String fingerprint(X509Certificate cert)throws GeneralSecurityException{
  byte[] digest=MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());StringBuilder s=new StringBuilder();
  for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
 }
 static SSLContext server(Identity identity)throws Exception{
  char[] password=new char[0];KeyStore store=KeyStore.getInstance("PKCS12");store.load(null,password);
  store.setKeyEntry("kart",identity.key,password,new java.security.cert.Certificate[]{identity.cert});
  KeyManagerFactory factory=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());factory.init(store,password);
  SSLContext context=SSLContext.getInstance("TLS");context.init(factory.getKeyManagers(),null,new SecureRandom());return context;
 }
 static SSLContext client(String pin)throws Exception{
  X509TrustManager tm=new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("Unexpected client certificate");}
   public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
    if(chain==null||chain.length!=1)throw new CertificateException("Unexpected server certificate");
    try{chain[0].checkValidity();if(!MessageDigest.isEqual(pin.getBytes(StandardCharsets.US_ASCII),fingerprint(chain[0]).getBytes(StandardCharsets.US_ASCII)))throw new CertificateException("Device fingerprint mismatch");}catch(GeneralSecurityException e){throw new CertificateException(e);}
   }
  };
  SSLContext c=SSLContext.getInstance("TLS");c.init(null,new TrustManager[]{tm},new SecureRandom());return c;
 }
 static void configure(SSLServerSocket socket){socket.setEnabledProtocols(protocols(socket.getSupportedProtocols()));}
 static void configure(SSLSocket socket){socket.setEnabledProtocols(protocols(socket.getSupportedProtocols()));}
 private static String[] protocols(String[] supported){ArrayList<String> result=new ArrayList<>();for(String s:new String[]{"TLSv1.3","TLSv1.2"})if(Arrays.asList(supported).contains(s))result.add(s);return result.toArray(new String[0]);}
 private static byte[] time(Date date){SimpleDateFormat f=new SimpleDateFormat("yyyyMMddHHmmss'Z'",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));return der(0x18,f.format(date).getBytes(StandardCharsets.US_ASCII));}
 private static byte[] oid(int... octets){byte[] data=new byte[octets.length];for(int i=0;i<octets.length;i++)data[i]=(byte)octets[i];return der(6,data);}
 private static byte[] seq(byte[]... values){return der(0x30,join(values));}
 private static byte[] join(byte[]... values){ByteArrayOutputStream out=new ByteArrayOutputStream();for(byte[] v:values)out.write(v,0,v.length);return out.toByteArray();}
 private static byte[] der(int tag,byte[] value){
  ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(tag);int n=value.length;
  if(n<128)out.write(n);else{int count=0;for(int x=n;x>0;x>>>=8)count++;out.write(0x80|count);for(int i=count-1;i>=0;i--)out.write((n>>>(8*i))&255);}
  out.write(value,0,value.length);return out.toByteArray();
 }
}
