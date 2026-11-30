package com.olgun.kart;
import java.util.*;
import java.util.regex.*;
final class CardParser {
 private static final Pattern NUMBER=Pattern.compile("^\\s*(?:(?:Soru|Cevap|Question|Answer)\\s*)?(\\d{1,9})\\s*[.)\\-:]\\s*(.*)$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 static LinkedHashMap<Integer,String> parse(String raw){
  LinkedHashMap<Integer,String> result=new LinkedHashMap<>(); if(raw==null)return result;
  String[] lines=raw.replace("\uFEFF","").split("\\r\\n|\\n|\\r");boolean numbered=false;
  for(String line:lines)if(NUMBER.matcher(line.trim()).matches()){numbered=true;break;}
  int current=-1,auto=1;StringBuilder value=null;
  for(String line:lines){line=line.trim();if(line.isEmpty())continue;
   if(!numbered){result.put(auto++,line);continue;}
   Matcher m=NUMBER.matcher(line);
   if(m.matches()){if(value!=null)result.put(current,value.toString().trim());current=Integer.parseInt(m.group(1));value=new StringBuilder(m.group(2).trim());}
   else if(value!=null){if(value.length()>0)value.append(' ');value.append(line);}
  }
  if(value!=null)result.put(current,value.toString().trim());
  result.values().removeIf(String::isEmpty);return result;
 }
}
