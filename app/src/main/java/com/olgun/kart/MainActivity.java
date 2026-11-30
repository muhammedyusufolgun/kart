package com.olgun.kart;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import com.google.android.gms.tasks.Tasks;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
 LinearLayout root,items,library; Button saveButton; EditText renameInput; JSONObject renaming; LanShare lan;
 final Handler ui=new Handler(Looper.getMainLooper()); final ExecutorService pdfWorker=Executors.newSingleThreadExecutor(); boolean importing=false; 
 LinkedHashMap<Integer,String> questions=new LinkedHashMap<>(),answers=new LinkedHashMap<>();
 ArrayList<JSONObject> saved=new ArrayList<>(); int green=Color.rgb(220,252,231),dark=Color.rgb(22,101,52);
 int chosenCount=0; boolean practice=false; String activeName=""; int selectedRecord=-1;
 int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
 GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));d.setStroke(dp(1),Color.rgb(134,239,172));return d;}
 TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(dark);t.setPadding(dp(12),dp(12),dp(12),dp(12));return t;}
 void button(LinearLayout parent,String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->r.run());parent.addView(b);}
 void colored(LinearLayout parent,String label,int color,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(12);b.setTextColor(color==Color.BLACK?Color.WHITE:Color.rgb(31,41,55));b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(1),0,dp(1),0);b.setMaxLines(2);if(Build.VERSION.SDK_INT>=26)b.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);b.setBackground(bg(color));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(54),1);p.setMargins(dp(2),dp(3),dp(2),dp(3));parent.addView(b,p);b.setOnClickListener(v->action.run());}
 void pair(String left,String right,int lc,int rc,Runnable la,Runnable ra){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);root.addView(row);colored(row,left,lc,la);colored(row,right,rc,ra);}
 void heading(LinearLayout parent,String s){TextView t=text(s,21);t.setTypeface(null,Typeface.BOLD);parent.addView(t);}
 @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().setStatusBarColor(Color.rgb(248,250,252));getWindow().setNavigationBarColor(Color.rgb(248,250,252));
 LinearLayout frame=new LinearLayout(this);frame.setOrientation(1);frame.setBackgroundColor(Color.rgb(248,250,252));setContentView(frame);
 if(Build.VERSION.SDK_INT>=35)frame.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});
 LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);header.setPadding(dp(16),dp(6),dp(16),dp(6));header.setBackgroundColor(Color.rgb(248,250,252));frame.addView(header,new LinearLayout.LayoutParams(-1,-2));
 TextView title=text("Kart-Eşleşme",27);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);title.setTextColor(Color.WHITE);title.setBackground(bg(Color.rgb(20,83,45)));title.setOnClickListener(v->resetHome());header.addView(title,new LinearLayout.LayoutParams(-1,-2));
 ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
 root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(root);
 root.addView(text("Soruları ve cevapları ayrı yükleyin. Numaralı sorular aynı numaralı cevaplarla eşleştirilir.",14));
 LinearLayout importRow=new LinearLayout(this);importRow.setOrientation(LinearLayout.HORIZONTAL);importRow.setWeightSum(6f);root.addView(importRow);
 colored(importRow,"Soru\nPDF",Color.rgb(254,202,202),()->pick(301,"application/pdf"));
 colored(importRow,"Cevap\nPDF",Color.rgb(254,202,202),()->pick(302,"application/pdf"));
 colored(importRow,"Soru\nTXT",Color.rgb(254,240,138),()->pick(101,"text/plain"));
 colored(importRow,"Cevap\nTXT",Color.rgb(254,240,138),()->pick(102,"text/plain"));
 colored(importRow,"Soru\nResim",green,()->pick(201,"image/*"));
 colored(importRow,"Cevap\nResim",green,()->pick(202,"image/*"));
 renameInput=new EditText(this);renameInput.setSingleLine(true);renameInput.setHint("Kayıt adı");renameInput.setVisibility(View.GONE);root.addView(renameInput);
 LinearLayout saveRow=new LinearLayout(this);saveRow.setOrientation(LinearLayout.HORIZONTAL);root.addView(saveRow);colored(saveRow,"Eşleşmeyi İsimle Kaydet",Color.BLACK,this::savePrompt);saveButton=(Button)saveRow.getChildAt(0);
 heading(root,"Kayıtlı Eşleşmeler");library=new LinearLayout(this);library.setOrientation(1);root.addView(library);
 heading(root,"Kartlarla Tekrar");
 LinearLayout startRow=new LinearLayout(this);root.addView(startRow);
 colored(startRow,"Kart Sayısı Seç ve Başlat",Color.rgb(147,197,253),this::choosePractice);
 items=new LinearLayout(this);items.setOrientation(1);root.addView(items);
 TextView footer=text("Muhammed Yusuf OLGUN",13);footer.setTextColor(Color.DKGRAY);footer.setGravity(Gravity.CENTER);footer.setPadding(dp(8),dp(10),dp(8),dp(8));frame.addView(footer);
 load();showLibrary();render();lan=new LanShare(this);
 }
 void resetHome(){cancelRename();practice=false;chosenCount=0;questions.clear();answers.clear();activeName="";selectedRecord=-1;render();showLibrary();Toast.makeText(this,"Başlangıç ekranına dönüldü",Toast.LENGTH_SHORT).show();}
 void pick(int code,String type){if(importing){toast("Dosya okunuyor");return;}cancelRename();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType(type);i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,code);}
 LinkedHashMap<Integer,String> parse(String raw){
 LinkedHashMap<Integer,String> map=new LinkedHashMap<>();int current=-1,auto=1;
 Pattern p=Pattern.compile("^\\s*(?:(?:Soru|Cevap|Question|Answer)\\s*)?(\\d{1,4})\\s*[.)\\-:]\\s*(.*)$",Pattern.CASE_INSENSITIVE);
 for(String line:raw.split("\\r?\\n")){line=line.trim();if(line.isEmpty())continue;Matcher m=p.matcher(line);
 if(m.matches()){current=Integer.parseInt(m.group(1));map.put(current,m.group(2).trim());auto=Math.max(auto,current+1);}
 else if(current!=-1)map.put(current,map.get(current)+" "+line);
 else{while(map.containsKey(auto))auto++;map.put(auto++,line);}
 }return map;
 }
 JSONObject mapJson(LinkedHashMap<Integer,String> map)throws JSONException{JSONObject o=new JSONObject();for(Map.Entry<Integer,String> e:map.entrySet())o.put(String.valueOf(e.getKey()),e.getValue());return o;}
 void fromJson(JSONObject o,LinkedHashMap<Integer,String> map){map.clear();if(o==null)return;ArrayList<Integer> keys=new ArrayList<>();Iterator<String> it=o.keys();while(it.hasNext())try{keys.add(Integer.parseInt(it.next()));}catch(Exception ignored){}Collections.sort(keys);for(int n:keys)map.put(n,o.optString(String.valueOf(n)));}
 void persist(){JSONArray a=new JSONArray();for(JSONObject o:saved)a.put(o);getSharedPreferences("kart",0).edit().putString("saved",a.toString()).apply();}
 void load(){try{JSONArray a=new JSONArray(getSharedPreferences("kart",0).getString("saved","[]"));for(int i=0;i<a.length();i++)saved.add(a.getJSONObject(i));}catch(Exception ignored){}}
 void ingest(String raw,boolean isQuestion){LinkedHashMap<Integer,String> m=parse(raw);if(m.isEmpty()){Toast.makeText(this,"Okunabilir içerik bulunamadı",Toast.LENGTH_LONG).show();return;}
 if(isQuestion){questions.clear();questions.putAll(m);}else{answers.clear();answers.putAll(m);}practice=false;render();
 Toast.makeText(this,m.size()+" kayıt okundu",Toast.LENGTH_SHORT).show();}
 @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(res!=RESULT_OK||data==null||data.getData()==null)return;
 Uri uri=data.getData();boolean isQuestion=req==101||req==201||req==301;
 if(req==301||req==302){readPdf(uri,isQuestion);return;}
 if(req==201||req==202){try{
 InputImage img=InputImage.fromFilePath(this,uri);
 com.google.mlkit.vision.text.TextRecognizer rec=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
 rec.process(img).addOnSuccessListener(result->{ingest(result.getText(),isQuestion);rec.close();})
 .addOnFailureListener(e->{Toast.makeText(this,"Görsel okunamadı: "+e.getMessage(),Toast.LENGTH_LONG).show();rec.close();});
 }catch(Exception e){Toast.makeText(this,"Görsel açılamadı",Toast.LENGTH_LONG).show();}return;}
 try(BufferedReader br=new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(uri),StandardCharsets.UTF_8))){
 StringBuilder sb=new StringBuilder();String line;while((line=br.readLine())!=null)sb.append(line).append("\n");ingest(sb.toString(),isQuestion);
 }catch(Exception e){Toast.makeText(this,"Dosya okunamadı",Toast.LENGTH_LONG).show();}
 }
 void savePrompt(){if(renaming!=null){finishRename();return;}if(importing){toast("Dosya okunuyor");return;}if(questions.isEmpty()){Toast.makeText(this,"Önce soruları yükleyin",Toast.LENGTH_SHORT).show();return;}
 EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Örnek: Tarih 1. Ünite");
 new AlertDialog.Builder(this).setTitle("Eşleşmeye isim ver").setView(input).setNegativeButton("İptal",null)
 .setPositiveButton("Kaydet",(d,w)->{String name=input.getText().toString().trim();if(name.isEmpty()||name.length()>200){Toast.makeText(this,"İsim boş olamaz",Toast.LENGTH_SHORT).show();return;}
 try{JSONObject record=new JSONObject();record.put("name",name);record.put("questions",mapJson(questions));record.put("answers",mapJson(answers));record.put("created",System.currentTimeMillis());saved.add(record);activeName=name;selectedRecord=saved.size()-1;persist();showLibrary();}catch(Exception ignored){}}).show();
 }
 void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
 void cancelRename(){renaming=null;renameInput.setVisibility(View.GONE);saveButton.setBackground(bg(Color.BLACK));saveButton.setTextColor(Color.WHITE);}
 void beginRename(JSONObject record){renaming=record;selectedRecord=saved.indexOf(record);renameInput.setText(record.optString("name"));renameInput.setVisibility(View.VISIBLE);saveButton.setBackground(bg(Color.LTGRAY));saveButton.setTextColor(Color.DKGRAY);showLibrary();renameInput.requestFocus();renameInput.selectAll();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(renameInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}
 void finishRename(){String name=renameInput.getText().toString().trim();if(name.isEmpty()||name.length()>200){toast("1–200 karakterlik bir isim girin");return;}JSONObject record=renaming;if(!saved.contains(record)){cancelRename();return;}String old=record.optString("name");try{record.put("name",name);if(!persistChecked()){record.put("name",old);toast("Kayıt yazılamadı");return;}if(old.equals(activeName))activeName=name;((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(renameInput.getWindowToken(),0);cancelRename();showLibrary();render();}catch(JSONException e){toast("İsim değiştirilemedi");}}
 boolean persistChecked(){JSONArray a=new JSONArray();for(JSONObject o:saved)a.put(o);return getSharedPreferences("kart",0).edit().putString("saved",a.toString()).commit();}
 boolean receiveRecord(JSONObject record){try{String name=record.getString("name").trim();JSONObject q=record.getJSONObject("questions"),a=record.getJSONObject("answers");if(name.isEmpty()||name.length()>200||q.length()==0||q.length()>10000||a.length()>10000)return false;for(JSONObject map:new JSONObject[]{q,a}){Iterator<String> keys=map.keys();while(keys.hasNext()){String k=keys.next();if(!k.matches("[0-9]{1,9}")||!(map.get(k) instanceof String))return false;}}JSONObject clean=new JSONObject();clean.put("name",name);clean.put("questions",q);clean.put("answers",a);clean.put("created",System.currentTimeMillis());saved.add(clean);if(!persistChecked()){saved.remove(clean);return false;}if(renaming==null)selectedRecord=saved.size()-1;showLibrary();toast(name+" kaydedildi");return true;}catch(Exception e){return false;}}
 void readPdf(Uri uri,boolean question){if(importing)return;importing=true;toast("PDF okunuyor");pdfWorker.execute(()->{StringBuilder all=new StringBuilder();try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");PdfRenderer renderer=new PdfRenderer(fd);com.google.mlkit.vision.text.TextRecognizer rec=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)){for(int i=0;i<renderer.getPageCount();i++){if(Thread.currentThread().isInterrupted())return;try(PdfRenderer.Page page=renderer.openPage(i)){StringBuilder pageText=new StringBuilder();if(Build.VERSION.SDK_INT>=35){try{for(android.graphics.pdf.content.PdfPageTextContent t:page.getTextContents())pageText.append(t.getText()).append("\n");}catch(RuntimeException ignored){}}if(pageText.toString().trim().isEmpty()){float scale=Math.min(3f,2200f/Math.max(page.getWidth(),page.getHeight()));Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);try{bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);pageText.append(Tasks.await(rec.process(InputImage.fromBitmap(bitmap,0)),60,TimeUnit.SECONDS).getText());}finally{bitmap.recycle();}}all.append(pageText).append("\n");if(all.length()>4_000_000)throw new IOException("PDF çok büyük");}}ui.post(()->{importing=false;if(!isDestroyed())ingest(all.toString(),question);});}catch(Exception e){ui.post(()->{importing=false;if(!isDestroyed())toast("PDF okunamadı: "+e.getMessage());});}});}
 @Override protected void onStart(){super.onStart();if(lan!=null)lan.start();}
 @Override protected void onStop(){if(lan!=null)lan.stop();super.onStop();}
 @Override protected void onDestroy(){pdfWorker.shutdownNow();super.onDestroy();}
 void showLibrary(){
 library.removeAllViews();
 if(saved.isEmpty()){selectedRecord=-1;library.addView(text("Henüz kayıtlı eşleşme yok.",14));return;}
 if(selectedRecord>=saved.size())selectedRecord=-1;
 RadioGroup group=new RadioGroup(this);group.setOrientation(LinearLayout.VERTICAL);library.addView(group);
 for(int i=0;i<saved.size();i++){
  JSONObject o=saved.get(i);String name=o.optString("name","İsimsiz");
  JSONObject q=o.optJSONObject("questions");int count=q==null?0:q.length();
  RadioButton item=new RadioButton(this);item.setId(20000+i);
  item.setText(name+" ("+count+" kart)");item.setTextSize(17);item.setTextColor(dark);
  item.setPadding(dp(10),dp(10),dp(10),dp(10));item.setBackground(bg(Color.WHITE));
  RadioGroup.LayoutParams lp=new RadioGroup.LayoutParams(-1,-2);lp.setMargins(0,dp(3),0,dp(3));group.addView(item,lp);
  if(i==selectedRecord)item.setChecked(true);
  final JSONObject record=o; final float[] down=new float[2]; final boolean[] fired={false}; final Runnable hold=()->{fired[0]=true;beginRename(record);};
  item.setOnTouchListener((v,event)->{switch(event.getActionMasked()){case MotionEvent.ACTION_DOWN:fired[0]=false;down[0]=event.getX();down[1]=event.getY();ui.postDelayed(hold,3000);break;case MotionEvent.ACTION_MOVE:if(Math.abs(event.getX()-down[0])>dp(12)||Math.abs(event.getY()-down[1])>dp(12))ui.removeCallbacks(hold);break;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:ui.removeCallbacks(hold);break;}return fired[0];});
 }
 group.setOnCheckedChangeListener((g,id)->{selectedRecord=id-20000;if(renaming!=null&&saved.indexOf(renaming)!=selectedRecord)cancelRename();});
 LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);library.addView(actions);
 colored(actions,"Seç ve Kullan",green,()->{
  if(selectedRecord<0||selectedRecord>=saved.size()){Toast.makeText(this,"Önce listeden bir eşleşme seçin",Toast.LENGTH_SHORT).show();return;}
  cancelRename();JSONObject o=saved.get(selectedRecord);String name=o.optString("name","İsimsiz");
  fromJson(o.optJSONObject("questions"),questions);fromJson(o.optJSONObject("answers"),answers);
  activeName=name;practice=false;render();Toast.makeText(this,name+" açıldı",Toast.LENGTH_SHORT).show();
 });
 colored(actions,"Gönder",Color.rgb(186,230,253),()->{if(selectedRecord<0||selectedRecord>=saved.size()){toast("Önce bir eşleşme seçin");return;}lan.send(saved.get(selectedRecord));});
 colored(actions,"Kaydı Sil",Color.rgb(254,202,202),()->{
  if(selectedRecord<0||selectedRecord>=saved.size()){Toast.makeText(this,"Önce silinecek kaydı seçin",Toast.LENGTH_SHORT).show();return;}
  confirmDelete(selectedRecord,saved.get(selectedRecord).optString("name","İsimsiz"));
 });
}
 void confirmDelete(int index,String name){
 new AlertDialog.Builder(this).setTitle("Silme onayı 1/2").setMessage(name+" kaydını silmek istiyor musunuz?")
 .setNegativeButton("Vazgeç",null).setPositiveButton("Devam", (d,w)->
 new AlertDialog.Builder(this).setTitle("Silme onayı 2/2").setMessage("Bu işlem geri alınamaz. '"+name+"' kalıcı silinsin mi?")
 .setNegativeButton("Hayır",null).setPositiveButton("Evet, sil",(d2,w2)->{if(index>=0&&index<saved.size()){if(saved.get(index)==renaming)cancelRename();saved.remove(index);selectedRecord=-1;persist();showLibrary();}}).show()).show();
 }
 void choosePractice(){if(questions.isEmpty()){Toast.makeText(this,"Önce soru yükleyin veya kayıt seçin",Toast.LENGTH_SHORT).show();return;}
 NumberPicker picker=new NumberPicker(this);picker.setMinValue(1);picker.setMaxValue(questions.size());picker.setValue(questions.size());
 new AlertDialog.Builder(this).setTitle("Tekrar edilecek kart sayısı").setView(picker).setNegativeButton("İptal",null)
 .setPositiveButton("Başlat",(d,w)->{chosenCount=picker.getValue();practice=true;render();}).show();
 }
 void render(){items.removeAllViews();if(questions.isEmpty()){items.addView(text("Henüz soru yüklenmedi.",16));return;}
 if(!activeName.isEmpty())items.addView(text("Seçili kayıt: "+activeName,15));
 int shown=0;for(Map.Entry<Integer,String> e:questions.entrySet()){if(practice&&shown>=chosenCount)break;shown++;int n=e.getKey();
 LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setGravity(Gravity.CENTER);card.setPadding(dp(12),dp(12),dp(12),dp(12));card.setMinimumHeight(getResources().getDisplayMetrics().widthPixels-dp(40));card.setBackground(bg(green));
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(8),0,dp(12));items.addView(card,lp);
 TextView q=text(n+". "+e.getValue(),20);q.setTypeface(null,Typeface.BOLD);q.setGravity(Gravity.CENTER);card.addView(q);
 String a=answers.get(n);TextView answer=text(a==null||a.isEmpty()?"Bu numaraya ait cevap bulunamadı":a,18);answer.setGravity(Gravity.CENTER);answer.setBackground(bg(Color.WHITE));answer.setVisibility(View.GONE);card.addView(answer);
 card.setOnClickListener(v->answer.setVisibility(answer.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
 }}
}