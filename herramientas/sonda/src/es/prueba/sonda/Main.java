package es.prueba.sonda;
import android.app.Activity; import android.database.Cursor; import android.net.Uri; import android.os.Bundle; import android.util.Log; import android.widget.TextView;
import java.util.*;
/** Solo cuenta filas por app. No guarda ni muestra titulos, y no tiene permiso de internet. */
public class Main extends Activity {
  static final String T="SONDA"; StringBuilder out=new StringBuilder();
  void p(String s){ Log.i(T,s); out.append(s).append('\n'); }
  static String scheme(String u){ return u==null?"sin":Uri.parse(u).getScheme(); }
  static void inc(Map<String,Integer> m,String k){ Integer n=m.get(k); m.put(k,n==null?1:n+1); }
  @Override protected void onCreate(Bundle b){ super.onCreate(b);
    p("INICIO permiso="+(checkSelfPermission("android.permission.READ_TV_LISTINGS")==0));
    final long now=System.currentTimeMillis();
    try(Cursor c=getContentResolver().query(Uri.parse("content://android.media.tv/watch_next_program"),
      new String[]{"package_name","watch_next_type","last_engagement_time_utc_millis","poster_art_uri","intent_uri","last_playback_position_millis"},null,null,null)){
      Map<String,Integer> m=new TreeMap<>();
      while(c.moveToNext()){ long d=(now-c.getLong(2))/86400000L;
        inc(m,c.getString(0)+" tipo="+c.getInt(1)+" "+(d<=1?"<=1dia":d<=60?"<=60dias":">60dias")+" imagen="+scheme(c.getString(3))+" enlace="+(c.getString(4)!=null)+" posicion="+(c.getLong(5)>0)); }
      p("SEGUIR_VIENDO total="+c.getCount()); for(Map.Entry<String,Integer> e:m.entrySet()) p("  "+e.getKey()+" -> "+e.getValue());
    }catch(Exception e){ p("SEGUIR_VIENDO error "+e); }
    Map<Long,String> ch=new TreeMap<>();
    try(Cursor c=getContentResolver().query(Uri.parse("content://android.media.tv/channel"),
      new String[]{"_id","package_name","display_name","type","browsable"},null,null,null)){
      while(c.moveToNext()) if("TYPE_PREVIEW".equals(c.getString(3))) ch.put(c.getLong(0),c.getString(1)+" | "+c.getString(2)+" | activo="+c.getInt(4));
    }catch(Exception e){ p("CANALES error "+e); }
    Map<Long,Integer> n=new HashMap<>(); Map<String,Integer> im=new TreeMap<>(); int tot=0;
    try(Cursor c=getContentResolver().query(Uri.parse("content://android.media.tv/preview_program"),
      new String[]{"channel_id","package_name","poster_art_uri"},null,null,null)){
      while(c.moveToNext()){ tot++; long id=c.getLong(0); Integer k=n.get(id); n.put(id,k==null?1:k+1); inc(im,c.getString(1)+" imagen="+scheme(c.getString(2))); }
    }catch(Exception e){ p("PROGRAMAS error "+e); }
    p("CANALES total="+ch.size()+" programas="+tot);
    for(Map.Entry<Long,String> e:ch.entrySet()) p("  "+e.getValue()+" -> "+(n.get(e.getKey())==null?0:n.get(e.getKey())));
    for(Map.Entry<String,Integer> e:im.entrySet()) p("  "+e.getKey()+" -> "+e.getValue());
    p("FIN"); TextView v=new TextView(this); v.setText(out); v.setTextSize(14); v.setPadding(60,40,60,40); setContentView(v);
  }
}
