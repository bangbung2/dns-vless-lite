package id.dns.vlesslite;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.*;

/** Display-only byte formatting. Counters and transport behavior are unchanged. */
final class ByteUnits {
 private static final BigDecimal BASE=BigDecimal.valueOf(1024);
 private static final String[] UNITS={"B","KB","MB","GB","TB","PB","EB"};
 private static final Pattern TRANSFER=Pattern.compile("(\\bTX/RX:\\s*)([0-9]+) / ([0-9]+) B\\b");
 private static final Pattern TUN=Pattern.compile("(\\bbyte:\\s*)([0-9]+) / ([0-9]+)");
 static String format(long bytes){
  if(bytes<0)return bytes+" B";
  BigDecimal size=BigDecimal.valueOf(bytes);int unit=0;
  while(size.compareTo(BASE)>=0&&unit<UNITS.length-1){size=size.divide(BASE);unit++;}
  BigDecimal rounded=size.setScale(unit==0?0:2,RoundingMode.HALF_UP);
  if(rounded.compareTo(BASE)>=0&&unit<UNITS.length-1){unit++;rounded=size.divide(BASE).setScale(2,RoundingMode.HALF_UP);}
  return rounded.stripTrailingZeros().toPlainString()+" "+UNITS[unit];
 }
 private static String replace(String text,Pattern pattern,boolean tun){
  Matcher matcher=pattern.matcher(text);StringBuffer out=new StringBuffer();
  while(matcher.find()){
   String value=matcher.group();
   try{value=(tun?"data: ":matcher.group(1))+format(Long.parseLong(matcher.group(2)))+" / "+format(Long.parseLong(matcher.group(3)));}catch(NumberFormatException ignored){}
   matcher.appendReplacement(out,Matcher.quoteReplacement(value));
  }
  matcher.appendTail(out);return out.toString();
 }
 static String readable(String text){return replace(replace(text,TRANSFER,false),TUN,true);}
 static String forCopy(String text){
  StringBuilder raw=new StringBuilder();
  for(String line:text.split("\\n"))if(TRANSFER.matcher(line).find()||TUN.matcher(line).find()){if(raw.length()>0)raw.append('\n');raw.append(line);}
  return readable(text)+(raw.length()==0?"":"\n\nData byte mentah (untuk pemeriksaan):\n"+raw);
 }
}
