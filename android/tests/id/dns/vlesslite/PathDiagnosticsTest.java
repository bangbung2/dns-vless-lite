package id.dns.vlesslite;
import java.lang.reflect.*;
import java.net.*;
import java.io.*;

public final class PathDiagnosticsTest {
 static void check(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Method skip=PathDiagnostics.class.getDeclaredMethod("skip",byte[].class,int.class,int.class);skip.setAccessible(true);
  check((Integer)skip.invoke(null,new byte[]{3,'w','w','w',0},0,5)==5);
  check((Integer)skip.invoke(null,new byte[]{(byte)192,12},0,2)==2);
  for(byte[] b:new byte[][]{new byte[]{3,1},new byte[]{(byte)192},new byte[]{64},new byte[0]}){
   try{skip.invoke(null,b,0,b.length);throw new AssertionError();}catch(InvocationTargetException e){check(e.getCause() instanceof IOException);}
  }
  Method failure=PathDiagnostics.class.getDeclaredMethod("failure",Exception.class);failure.setAccessible(true);
  check(failure.invoke(null,new SocketTimeoutException("private example must not appear")).equals("timeout"));
  check(failure.invoke(null,new javax.net.ssl.SSLHandshakeException("private example must not appear")).equals("TLS handshake gagal"));
  check(failure.invoke(null,new IOException("private example must not appear")).equals("I/O gagal"));
  PathDiagnostics p=new PathDiagnostics("1.1.1.1:53");check(p.summary().contains("Resolver aktif: 1.1.1.1:53"));p.close();p.close();
  System.out.println("Path diagnostic parser, safe failure labels, summary, idempotent close: PASS");
 }
}
