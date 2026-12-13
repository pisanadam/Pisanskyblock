package org.json;
import java.util.*;
public class JSONArray { final List<Object> a; JSONArray(List<Object> a){this.a=a;} public int length(){return a.size();} public JSONObject getJSONObject(int i){ return new JSONObject((Map<String,Object>)a.get(i)); } }
