package com.ytpulse.testchecklist;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

public class MainActivity extends Activity {
    private static final int CREATE_FILE = 41;
    private final LinkedHashMap<String, List<String>> sections = new LinkedHashMap<>();
    private final HashMap<String, Integer> states = new HashMap<>();
    private final HashMap<String, String> failures = new HashMap<>();
    private LinearLayout list, root;
    private TextView progress;
    private EditText search;
    private static final String[] STATE_NAMES = {"Nincs tesztelve", "Működik", "Hibás", "Nem találom / nem elérhető"};
    private static final int BG = Color.rgb(17,20,27), PANEL = Color.rgb(29,34,44), TEXT = Color.rgb(238,241,247), MUTED = Color.rgb(160,170,185), ACCENT = Color.rgb(74,190,170);

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        loadTests(); loadSaved(); buildUi();
    }

    private void loadTests() {
        add("Alapfunkciók", "Alkalmazás elindul", "Bejelentkezés", "Kezdőlap betöltése", "Keresés és találatok", "Videó lejátszása", "Feliratok be- és kikapcsolása", "Videóminőség módosítása", "Lejátszási sebesség módosítása", "Teljes képernyő", "Kép a képben (PiP)", "Háttérlejátszás", "Lejátszás kikapcsolt képernyővel", "Lejátszási lista", "Következő / előző videó", "Előzmények", "Feliratkozások", "Kedvelés / nemtetszés", "Kommentelés", "Megosztás", "Shorts", "Élő közvetítés", "Folyamatos lejátszás");
        add("RVX funkciók", "Dupla koppintásos tekerés", "Tekerési időtartam beállítása", "Hangerőgesztus", "Fényerőgesztus", "Automatikus teljes képernyő", "Alapértelmezett videóminőség", "Alapértelmezett lejátszási sebesség", "Ambient mód", "Lejátszó kezelőfelület elrejtése", "Reklámblokkolás", "SponsorBlock – szponzor", "SponsorBlock – intro / outro", "SponsorBlock – emlékeztető", "Sötét téma", "Kezelőfelület testreszabása", "Shorts kezelőfelület", "Fejléc / eszköztár", "Beállítások szűrése", "DPI / méretezés", "Megosztási menü", "Return YouTube Dislike", "Egyéni bélyegképek", "URL átirányítások", "Háttérlejátszás-korlátozások", "Stream kompatibilitás / spoofing", "Megnézendő videók", "Felhasználónevek és kommentek");
        add("YT PULSE saját funkciók", "PULSE gomb helye és ikonja", "Equalizer ablak megnyílik", "Android Audio – 10 sávos EQ", "Android SUB BASS csúszka", "EQ váltás finom átmenete", "Beállítások mentése", "Native DSP kapcsoló", "Külön Native EQ profil", "Native SUB BASS", "Native DSP hangminőség", "Basszus torzítás nélkül", "Dobok nem nyomják el a hangszereket", "Nincs pumping / hangerő-ingadozás", "Közép és ének tiszta marad", "Magas hangok tiszták maradnak", "Android / Native motorváltás", "Motorbeállítások külön mentődnek");
        add("Háttér és eszközök", "Lejátszás lezárt képernyőn", "Értesítési vezérlők", "Értesítés következő / előző gomb", "Bluetooth vezérlés", "Hívás megszakítja / folytatja a zenét", "Más alkalmazás hangja mellett", "Képernyőzár után stabil");
        add("Tartóssági tesztek", "30 perces lejátszás", "2 órás lejátszás", "8 órás lejátszás", "Alkalmazás újraindítása után megmaradnak a beállítások", "Telefon újraindítása után megmaradnak a beállítások", "Internetkapcsolat megszakadása és visszaállása", "EQ ismételt kapcsolgatása", "Motorok ismételt váltása");
    }
    private void add(String title, String... items) { sections.put(title, Arrays.asList(items)); }
    private String key(String section, String item) { return section + "||" + item; }
    private void loadSaved() {
        android.content.SharedPreferences p = getSharedPreferences("checklist", 0);
        for (String s: sections.keySet()) for (String i: sections.get(s)) {
            String k=key(s,i); states.put(k,p.getInt(k,0)); String f=p.getString(k+"_failure", ""); if(!f.isEmpty()) failures.put(k,f);
        }
    }
    private void save(String k) {
        android.content.SharedPreferences.Editor e=getSharedPreferences("checklist",0).edit().putInt(k,states.get(k));
        if(failures.containsKey(k)) e.putString(k+"_failure",failures.get(k)); else e.remove(k+"_failure");
        e.apply();
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); if(bold)t.setTypeface(null,Typeface.BOLD); t.setPadding(0,0,0,0); return t;
    }
    private void buildUi() {
        root=new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(BG); root.setPadding(dp(16),dp(14),dp(16),dp(12));
        setContentView(root);
        TextView title=text("YT PULSE  •  TESZTLISTA",21,TEXT,true); root.addView(title);
        TextView sub=text("Jelöld az eredményt. A jelentés csak kézi lezáráskor készül el.",12,MUTED,false); sub.setPadding(0,dp(5),0,dp(12)); root.addView(sub);
        progress=text("",13,ACCENT,true); root.addView(progress);
        search=new EditText(this); search.setSingleLine(true); search.setTextColor(TEXT); search.setHintTextColor(MUTED); search.setHint("Keresés a tesztpontok között…"); search.setTextSize(14); search.setPadding(dp(12),0,dp(12),0); search.setBackgroundColor(PANEL);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(46)); sp.setMargins(0,dp(12),0,dp(10)); root.addView(search,sp);
        ScrollView scroll=new ScrollView(this); list=new LinearLayout(this); list.setOrientation(1); scroll.addView(list); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button finish=new Button(this); finish.setText("TESZT BEFEJEZÉSE – ÖSSZEGZÉS KÉSZÍTÉSE"); finish.setTextSize(12); finish.setTextColor(Color.WHITE); finish.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(28,135,120)));
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,dp(52)); fp.setMargins(0,dp(10),0,0); root.addView(finish,fp);
        finish.setOnClickListener(v->finishTest());
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){render(s.toString());} public void afterTextChanged(Editable e){}});
        render("");
    }
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
    private void render(String filter) {
        list.removeAllViews(); String q=filter.toLowerCase(Locale.ROOT).trim();
        for(String section:sections.keySet()) {
            ArrayList<String> visible=new ArrayList<>(); for(String item:sections.get(section)) if(q.isEmpty()||item.toLowerCase(Locale.ROOT).contains(q)||section.toLowerCase(Locale.ROOT).contains(q)) visible.add(item);
            if(visible.isEmpty()) continue;
            TextView heading=text(section,16,ACCENT,true); heading.setPadding(0,dp(14),0,dp(7)); list.addView(heading);
            for(String item:visible) {
                String k=key(section,item); LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(10),dp(9),dp(8),dp(9)); row.setBackgroundColor(PANEL);
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2); rp.setMargins(0,0,0,dp(5)); list.addView(row,rp);
                TextView label=text(item,13,TEXT,false); row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                Button status=new Button(this); status.setAllCaps(false); status.setTextSize(10); status.setMinWidth(dp(104)); status.setText(statusText(states.get(k))); status.setTextColor(stateColor(states.get(k))); status.setPadding(dp(4),0,dp(4),0); row.addView(status);
                status.setOnClickListener(v->chooseState(k));
                if(states.get(k)==2 && failures.containsKey(k)){ TextView note=text("i",12,MUTED,true); note.setPadding(dp(8),0,dp(4),0); row.addView(note); note.setOnClickListener(v->editFailure(k)); }
            }
        }
        updateProgress();
    }
    private String statusText(int s){return s==0?"□ Nincs tesztelve":s==1?"✓ Működik":s==2?"✕ Hibás":"○ Nem találom";}
    private int stateColor(int s){return s==1?Color.rgb(92,220,160):s==2?Color.rgb(255,105,105):s==3?MUTED:TEXT;}
    private void chooseState(String k) {
        new AlertDialog.Builder(this).setTitle("Teszt eredménye").setItems(STATE_NAMES,(d,which)->{
            if(which==2){editFailure(k);return;}
            states.put(k,which); failures.remove(k); save(k); render(search.getText().toString());
        }).show();
    }
    private void editFailure(String k) {
        EditText input=new EditText(this); input.setText(failures.getOrDefault(k,"")); input.setHint("Írd le, mi nem működik…"); input.setMinLines(3); input.setGravity(Gravity.TOP);
        new AlertDialog.Builder(this).setTitle("Hiba leírása").setMessage("A hibás tesztpont mellé kerüljön egy rövid leírás.").setView(input)
            .setNegativeButton("Mégse",null).setNeutralButton("Javítás / újra tesztelem",(d,w)->{states.put(k,0);failures.remove(k);save(k);render(search.getText().toString());})
            .setPositiveButton("Mentés",(d,w)->{String value=input.getText().toString().trim();if(value.isEmpty()){new AlertDialog.Builder(this).setMessage("Hibás jelöléshez kérlek írj rövid hiba leírást.").setPositiveButton("OK",null).show();return;}states.put(k,2);failures.put(k,value);save(k);render(search.getText().toString());}).show();
    }
    private void updateProgress() {
        int total=0,done=0,ok=0,bad=0,na=0;
        for(String s:sections.keySet())for(String i:sections.get(s)){total++;int v=states.get(key(s,i));if(v!=0)done++;if(v==1)ok++;if(v==2)bad++;if(v==3)na++;}
        progress.setText("Készültség: "+done+" / "+total+"  ("+(total==0?0:done*100/total)+"%)   ✓ "+ok+"   ✕ "+bad+"   ○ "+na);
    }
    private void finishTest() {
        int pending=0; for(String s:sections.keySet())for(String i:sections.get(s))if(states.get(key(s,i))==0)pending++;
        String msg=pending==0?"Minden tesztpont meg lett jelölve. Elkészíthető a jelentés.":"Még "+pending+" tesztpont nincs megjelölve. Ettől függetlenül elkészítheted az összegzést.";
        new AlertDialog.Builder(this).setTitle("Teszt lezárása").setMessage(msg+"\n\nCsak most készül exportálható jelentés.")
            .setNegativeButton("Vissza",null).setPositiveButton("Összegzés készítése",(d,w)->createReport()).show();
    }
    private void createReport() {
        try {
            JSONObject report=new JSONObject(); report.put("app","YT PULSE Test Checklist"); report.put("version","1.0-alpha"); report.put("created_at",new Date().toString());
            JSONArray groups=new JSONArray(); int total=0,done=0;
            for(String s:sections.keySet()) { JSONObject group=new JSONObject();group.put("category",s);JSONArray items=new JSONArray();
                for(String i:sections.get(s)){String k=key(s,i);int st=states.get(k);total++;if(st!=0)done++;JSONObject x=new JSONObject();x.put("test",i);x.put("status",STATE_NAMES[st]);if(st==2)x.put("failure",failures.getOrDefault(k,""));items.put(x);}
                group.put("items",items);groups.put(group);
            }
            report.put("sections",groups);report.put("completed",done);report.put("total",total);report.put("progress_percent",total==0?0:done*100/total);
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");intent.putExtra(Intent.EXTRA_TITLE,"YT-PULSE-tesztjelentes.json");startActivityForResult(intent,CREATE_FILE); pendingReport=report.toString(2);
        } catch(Exception e){toast("Nem sikerült elkészíteni a jelentést: "+e.getMessage());}
    }
    private String pendingReport;
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(requestCode==CREATE_FILE&&resultCode==RESULT_OK&&data!=null&&pendingReport!=null){try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){out.write(pendingReport.getBytes("UTF-8"));toast("A tesztjelentés elmentve. Feltöltheted ide a beszélgetésbe.");}catch(Exception e){toast("Mentési hiba: "+e.getMessage());}}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
