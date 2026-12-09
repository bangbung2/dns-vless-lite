package id.dns.vlesslite;

/** Plain-packet mode for Android VpnService; no TSO/USO or oversized TCP packets. */
final class TunnelConfig {
 static String create(int port,String password,boolean fast){
  if(port<1||port>65535||password==null||!password.matches("[0-9a-f]{40}"))throw new IllegalArgumentException("Invalid local SOCKS setup");
  return "tunnel:\n  mtu: 1280\n  ipv4: 198.18.0.1\n  ipv6: 'fd00:646e:7300::1'\n  offload:\n    tso: false\n    uso: false\n    jumbo: false\nsocks5:\n  address: 127.0.0.1\n  port: "+port+"\n  username: 'dns'\n  password: '"+password+"'\n  udp: 'udp'\nmisc:\n  tcp-buffer-size: "+(fast?1048576:262144)+"\n  max-session-count: 256\n  connect-timeout: 15000\n  tcp-read-write-timeout: 600000\n  udp-read-write-timeout: 120000\n  log-level: error\n";
 }
}
