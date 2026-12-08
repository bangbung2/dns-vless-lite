package id.dns.vlesslite;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
/** One-shot TXT check against the chosen resolver, like dig @resolver google.com TXT +time=3 +tries=1. */
final class DnsCheck {
 interface Protector {void protect(DatagramSocket socket);}
 static volatile Protector protector;
 static final class Result {
  final boolean ok;final long millis;final String detail;
  Result(boolean ok,long ms,String d){this.ok=ok;millis=ms;detail=d;}
 }
 private DnsCheck(){}
 static byte[] query(int id){
  return new byte[]{(byte)(id>>8),(byte)id,1,0,0,1,0,0,0,0,0,0,
   6,'g','o','o','g','l','e',3,'c','o','m',0,0,16,0,1};
 }
 static String parse(byte[] b,int size,int id)throws IOException{
  if(size<12)throw new IOException("respons terlalu pendek");
  if(((b[0]&255)<<8|(b[1]&255))!=id)throw new IOException("ID respons tidak cocok");
  if((b[2]&128)==0)throw new IOException("bukan respons DNS");
  int rcode=b[3]&15;
  int qd=((b[4]&255)<<8)|(b[5]&255);
  int an=((b[6]&255)<<8)|(b[7]&255);
  int at=12;
  for(int i=0;i<qd;i++)at=PathDiagnostics.skip(b,at,size)+4;
  if(rcode!=0)throw new IOException("RCODE "+rcode);
  if(an==0)return "";
  StringBuilder txt=new StringBuilder();
  for(int i=0;i<an;i++){
   at=PathDiagnostics.skip(b,at,size);
   if(at+10>size)throw new IOException("respons rusak");
   int type=((b[at]&255)<<8)|(b[at+1]&255);
   int n=((b[at+8]&255)<<8)|(b[at+9]&255);
   at+=10;
   if(at+n>size)throw new IOException("respons rusak");
   if(type==16){
    StringBuilder rec=new StringBuilder();
    int p=at,end=at+n;
    while(p<end){
     int len=b[p]&255;p++;
     if(p+len>end)break;
     rec.append(new String(b,p,len,StandardCharsets.UTF_8));
     p+=len;
    }
    if(rec.length()>0){if(txt.length()>0)txt.append(" · ");txt.append(rec);}
   }
   at+=n;
  }
  if(txt.length()==0)return "";
  return txt.toString();
 }
 static Result run(String host,int port){
  long start=System.nanoTime();
  DatagramSocket sock=null;
  try{
   int id=new SecureRandom().nextInt(65536);
   InetAddress addr=InetAddress.getByName(host);
   sock=addr instanceof Inet6Address?new DatagramSocket(0,InetAddress.getByName("::")):new DatagramSocket();
   Protector p=protector;
   if(p!=null)try{p.protect(sock);}catch(Exception ignored){}
   sock.setSoTimeout(3000);
   byte[] q=query(id);
   sock.send(new DatagramPacket(q,q.length,addr,port));
   byte[] buf=new byte[4096];
   DatagramPacket packet=new DatagramPacket(buf,buf.length);
   sock.receive(packet);
   long ms=(System.nanoTime()-start)/1000000L;
   String txt=parse(buf,packet.getLength(),id);
   if(txt.isEmpty())return new Result(true,ms,"AKTIF · "+ms+" ms · resolver merespons (NODATA)");
   if(txt.length()>100)txt=txt.substring(0,100)+"…";
   return new Result(true,ms,"AKTIF · "+ms+" ms · TXT: \""+txt+"\"");
  }catch(Exception e){
   long ms=(System.nanoTime()-start)/1000000L;
   return new Result(false,ms,"GAGAL · "+reason(e)+" · resolver mati, port 53 diblokir, atau jaringan lambat");
  }finally{
   if(sock!=null)sock.close();
  }
 }
 private static String reason(Exception e){
  if(e instanceof SocketTimeoutException)return "timeout 3 detik";
  if(e instanceof UnknownHostException)return "resolver tidak ditemukan";
  String m=e.getMessage();
  if(m==null||m.isEmpty())return "koneksi gagal";
  return m.length()>60?m.substring(0,60):m;
 }
}
