package com.olgun.kart;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

public class LanTlsTest {
 @Test public void identityRoundTrip()throws Exception{
  LanTls.Identity first=LanTls.generate();
  LanTls.Identity restored=LanTls.decode(first.key.getEncoded(),first.cert.getEncoded());
  assertEquals(LanTls.fingerprint(first.cert),LanTls.fingerprint(restored.cert));
 }
 @Test public void secureTransferAndWrongPin()throws Exception{
  LanTls.Identity id=LanTls.generate();
  assertTrue(exchange(id,LanTls.fingerprint(id.cert)));
  assertFalse(exchange(id,LanTls.fingerprint(LanTls.generate().cert)));
 }
 private boolean exchange(LanTls.Identity id,String pin)throws Exception{
  ExecutorService worker=Executors.newSingleThreadExecutor();
  try(SSLServerSocket server=(SSLServerSocket)LanTls.server(id).getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress())){
   LanTls.configure(server);server.setSoTimeout(5000);
   Future<Boolean> result=worker.submit(()->{try(SSLSocket s=(SSLSocket)server.accept()){s.setSoTimeout(5000);s.startHandshake();int b=s.getInputStream().read();s.getOutputStream().write(b+1);s.getOutputStream().flush();return b==41;}catch(SSLException e){return false;}});
   boolean client=false;
   try(SSLSocket s=(SSLSocket)LanTls.client(pin).getSocketFactory().createSocket(InetAddress.getLoopbackAddress(),server.getLocalPort())){
    LanTls.configure(s);s.setSoTimeout(5000);s.startHandshake();s.getOutputStream().write(41);s.getOutputStream().flush();client=s.getInputStream().read()==42;
   }catch(SSLException expected){}
   return result.get(7,TimeUnit.SECONDS)&&client;
  }finally{worker.shutdownNow();}
 }
}
