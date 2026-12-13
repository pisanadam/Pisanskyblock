package org.json;
// Masaüstü köprüsü için küçük JSON okuyucu (Android org.json yerine; yalnızca Bridge’in kullandığı kısım).
import java.util.*;
public class JSONObject {
  final Map<String,Object> m;
  JSONObject(Map<String,Object> m){this.m=m;}
  public JSONObject(String s){ this((Map<String,Object>) new P(s).val()); }
  public JSONObject getJSONObject(String k){ return new JSONObject((Map<String,Object>)m.get(k)); }
  public JSONObject optJSONObject(String k){ Object o=m.get(k); return o instanceof Map? new JSONObject((Map<String,Object>)o):null; }
  public JSONArray getJSONArray(String k){ return new JSONArray((List<Object>)m.get(k)); }
  public String getString(String k){ return String.valueOf(m.get(k)); }
  static class P { final String s; int i; P(String s){this.s=s;}
    void ws(){ while(i<s.length()&&Character.isWhitespace(s.charAt(i))) i++; }
    Object val(){ ws(); char c=s.charAt(i);
      if(c=='{'){ i++; Map<String,Object> m=new LinkedHashMap<>(); ws(); if(s.charAt(i)=='}'){i++;return m;} for(;;){ ws(); String k=(String)val(); ws(); i++; m.put(k,val()); ws(); if(s.charAt(i++)=='}') return m; } }
      if(c=='['){ i++; List<Object> a=new ArrayList<>(); ws(); if(s.charAt(i)==']'){i++;return a;} for(;;){ a.add(val()); ws(); if(s.charAt(i++)==']') return a; } }
      if(c=='"'){ i++; StringBuilder b=new StringBuilder(); for(;;){ char d=s.charAt(i++); if(d=='"') return b.toString(); if(d=='\\'){ char e=s.charAt(i++); if(e=='u'){ b.append((char)Integer.parseInt(s.substring(i,i+4),16)); i+=4;} else b.append(e=='n'?'\n':e=='t'?'\t':e); } else b.append(d);} }
      int st=i; while(i<s.length()&&",}] \n\r\t".indexOf(s.charAt(i))<0) i++; String t=s.substring(st,i); if(t.equals("true"))return true; if(t.equals("false"))return false; if(t.equals("null"))return null; return Double.parseDouble(t); }
  }
}
