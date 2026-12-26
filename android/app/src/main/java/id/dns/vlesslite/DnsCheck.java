package id.dns.vlesslite;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
/** One-shot resolver check, like dig @resolver google.com <QTYPE> +time=3 +tries=1.
 *  Any record type from DnsProfile.QUERY_TYPES can be checked, not just TXT. */
final class DnsCheck {
 interface Protector {void protect(DatagramSocket socket);}
 static volatile Protector protector;
 static final class Result {
  final boolean ok;final long millis;final String detail;
  Result(boolean ok,long ms,String d){this.ok=ok;millis=ms;detail=d;}
 }
 private DnsCheck(){}
 static byte[] query(int id,int qtype){
  byte[] name={6,'g','o','o','g','l','e',3,'c','o','m',0};
  byte[] q=new byte[12+name.length+4];
  q[0]=(byte)(id>>8);q[1]=(byte)id;q[2]=1;q[5]=1;
  System.arraycopy(name,0,q,12,name.length);
  int at=12+name.length;
  q[at]=(byte)(qtype>>8);q[at+1]=(byte)qtype;q[at+3]=1;
  return q;
 }
 /** Reads the answer section and returns a compact one-line summary. */
 static String parse(byte[] b,int size,int id,String typeName)throws IOException{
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
   if(type==16||type==99){
    StringBuilder rec=new StringBuilder();
    int p=at,end=at+n;
    while(p<end){
     int len=b[p]&255;p++;
     if(p+len>end)break;
     rec.append(new String(b,p,len,StandardCharsets.UTF_8));
     p+=len;
    }
    if(rec.length()>0){if(txt.length()>0)txt.append(" · ");txt.append(rec);}
   }else if(type==1&&n==4){
    if(txt.length()>0)txt.append(" · ");
    txt.append(b[at]&255).append('.').append(b[at+1]&255).append('.').append(b[at+2]&255).append('.').append(b[at+3]&255);
   }
   at+=n;
  }
  if(txt.length()==0)return typeName+" "+an+" jwb";
  return txt.toString();
 }
 /** Backward-compatible two-argument form: TXT google.com. */
 static Result run(String host,int port){return run(host,port,"TXT",16);}
 /** One line out, always: "AKTIF · 87 ms · TXT: \"...\"" or "GAGAL · ...". */
 static Result run(String host,int port,String typeName,int qtype){
  long start=System.nanoTime();
  DatagramSocket sock=null;
  try{
   int id=new SecureRandom().nextInt(65536);
   InetAddress addr=InetAddress.getByName(host);
   sock=addr instanceof Inet6Address?new DatagramSocket(0,InetAddress.getByName("::")):new DatagramSocket();
   Protector p=protector;
   if(p!=null)try{p.protect(sock);}catch(Exception ignored){}
   sock.setSoTimeout(3000);
   byte[] q=query(id,qtype);
   sock.send(new DatagramPacket(q,q.length,addr,port));
   byte[] buf=new byte[4096];
   DatagramPacket packet=new DatagramPacket(buf,buf.length);
   sock.receive(packet);
   long ms=(System.nanoTime()-start)/1000000L;
   String txt=parse(buf,packet.getLength(),id,typeName);
   if(txt.length()>64)txt=txt.substring(0,64)+"…";
   if(txt.isEmpty())return new Result(true,ms,"AKTIF · "+ms+" ms · "+typeName+" NODATA");
   return new Result(true,ms,"AKTIF · "+ms+" ms · "+typeName+": "+txt);
  }catch(Exception e){
   long ms=(System.nanoTime()-start)/1000000L;
   return new Result(false,ms,"GAGAL · "+ms+" ms · "+reason(e));
  }finally{
   if(sock!=null)sock.close();
  }
 }
 private static String reason(Exception e){
  if(e instanceof SocketTimeoutException)return "timeout 3 dtk";
  if(e instanceof UnknownHostException)return "resolver tidak ditemukan";
  String m=e.getMessage();
  if(m==null||m.isEmpty())return "koneksi gagal";
  return m.length()>40?m.substring(0,40):m;
 }
}
