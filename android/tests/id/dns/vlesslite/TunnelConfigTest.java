package id.dns.vlesslite;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public final class TunnelConfigTest {
 static void check(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  String pw="0000000000000000000000000000000000000000";
  for(boolean fast:new boolean[]{false,true}){
   String c=TunnelConfig.create(12345,pw,fast);
   check(c.contains("  offload:\n    tso: false\n    uso: false\n    jumbo: false\n"));
   check(c.contains("  tcp-buffer-size: "+(fast?65536:16384)+"\n"));
   check(c.contains("  mtu: 1280\n"));check(c.contains("  port: 12345\n"));check(c.contains("  username: 'dns'\n"));
  }
  for(int port:new int[]{0,-1,65536}){try{TunnelConfig.create(port,pw,false);throw new AssertionError();}catch(IllegalArgumentException expected){}}
  for(String p:new String[]{null,"bad\nvalue","'bad'"}){try{TunnelConfig.create(12345,p,false);throw new AssertionError();}catch(IllegalArgumentException expected){}}
  if(args.length==1)Files.write(Paths.get(args[0]),TunnelConfig.create(12345,pw,true).getBytes(StandardCharsets.UTF_8));
  System.out.println("Android plain-packet config, both buffer modes, local credential/port validation: PASS");
 }
}
