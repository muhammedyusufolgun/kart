package com.olgun.kart;

import android.app.*;
import android.speech.tts.TextToSpeech;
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
 TextToSpeech speech; boolean speechReady=false; Runnable cardHold;
 LinearLayout root,items,library; Button saveButton; EditText renameInput; JSONObject renaming, activeRecord; LanShare lan; Runnable pendingHold;
 final Handler ui=new Handler(Looper.getMainLooper()); final ExecutorService pdfWorker=Executors.newSingleThreadExecutor(); boolean importing=false; 
 LinkedHashMap<Integer,String> questions=new LinkedHashMap<>(),answers=new LinkedHashMap<>();
 ArrayList<JSONObject> saved=new ArrayList<>(); int green=Color.rgb(220,252,231),dark=Color.rgb(22,101,52);
 int chosenCount=0; boolean practice=false; boolean reversedCards=false; int cardMode=1; Button[] modeButtons=new Button[3]; String activeName=""; int selectedRecord=-1;
 int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
 GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));d.setStroke(dp(1),Color.rgb(134,239,172));return d;}
 TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(dark);t.setPadding(dp(12),dp(12),dp(12),dp(12));return t;}
 void button(LinearLayout parent,String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->r.run());parent.addView(b);}
 void colored(LinearLayout parent,String label,int color,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(12);b.setTextColor(color==Color.BLACK?Color.WHITE:Color.rgb(31,41,55));b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(1),0,dp(1),0);b.setMaxLines(2);b.setGravity(Gravity.CENTER);b.setBreakStrategy(0);b.setHyphenationFrequency(0);if(Build.VERSION.SDK_INT>=26)b.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);b.setBackground(bg(color));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(54),1);p.setMargins(dp(2),dp(3),dp(2),dp(3));parent.addView(b,p);b.setOnClickListener(v->action.run());}
 void pair(String left,String right,int lc,int rc,Runnable la,Runnable ra){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);root.addView(row);colored(row,left,lc,la);colored(row,right,rc,ra);}
 void heading(LinearLayout parent,String s){TextView t=text(s,21);t.setTypeface(null,Typeface.BOLD);parent.addView(t);}
 @Override public void onCreate(Bundle state){super.onCreate(state);speech=new TextToSpeech(this,status->{if(status==TextToSpeech.SUCCESS&&speech!=null){int lang=speech.setLanguage(Locale.US);speechReady=lang>=TextToSpeech.LANG_AVAILABLE;}});getWindow().setStatusBarColor(Color.rgb(248,250,252));getWindow().setNavigationBarColor(Color.rgb(248,250,252));
 LinearLayout frame=new LinearLayout(this);frame.setOrientation(1);frame.setBackgroundColor(Color.rgb(248,250,252));setContentView(frame);
 if(Build.VERSION.SDK_INT>=35)frame.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});
 LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);header.setPadding(dp(16),dp(6),dp(16),dp(6));GradientDrawable headerBorder=new GradientDrawable();headerBorder.setColor(Color.rgb(248,250,252));headerBorder.setStroke(dp(1),Color.BLACK);headerBorder.setCornerRadius(dp(6));header.setBackground(headerBorder);LinearLayout.LayoutParams headerLp=new LinearLayout.LayoutParams(-1,-2);headerLp.setMargins(dp(8),0,dp(8),0);frame.addView(header,headerLp);
 TextView title=text("Kart-Eşleşme",27);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);title.setTextColor(Color.WHITE);title.setBackground(bg(Color.BLACK));title.setOnClickListener(v->resetHome());header.addView(title,new LinearLayout.LayoutParams(-1,-2));
 ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
 root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(8),dp(8),dp(8),dp(8));scroll.addView(root);
 LinearLayout importPanel=sectionPanel();
 TextView importNote=text("Soruları ve cevapları ayrı yükleyin.",14);importNote.setGravity(Gravity.CENTER);importNote.setPadding(dp(12),0,dp(12),dp(5));importNote.setIncludeFontPadding(false);importNote.setTextColor(Color.BLACK);importNote.setTypeface(null,Typeface.BOLD);importPanel.addView(importNote,new LinearLayout.LayoutParams(-1,-2));
 LinearLayout importRow=new LinearLayout(this);importRow.setOrientation(LinearLayout.HORIZONTAL);importRow.setWeightSum(6f);importPanel.addView(importRow,new LinearLayout.LayoutParams(-1,-2));
 colored(importRow,"Soru\nPDF",Color.rgb(254,202,202),()->pick(301,"application/pdf"));
 colored(importRow,"Cevap\nPDF",Color.rgb(254,202,202),()->pick(302,"application/pdf"));
 colored(importRow,"Soru\nTXT",Color.rgb(254,240,138),()->pick(101,"text/plain"));
 colored(importRow,"Cevap\nTXT",Color.rgb(254,240,138),()->pick(102,"text/plain"));
 colored(importRow,"Soru\nResim",green,()->pick(201,"image/*"));
 colored(importRow,"Cevap\nResim",green,()->pick(202,"image/*"));
 renameInput=new EditText(this);renameInput.setSingleLine(true);renameInput.setHint("Kayıt adı");renameInput.setVisibility(View.GONE);importPanel.addView(renameInput);
 LinearLayout saveRow=new LinearLayout(this);saveRow.setOrientation(LinearLayout.HORIZONTAL);LinearLayout.LayoutParams saveRowLp=new LinearLayout.LayoutParams(-1,-2);saveRowLp.bottomMargin=0;importPanel.addView(saveRow,saveRowLp);
 colored(saveRow,"Telefon Eşleştir",Color.rgb(186,230,253),()->{if(lan!=null)lan.pair();});
 colored(saveRow,"Eşleşmeyi İsimle Kaydet",Color.rgb(245,241,226),this::savePrompt);saveButton=(Button)saveRow.getChildAt(1);saveRow.getChildAt(0).setBackground(outlined(Color.rgb(186,230,253),16));saveButton.setBackground(outlined(Color.rgb(245,241,226),16));
 LinearLayout.LayoutParams pairLp=(LinearLayout.LayoutParams)saveRow.getChildAt(0).getLayoutParams();pairLp.weight=1.45f;pairLp.height=dp(32);((Button)saveRow.getChildAt(0)).setMaxLines(1);saveButton.setMaxLines(1);pairLp.setMargins(0,dp(3),0,dp(3));saveRow.getChildAt(0).setLayoutParams(pairLp);
 LinearLayout.LayoutParams saveLp=(LinearLayout.LayoutParams)saveButton.getLayoutParams();saveLp.weight=2.55f;saveLp.height=dp(32);saveLp.setMargins(gapMm(),dp(3),0,dp(3));saveButton.setLayoutParams(saveLp);
 LinearLayout libraryPanel=sectionPanel();
 TextView libraryTitle=text("Kayıtlı Eşleşmeler",21);libraryTitle.setTypeface(null,Typeface.BOLD);libraryTitle.setTextColor(Color.BLACK);libraryTitle.setGravity(Gravity.CENTER);libraryTitle.setPadding(dp(12),0,dp(12),0);libraryTitle.setIncludeFontPadding(false);libraryPanel.addView(libraryTitle);library=new LinearLayout(this);library.setOrientation(1);libraryPanel.addView(library);
 LinearLayout splitPanel=sectionPanel();
 TextView splitTitle=text("Kart Böl",21);splitTitle.setTypeface(null,Typeface.BOLD);splitTitle.setTextColor(Color.BLACK);splitTitle.setGravity(Gravity.CENTER);splitTitle.setPadding(dp(12),0,dp(12),dp(12));splitTitle.setIncludeFontPadding(false);LinearLayout.LayoutParams splitLp=new LinearLayout.LayoutParams(-1,-2);splitLp.topMargin=0;splitPanel.addView(splitTitle,splitLp);splitTitle.setOnClickListener(v->{cardMode=1;render();});
 LinearLayout startRow=new LinearLayout(this);startRow.setOrientation(LinearLayout.HORIZONTAL);splitPanel.addView(startRow,new LinearLayout.LayoutParams(-1,-2));
 String[] labels={"Tekli","İkili","Dörtlü"};int[] modes={1,2,4};
 for(int i=0;i<3;i++){final int mode=modes[i];Button b=new Button(this);b.setText(labels[i]);b.setAllCaps(false);b.setTextColor(Color.DKGRAY);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(0,0,0,0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(32),1);if(i>0)p.leftMargin=gapMm();startRow.addView(b,p);modeButtons[i]=b;b.setOnClickListener(v->{cardMode=mode;render();});}
 compactAction(startRow,"Karıştır",Color.rgb(245,241,226),this::shuffleCards);
 compactAction(startRow,"Ters",Color.rgb(221,214,254),()->{reversedCards=!reversedCards;render();});
 for(int j=0;j<startRow.getChildCount();j++){View v=startRow.getChildAt(j);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();p.weight=1f;p.setMargins(j==0?0:gapMm(),0,0,0);v.setLayoutParams(p);if(v instanceof Button)((Button)v).setTextSize(12); }
 updateModeButtons();
 items=new LinearLayout(this);items.setOrientation(1);root.addView(items);
 TextView footer=text("Muhammed Yusuf OLGUN",13);footer.setTextColor(Color.DKGRAY);footer.setGravity(Gravity.CENTER);footer.setPadding(dp(8),dp(10),dp(8),dp(8));frame.addView(footer);
 load();showLibrary();render();lan=new LanShare(this);
 }
 void resetHome(){if(importing){toast("Dosya okunuyor");return;}cancelRename();activeRecord=null;practice=false;chosenCount=0;cardMode=1;reversedCards=false;questions.clear();answers.clear();activeName="";selectedRecord=-1;render();showLibrary();Toast.makeText(this,"Başlangıç ekranına dönüldü",Toast.LENGTH_SHORT).show();}
 void pick(int code,String type){if(importing){toast("Dosya okunuyor");return;}cancelRename();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType(type);i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,code);}
 LinkedHashMap<Integer,String> parse(String raw){return CardParser.parse(raw);}
 JSONObject mapJson(LinkedHashMap<Integer,String> map)throws JSONException{JSONObject o=new JSONObject();for(Map.Entry<Integer,String> e:map.entrySet())o.put(String.valueOf(e.getKey()),e.getValue());return o;}
 void fromJson(JSONObject o,LinkedHashMap<Integer,String> map){map.clear();if(o==null)return;ArrayList<Integer> keys=new ArrayList<>();Iterator<String> it=o.keys();while(it.hasNext())try{keys.add(Integer.parseInt(it.next()));}catch(Exception ignored){}Collections.sort(keys);for(int n:keys)map.put(n,o.optString(String.valueOf(n)));}
 void persist(){JSONArray a=new JSONArray();for(JSONObject o:saved)a.put(o);getSharedPreferences("kart",0).edit().putString("saved",a.toString()).apply();}
 void load(){try{JSONArray a=new JSONArray(getSharedPreferences("kart",0).getString("saved","[]"));for(int i=0;i<a.length();i++)saved.add(a.getJSONObject(i));}catch(Exception ignored){}}
 void ingest(String raw,boolean isQuestion){LinkedHashMap<Integer,String> m=parse(raw);if(m.isEmpty()){Toast.makeText(this,"Okunabilir içerik bulunamadı",Toast.LENGTH_LONG).show();return;}
 if(isQuestion){questions.clear();questions.putAll(m);}else{answers.clear();answers.putAll(m);}activeRecord=null;activeName="";practice=false;render();
 Toast.makeText(this,m.size()+" kayıt okundu",Toast.LENGTH_SHORT).show();}
 @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(res!=RESULT_OK||data==null||data.getData()==null||importing)return;
 if(req!=101&&req!=102&&req!=201&&req!=202&&req!=301&&req!=302)return;
 Uri uri=data.getData();boolean question=req==101||req==201||req==301;
 if(req==301||req==302){readPdf(uri,question);return;}
 importing=true;toast("Dosya okunuyor");
 pdfWorker.execute(()->{try{
 String raw;
 if(req==201||req==202){try(com.google.mlkit.vision.text.TextRecognizer rec=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)){raw=Tasks.await(rec.process(InputImage.fromFilePath(this,uri)),60,TimeUnit.SECONDS).getText();}}
 else{try(InputStream input=getContentResolver().openInputStream(uri)){raw=readText(input);}}
 completeImport(raw,question,null);
 }catch(Exception e){completeImport(null,question,e);}});
 }
 String readText(InputStream input)throws IOException{
 if(input==null)throw new IOException("Dosya açılamadı");StringBuilder sb=new StringBuilder();try(Reader reader=new InputStreamReader(input,StandardCharsets.UTF_8)){char[] buf=new char[8192];int n;while((n=reader.read(buf))!=-1){sb.append(buf,0,n);if(sb.length()>4_000_000)throw new IOException("Metin çok büyük");}}return sb.toString();}
 void completeImport(String raw,boolean question,Exception error){ui.post(()->{importing=false;if(isDestroyed()||isFinishing())return;if(error==null)ingest(raw,question);else toast("Dosya okunamadı: "+error.getMessage());});}
 void savePrompt(){if(renaming!=null){finishRename();return;}if(importing){toast("Dosya okunuyor");return;}if(questions.isEmpty()){Toast.makeText(this,"Önce soruları yükleyin",Toast.LENGTH_SHORT).show();return;}
 EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Örnek: Tarih 1. Ünite");
 new AlertDialog.Builder(this).setTitle("Eşleşmeye isim ver").setView(input).setNegativeButton("İptal",null)
 .setPositiveButton("Kaydet",(d,w)->{String name=input.getText().toString().trim();if(name.isEmpty()||name.length()>200){Toast.makeText(this,"İsim boş olamaz",Toast.LENGTH_SHORT).show();return;}
 try{JSONObject record=new JSONObject();record.put("name",name);record.put("questions",mapJson(questions));record.put("answers",mapJson(answers));record.put("created",System.currentTimeMillis());saved.add(record);if(!persistChecked()){saved.remove(record);toast("Kayıt yazılamadı");return;}activeRecord=record;activeName=name;selectedRecord=saved.size()-1;showLibrary();render();}catch(Exception e){toast("Kayıt yazılamadı");}}).show();
 }
 void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
 void cancelRename(){if(pendingHold!=null){ui.removeCallbacks(pendingHold);pendingHold=null;}if(renaming!=null&&renameInput.isShown())((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(renameInput.getWindowToken(),0);renaming=null;renameInput.setVisibility(View.GONE);saveButton.setBackground(outlined(Color.rgb(245,241,226),16));saveButton.setTextColor(Color.rgb(31,41,55));}
 void beginRename(JSONObject record){if(!saved.contains(record)||isFinishing()||isDestroyed())return;renaming=record;selectedRecord=saved.indexOf(record);renameInput.setText(record.optString("name"));renameInput.setVisibility(View.VISIBLE);saveButton.setBackground(outlined(Color.LTGRAY,16));saveButton.setTextColor(Color.DKGRAY);showLibrary();renameInput.requestFocus();renameInput.selectAll();renameInput.post(()->{if(renaming==record)((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(renameInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);});}
 void finishRename(){String name=renameInput.getText().toString().trim();if(name.isEmpty()||name.length()>200){toast("1–200 karakterlik bir isim girin");return;}JSONObject record=renaming;if(!saved.contains(record)){cancelRename();return;}String old=record.optString("name");try{record.put("name",name);if(!persistChecked()){record.put("name",old);toast("Kayıt yazılamadı");return;}if(record==activeRecord)activeName=name;((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(renameInput.getWindowToken(),0);cancelRename();showLibrary();render();}catch(JSONException e){toast("İsim değiştirilemedi");}}
 boolean persistChecked(){JSONArray a=new JSONArray();for(JSONObject o:saved)a.put(o);return getSharedPreferences("kart",0).edit().putString("saved",a.toString()).commit();}
 boolean receiveRecord(JSONObject record){try{String name=record.getString("name").trim();JSONObject q=record.getJSONObject("questions"),a=record.getJSONObject("answers");if(name.isEmpty()||name.length()>200||q.length()==0||q.length()>10000||a.length()>10000)return false;for(JSONObject map:new JSONObject[]{q,a}){Iterator<String> keys=map.keys();while(keys.hasNext()){String k=keys.next();if(!k.matches("[0-9]{1,9}")||!(map.get(k) instanceof String))return false;}}JSONObject clean=new JSONObject();clean.put("name",name);clean.put("questions",q);clean.put("answers",a);clean.put("created",System.currentTimeMillis());saved.add(clean);if(!persistChecked()){saved.remove(clean);return false;}if(renaming==null)selectedRecord=saved.size()-1;showLibrary();toast(name+" kaydedildi");return true;}catch(Exception e){return false;}}
 void readPdf(Uri uri,boolean question){if(importing)return;importing=true;toast("PDF okunuyor");
 pdfWorker.execute(()->{File temp=null;try{
 temp=File.createTempFile("kart-pdf-",".pdf",getCacheDir());
 try(InputStream source=getContentResolver().openInputStream(uri);OutputStream target=new FileOutputStream(temp)){if(source==null)throw new IOException("PDF açılamadı");byte[] buf=new byte[65536];long size=0;int n;while((n=source.read(buf))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();size+=n;if(size>100L*1024*1024)throw new IOException("PDF 100 MB sınırını aşıyor");target.write(buf,0,n);}}
 StringBuilder all=new StringBuilder();
 ParcelFileDescriptor fd=ParcelFileDescriptor.open(temp,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer renderer;
 try{renderer=new PdfRenderer(fd);}catch(Exception e){fd.close();throw e;}
 try(PdfRenderer pdf=renderer;com.google.mlkit.vision.text.TextRecognizer rec=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)){
 for(int i=0;i<pdf.getPageCount();i++){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
 try(PdfRenderer.Page page=pdf.openPage(i)){StringBuilder pageText=new StringBuilder();
 if(Build.VERSION.SDK_INT>=35){try{for(android.graphics.pdf.content.PdfPageTextContent t:page.getTextContents()){pageText.append(t.getText()).append("\n");}}catch(RuntimeException ignored){}}
 if(pageText.toString().trim().isEmpty()){float scale=Math.min(3f,2400f/Math.max(page.getWidth(),page.getHeight()));Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);try{bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);pageText.append(Tasks.await(rec.process(InputImage.fromBitmap(bitmap,0)),60,TimeUnit.SECONDS).getText());}finally{bitmap.recycle();}}
 all.append(pageText).append("\n");if(all.length()>4_000_000)throw new IOException("PDF metni çok büyük");}}
 }completeImport(all.toString(),question,null);
 }catch(Exception e){completeImport(null,question,e);}finally{if(temp!=null)temp.delete();}});
 }
 @Override protected void onStart(){super.onStart();if(lan!=null)lan.start();}
 @Override protected void onStop(){cancelCardHold();if(speech!=null)speech.stop();if(pendingHold!=null){ui.removeCallbacks(pendingHold);pendingHold=null;}if(lan!=null)lan.stop();super.onStop();}
 @Override protected void onDestroy(){cancelCardHold();if(speech!=null){speech.shutdown();speech=null;}pdfWorker.shutdownNow();super.onDestroy();}
 LinearLayout sectionPanel(){LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);GradientDrawable border=new GradientDrawable();border.setColor(Color.TRANSPARENT);border.setCornerRadius(dp(6));border.setStroke(dp(1),Color.BLACK);panel.setBackground(border);panel.setPadding(dp(5),dp(5),dp(5),dp(5));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);root.addView(panel,p);return panel;}
 GradientDrawable outlined(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),Color.BLACK);return d;}
 void compactAction(LinearLayout parent,String label,int color,Runnable action){colored(parent,label,color,action);Button b=(Button)parent.getChildAt(parent.getChildCount()-1);b.setBackground(outlined(color,16));LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)b.getLayoutParams();p.height=dp(32);p.weight=label.equals("Telefona Gönder")?1.55f:label.equals("Kaydı Sil")?0.85f:1.1f;p.setMargins(parent.getChildCount()==1?0:gapMm(),dp(1),0,0);b.setLayoutParams(p);}
 void showLibrary(){
 if(pendingHold!=null){ui.removeCallbacks(pendingHold);pendingHold=null;}library.removeAllViews();
 if(saved.isEmpty()){selectedRecord=-1;TextView empty=text("Henüz kayıtlı eşleşme yok.",14);empty.setPadding(dp(12),0,dp(12),0);empty.setIncludeFontPadding(false);empty.setTextColor(Color.RED);empty.setGravity(Gravity.CENTER);library.addView(empty);}
 if(selectedRecord>=saved.size())selectedRecord=-1;
 RadioGroup group=new RadioGroup(this);group.setOrientation(LinearLayout.VERTICAL);library.addView(group);
 for(int i=0;i<saved.size();i++){
  JSONObject o=saved.get(i);String name=o.optString("name","İsimsiz");
  JSONObject q=o.optJSONObject("questions");int count=q==null?0:q.length();
  RadioButton item=new RadioButton(this);item.setId(20000+i);
  item.setText(name+" ("+count+" kart)");item.setTextSize(17);item.setTextColor(dark);
  item.setPadding(dp(10),dp(2),dp(10),dp(2));item.setMinHeight(0);item.setMinimumHeight(0);item.setBackground(bg(Color.WHITE));
  RadioGroup.LayoutParams lp=new RadioGroup.LayoutParams(-1,-2);lp.setMargins(0,dp(1),0,dp(1));group.addView(item,lp);
  if(i==selectedRecord)item.setChecked(true);
  final JSONObject record=o; final float[] down=new float[2]; final boolean[] fired={false}; final Runnable hold=()->{pendingHold=null;fired[0]=true;beginRename(record);};
  item.setOnTouchListener((v,event)->{switch(event.getActionMasked()){case MotionEvent.ACTION_DOWN:if(pendingHold!=null)ui.removeCallbacks(pendingHold);pendingHold=hold;fired[0]=false;down[0]=event.getX();down[1]=event.getY();ui.postDelayed(hold,3000);break;case MotionEvent.ACTION_MOVE:if(Math.abs(event.getX()-down[0])>dp(12)||Math.abs(event.getY()-down[1])>dp(12))ui.removeCallbacks(hold);break;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:ui.removeCallbacks(hold);if(pendingHold==hold)pendingHold=null;break;}return fired[0];});
 }
 group.setOnCheckedChangeListener((g,id)->{selectedRecord=id-20000;if(renaming!=null&&saved.indexOf(renaming)!=selectedRecord)cancelRename();});
 LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);LinearLayout.LayoutParams actionsLp=new LinearLayout.LayoutParams(-1,-2);actionsLp.topMargin=dp(24);library.addView(actions,actionsLp);
 compactAction(actions,"Seç ve Kullan",Color.rgb(245,241,226),()->{
  if(selectedRecord<0||selectedRecord>=saved.size()){Toast.makeText(this,"Önce listeden bir eşleşme seçin",Toast.LENGTH_SHORT).show();return;}
  cancelRename();JSONObject o=saved.get(selectedRecord);String name=o.optString("name","İsimsiz");
  fromJson(o.optJSONObject("questions"),questions);fromJson(o.optJSONObject("answers"),answers);
  activeRecord=o;activeName=name;practice=false;render();Toast.makeText(this,name+" açıldı",Toast.LENGTH_SHORT).show();
 });
 compactAction(actions,"Telefona Gönder",Color.rgb(186,230,253),()->{if(selectedRecord<0||selectedRecord>=saved.size()){toast("Önce bir eşleşme seçin");return;}lan.send(saved.get(selectedRecord));});
 compactAction(actions,"Kaydı Sil",Color.rgb(254,202,202),()->{
  if(selectedRecord<0||selectedRecord>=saved.size()){Toast.makeText(this,"Önce silinecek kaydı seçin",Toast.LENGTH_SHORT).show();return;}
  confirmDelete(selectedRecord,saved.get(selectedRecord).optString("name","İsimsiz"));
 });
}
 void confirmDelete(int index,String name){
 new AlertDialog.Builder(this).setTitle("Silme onayı 1/2").setMessage(name+" kaydını silmek istiyor musunuz?")
 .setNegativeButton("Vazgeç",null).setPositiveButton("Devam", (d,w)->
 new AlertDialog.Builder(this).setTitle("Silme onayı 2/2").setMessage("Bu işlem geri alınamaz. '"+name+"' kalıcı silinsin mi?")
 .setNegativeButton("Hayır",null).setPositiveButton("Evet, sil",(d2,w2)->{if(index>=0&&index<saved.size()){JSONObject removed=saved.get(index);if(removed==renaming)cancelRename();saved.remove(index);if(!persistChecked()){saved.add(index,removed);toast("Kayıt silinemedi");return;}if(removed==activeRecord){activeRecord=null;activeName="";questions.clear();answers.clear();practice=false;render();}selectedRecord=-1;showLibrary();}}).show()).show();
 }
 int gapMm(){return Math.max(1,Math.round(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_MM,1,getResources().getDisplayMetrics())));}
 void updateModeButtons(){int[] modes={1,2,4};for(int i=0;i<3;i++){if(modeButtons[i]==null)continue;GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(16));d.setStroke(dp(1),Color.BLACK);d.setColor(cardMode==modes[i]?Color.rgb(220,252,231):Color.rgb(229,231,235));modeButtons[i].setBackground(d);modeButtons[i].setSelected(cardMode==modes[i]);}}
 void shuffleCards(){if(questions.size()<2){toast("Karıştırmak için en az iki kart gerekli");return;}ArrayList<Integer> before=new ArrayList<>(questions.keySet());ArrayList<Integer> order=new ArrayList<>(before);Collections.shuffle(order);if(order.equals(before))Collections.swap(order,0,1);LinkedHashMap<Integer,String> reordered=new LinkedHashMap<>();for(Integer n:order)reordered.put(n,questions.get(n));questions.clear();questions.putAll(reordered);render();}
 TextView statusText(String s,int size){TextView t=text(s,size);t.setGravity(Gravity.CENTER);t.setTextColor(Color.RED);t.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));return t;}
 void cancelCardHold(){if(cardHold!=null){ui.removeCallbacks(cardHold);cardHold=null;}}
 void speakFront(String value){if(!speechReady||speech==null){toast("İngilizce seslendirme motoru hazır değil.");return;}speech.speak(value,TextToSpeech.QUEUE_FLUSH,null,"card-front");}
 void bindCardHold(View view,String front){final float[] start=new float[2];final boolean[] fired={false};view.setOnTouchListener((v,event)->{switch(event.getActionMasked()){case MotionEvent.ACTION_DOWN:cancelCardHold();fired[0]=false;start[0]=event.getRawX();start[1]=event.getRawY();cardHold=()->{cardHold=null;fired[0]=true;v.setPressed(false);v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);ui.postDelayed(()->{if(!isFinishing()&&!isDestroyed())speakFront(front);},80);};ui.postDelayed(cardHold,1000);break;case MotionEvent.ACTION_MOVE:if(Math.abs(event.getRawX()-start[0])>ViewConfiguration.get(this).getScaledTouchSlop()||Math.abs(event.getRawY()-start[1])>ViewConfiguration.get(this).getScaledTouchSlop())cancelCardHold();break;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:cancelCardHold();if(fired[0]){v.setPressed(false);return true;}break;}return fired[0];});}
 void render(){cancelCardHold();updateModeButtons();items.removeAllViews();if(questions.isEmpty()){items.addView(statusText("Henüz soru yüklenmedi.",16));return;}
 if(!activeName.isEmpty())items.addView(statusText("Seçili kayıt: "+activeName,15));
 int cols=cardMode>=2?2:1;int gap=gapMm();int base=Math.max(dp(100),getResources().getDisplayMetrics().widthPixels-dp(40));int height=cardMode==4?(base-gap)/2:base;
 LinearLayout row=null;int index=0;
 for(Map.Entry<Integer,String> e:questions.entrySet()){int n=e.getKey();
 if(index%cols==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=cols==1?dp(8):(index==0?dp(8):gap);rp.bottomMargin=cols==1?dp(12):0;items.addView(row,rp);}
 LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setGravity(Gravity.CENTER);card.setPadding(dp(cols==1?12:4),dp(4),dp(cols==1?12:4),dp(4));card.setBackground(outlined(Color.rgb(245,241,226),12));
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,cols==1?-2:height,1);if(index%cols!=0)lp.leftMargin=gap;row.addView(card,lp);if(cols==1)card.setMinimumHeight(base);
 LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setGravity(Gravity.CENTER);
 if(cols==1)card.addView(content,new LinearLayout.LayoutParams(-1,-2));else{ScrollView sc=new ScrollView(this);sc.setFillViewport(true);card.addView(sc,new LinearLayout.LayoutParams(-1,-1));sc.addView(content,new ScrollView.LayoutParams(-1,-2));}
 String a=answers.get(n);String matched=a==null||a.isEmpty()?"Bu numaraya ait cevap bulunamadı":a;
 TextView q=text(n+". "+(reversedCards?matched:e.getValue()),cols==1?20:16);q.setTypeface(null,Typeface.BOLD);q.setTextColor(Color.BLACK);q.setGravity(Gravity.CENTER);content.addView(q);
 TextView answer=text(reversedCards?e.getValue():matched,cols==1?18:14);answer.setGravity(Gravity.CENTER);answer.setTextColor(Color.BLACK);answer.setBackground(outlined(Color.WHITE,12));answer.setVisibility(View.GONE);content.addView(answer);
 View.OnClickListener flip=v->answer.setVisibility(answer.getVisibility()==View.GONE?View.VISIBLE:View.GONE);card.setOnClickListener(flip);content.setOnClickListener(flip);q.setOnClickListener(flip);answer.setOnClickListener(flip);String front=reversedCards?matched:e.getValue();bindCardHold(card,front);bindCardHold(content,front);bindCardHold(q,front);bindCardHold(answer,front);
 index++; }
 if(cols==2&&index%2!=0){View empty=new View(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,height,1);p.leftMargin=gap;row.addView(empty,p);}
 }
}
