package com.onlysingbox.socksconverter;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.SSLParameters;

public class MainActivity extends Activity {
    private final int lavender=0xFFF0E6FA, purple=0xFF8054A6, inputYellow=0xFFFFD83D, inputYellowLine=0xFFE0A800, socks5Bg=0xFFDCEEFF, socks5Line=0xFF4A9BE8, socks4Bg=0xFFDDF5E5, socks4Line=0xFF55A982, socks4aBg=0xFFEDE0FA, socks4aLine=0xFFAD83D1;
    private EditText input; private LinearLayout output4,output4a,output5; private TextView status,totalStat,testedStat,count4,count4a,count5; private Button startButton,stopButton; private RadioGroup protocolSelector; private int selectedVersion=5;
    private volatile boolean stopRequested=false,scanning=false; private volatile ExecutorService workerPool;
    private final Set<Socket> activeSockets=ConcurrentHashMap.newKeySet(); private final Set<String> completedTasks=ConcurrentHashMap.newKeySet();
    private List<ProxyItem> items=new ArrayList<>(); private final List<String> good4=new ArrayList<>(),good4a=new ArrayList<>(),good5=new ArrayList<>();
    private final ConcurrentHashMap<String,AtomicInteger> failures=new ConcurrentHashMap<>(); private String loadedInput="";

    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(lavender);getWindow().setNavigationBarColor(lavender);getWindow().getDecorView().setSystemUiVisibility( View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);buildUi();}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int c,int s){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(14));if(s!=0)d.setStroke(dp(1),s);return d;}
    private TextView label(String s,int c,int z){TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(z);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(12),dp(8),dp(12),dp(10));root.setBackgroundColor(lavender);setContentView(root);
        TextView title=label("Only SOCKS Converter",0xFF57366F,20);title.setGravity(Gravity.CENTER);root.addView(title,lp(-1,38));
        LinearLayout in=new LinearLayout(this);in.setOrientation(1);in.setPadding(dp(10),dp(8),dp(10),dp(8));in.setBackground(shape(inputYellow,inputYellowLine));
        in.addView(label("ورودی SOCKS",0xFF674900,15),lp(-1,28));
        input=new EditText(this);input.setGravity(Gravity.TOP|Gravity.START);input.setTextSize(13);input.setHint("IP, port");input.setPadding(dp(10),dp(8),dp(10),dp(8));input.setTextColor(0xFF493400);input.setHintTextColor(0xFF8A6A20);input.setBackground(shape(0xFFFFF8D9,inputYellowLine));input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setSingleLine(false);input.setHorizontallyScrolling(false);input.setVerticalScrollBarEnabled(true);input.setMinLines(5);
        ScrollView inputScroll=new ScrollView(this);inputScroll.setFillViewport(true);inputScroll.setVerticalScrollBarEnabled(true);inputScroll.setSmoothScrollingEnabled(true);inputScroll.setBackground(shape(0xFFFFF8D9,inputYellowLine));input.setBackgroundColor(Color.TRANSPARENT);inputScroll.addView(input,new ScrollView.LayoutParams(-1,-1));in.addView(inputScroll,new LinearLayout.LayoutParams(-1,0,1f));
        input.addTextChangedListener(new TextWatcher(){private boolean formatting=false;public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){}public void afterTextChanged(Editable e){if(formatting)return;String current=e.toString();String formatted=normalizeProxyInput(current);if(!current.equals(formatted)){formatting=true;int cursor=input.getSelectionStart();int newCursor=cursor;if(cursor>0&&cursor<=current.length()){String prefix=current.substring(0,cursor).replaceAll("[\\s,;]+","\\n").replaceAll("\\n+","\\n");newCursor=prefix.length();}input.setText(formatted);input.setSelection(Math.min(newCursor,formatted.length()));formatting=false;}}});
        LinearLayout.LayoutParams inLp=new LinearLayout.LayoutParams(-1,0,0.5f);inLp.bottomMargin=dp(5);root.addView(in,inLp);
        TextView selectorLabel=label("انتخاب نوع پروتکل برای تست",0xFF57366F,10);selectorLabel.setGravity(Gravity.CENTER);root.addView(selectorLabel,lp(-1,18));
        protocolSelector=new RadioGroup(this);protocolSelector.setOrientation(RadioGroup.HORIZONTAL);protocolSelector.setGravity(Gravity.CENTER);
        addProtocolChoice(protocolSelector,"SOCKS5",5,true);addProtocolChoice(protocolSelector,"SOCKS4",4,false);addProtocolChoice(protocolSelector,"SOCKS4a",41,false);
        protocolSelector.setOnCheckedChangeListener((group,checkedId)->{if(scanning)return;View v=group.findViewById(checkedId);if(v!=null&&v.getTag() instanceof Integer)selectedVersion=(Integer)v.getTag();});
        root.addView(protocolSelector,lp(-1,34));
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(0);
        Button clear=makeButton("پاک کردن همه",0xFFD9535D);stopButton=makeButton("توقف",0xFFD99A36);startButton=makeButton("شروع تست",purple);
        buttons.addView(clear,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout.LayoutParams mid=new LinearLayout.LayoutParams(0,dp(48),1);mid.setMargins(dp(6),0,dp(6),0);buttons.addView(stopButton,mid);buttons.addView(startButton,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons,lp(-1,48));
        LinearLayout stats=new LinearLayout(this);stats.setOrientation(0);stats.setGravity(Gravity.CENTER);stats.setPadding(0,dp(3),0,dp(3));
        totalStat=statCell("کل پروکسی‌ها: 0",0xFF57366F);testedStat=statCell("تست‌شده: 0",0xFF216B4A);
        stats.addView(totalStat,new LinearLayout.LayoutParams(0,dp(30),1));stats.addView(testedStat,new LinearLayout.LayoutParams(0,dp(30),1));root.addView(stats,lp(-1,34));
        status=new TextView(this);status.setText("آماده تست");status.setTextColor(0xFF57366F);status.setTextSize(10);status.setGravity(Gravity.CENTER);root.addView(status,lp(-1,18));
        clear.setOnClickListener(v->{if(scanning){Toast.makeText(this,"ابتدا تست را متوقف کنید.",Toast.LENGTH_SHORT).show();return;}input.setText("");resetResults();loadedInput="";status.setText("آماده تست");startButton.setText("شروع تست");});
        stopButton.setOnClickListener(v->{if(scanning){stopRequested=true;stopButton.setEnabled(false);status.setText("در حال توقف...");}});
        startButton.setOnClickListener(v->startOrResume());
        LinearLayout out=new LinearLayout(this);out.setOrientation(1);out.setPadding(dp(8),dp(8),dp(8),dp(8));out.setBackground(shape(lavender,purple));
        LinearLayout p5=makeResultPanel("خروجی SOCKS5",socks5Bg,socks5Line,0xFF174E83,5);
        LinearLayout p4=makeResultPanel("خروجی SOCKS4",socks4Bg,socks4Line,0xFF216B4A,4);
        LinearLayout p4a=makeResultPanel("خروجی SOCKS4a",socks4aBg,socks4aLine,0xFF70449A,41);
        out.addView(p5,new LinearLayout.LayoutParams(-1,0,1f));out.addView(p4,new LinearLayout.LayoutParams(-1,0,1f));out.addView(p4a,new LinearLayout.LayoutParams(-1,0,1f));
        LinearLayout.LayoutParams outLp=new LinearLayout.LayoutParams(-1,0,1.5f);outLp.topMargin=dp(8);root.addView(out,outLp);
    }
    private LinearLayout makeResultPanel(String title,int bg,int border,int textColor,int version){
        LinearLayout group=new LinearLayout(this);group.setOrientation(1);
        LinearLayout headingRow=new LinearLayout(this);headingRow.setOrientation(0);headingRow.setGravity(Gravity.CENTER_VERTICAL);headingRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        Button clearSection=makeButton("پاک کردن",0xFFD9535D);clearSection.setTextSize(8);clearSection.setPadding(dp(5),0,dp(5),0);
        headingRow.addView(clearSection,lp(72,20));
        TextView heading=label(title.replace("خروجی ","")+": 0",textColor,8);
        heading.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);heading.setPadding(dp(4),0,dp(4),0);
        headingRow.addView(heading,new LinearLayout.LayoutParams(0,dp(20),1f));
        group.addView(headingRow,lp(-1,22));
        clearSection.setOnClickListener(v->clearProtocol(version));
        if(version==5)count5=heading;else if(version==4)count4=heading;else count4a=heading;

        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(8),dp(3),dp(8),dp(4));panel.setBackground(shape(bg,border));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        TextView copyAll=label("کپی همه",textColor,10);copyAll.setPadding(dp(8),dp(2),dp(4),dp(2));head.addView(copyAll,lp(-2,22));panel.addView(head,lp(-1,22));
        LinearLayout columns=new LinearLayout(this);columns.setGravity(Gravity.CENTER_VERTICAL);columns.setPadding(dp(5),dp(2),dp(5),dp(2));
        addColumn(columns,"IP",1.35f,textColor);addColumn(columns,"Port",0.75f,textColor);addColumn(columns,"Ping",0.85f,textColor);addColumn(columns,"",0.55f,textColor);
        panel.addView(columns,lp(-1,22));
        LinearLayout result=new LinearLayout(this);result.setOrientation(1);result.setPadding(dp(3),dp(2),dp(3),dp(2));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(true);scroll.addView(result,new ScrollView.LayoutParams(-1,-2));panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        if(version==4){output4=result;copyAll.setOnClickListener(v->copyAll(good4,4));}
        else if(version==41){output4a=result;copyAll.setOnClickListener(v->copyAll(good4a,41));}
        else{output5=result;copyAll.setOnClickListener(v->copyAll(good5,5));}
        showEmpty(result);
        group.addView(panel,new LinearLayout.LayoutParams(-1,0,1f));
        return group;
    }
    private void addColumn(LinearLayout row,String text,float weight,int color){
        TextView t=label(text,color,10);t.setGravity(Gravity.CENTER);row.addView(t,new LinearLayout.LayoutParams(0,dp(22),weight));
    }
    private void showEmpty(LinearLayout box){
        box.removeAllViews();TextView t=new TextView(this);t.setText("هنوز نتیجه‌ای ثبت نشده است.");t.setTextColor(0xFF777777);t.setTextSize(11);t.setGravity(Gravity.CENTER);box.addView(t,lp(-1,42));
    }
    private void copyAll(List<String> rows,int version){
        StringBuilder s=new StringBuilder();
        synchronized(rows){for(String row:rows){String[] p=row.split("\\|",-1);if(p.length>=2){if(s.length()>0)s.append('\n');s.append(buildProxyUri(version,p[0].trim(),p[1].trim(),p.length>3?decodeStored(p[3]):null));}}}
        if(s.length()>0)copy(s.toString());
    }
    private String encodeStored(String value){
        if(value==null)return "";
        try{return java.net.URLEncoder.encode(value,"UTF-8");}catch(Exception e){return "";}
    }
    private String decodeStored(String value){
        if(value==null||value.isEmpty())return null;
        try{return java.net.URLDecoder.decode(value,"UTF-8");}catch(Exception e){return null;}
    }
    private String buildProxyUri(int version,String host,String port,String userInfo){
        String scheme=version==5?"socks5":(version==41?"socks4a":"socks4");
        String auth="";
        if(userInfo!=null&&!userInfo.isEmpty()){
            String usable=userInfo;
            if(version==4||version==41)usable=userInfo.split(":",2)[0];
            String[] parts=usable.split(":",2);
            try{
                auth=java.net.URLEncoder.encode(parts[0],"UTF-8").replace("+","%20");
                if(parts.length==2)auth+=":"+java.net.URLEncoder.encode(parts[1],"UTF-8").replace("+","%20");
                auth+="@";
            }catch(Exception ignored){}
        }
        return scheme+"://"+auth+host+":"+port;
    }

        private void renderResults(int version,List<String> rows){
        LinearLayout target=version==4?output4:(version==41?output4a:output5);
        target.removeAllViews();
        synchronized(rows){
            for(String item:rows){
                String[] parts=item.split("\\|");
                if(parts.length<3)continue;
                LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(3),dp(2),dp(3),dp(2));
                int ink=version==5?0xFF174E83:(version==4?0xFF216B4A:0xFF70449A);int edge=version==5?socks5Line:(version==4?socks4Line:socks4aLine);int pale=version==5?socks5Bg:(version==4?socks4Bg:socks4aBg);
                line.setBackground(shape(Color.WHITE,edge));
                addValue(line,parts[0],1.35f,ink);
                addValue(line,parts[1],0.75f,ink);
                addValue(line,parts[2],0.85f,ink);
                TextView cp=label("کپی",ink,10);cp.setGravity(Gravity.CENTER);cp.setBackground(shape(pale,0));line.addView(cp,new LinearLayout.LayoutParams(0,dp(30),0.55f));
                String address=buildProxyUri(version,parts[0].trim(),parts[1].trim(),parts.length>3?decodeStored(parts[3]):null);cp.setOnClickListener(v->copy(address));
                LinearLayout.LayoutParams rowLp=lp(-1,36);rowLp.bottomMargin=dp(3);target.addView(line,rowLp);
            }
        }
        if(target.getChildCount()==0)showEmpty(target);
    }
    private void addValue(LinearLayout row,String value,float weight,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(10);t.setGravity(Gravity.CENTER);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(t,new LinearLayout.LayoutParams(0,dp(30),weight));
    }
    private TextView statCell(String value,int color){
        TextView t=label(value,color,10);t.setGravity(Gravity.CENTER);t.setSingleLine(true);t.setPadding(dp(2),0,dp(2),0);t.setBackground(shape(0xFFFFFFFF,0xFFD7C9E4));return t;
    }
    private void updateProtocolCounts(){
        if(count5!=null)count5.setText("SOCKS5: "+good5.size());
        if(count4!=null)count4.setText("SOCKS4: "+good4.size());
        if(count4a!=null)count4a.setText("SOCKS4a: "+good4a.size());
    }
    private void updateStats(){
        Set<String> unique=new HashSet<>();
        for(String key:completedTasks){String[] p=key.split(":",4);if(p.length>=2)unique.add(p[0]+":"+p[1]);}
        int tested=unique.size(),total=items.size();
        if(totalStat!=null)totalStat.setText("کل پروکسی‌ها: "+total);
        if(testedStat!=null)testedStat.setText("تست‌شده: "+tested);
        updateProtocolCounts();
    }
    private Button makeButton(String s,int c){Button b=new Button(this);b.setText(s);b.setTextColor(Color.WHITE);b.setTextSize(12);b.setAllCaps(false);b.setPadding(dp(2),0,dp(2),0);b.setBackground(shape(c,0));return b;}
    private void addProtocolChoice(RadioGroup group,String title,int version,boolean checked){
        RadioButton option=new RadioButton(this);option.setText(title);option.setTextSize(11);option.setTextColor(0xFF57366F);option.setButtonTintList(android.content.res.ColorStateList.valueOf(purple));option.setTag(version);option.setId(View.generateViewId());option.setPadding(dp(5),0,dp(5),0);group.addView(option,new RadioGroup.LayoutParams(-2,dp(32)));if(checked)option.setChecked(true);
    }
    private void setProtocolSelectorEnabled(boolean enabled){if(protocolSelector!=null){protocolSelector.setEnabled(enabled);for(int i=0;i<protocolSelector.getChildCount();i++)protocolSelector.getChildAt(i).setEnabled(enabled);}}
    private void clearProtocol(int version){
        if(scanning){Toast.makeText(this,"ابتدا تست را متوقف کنید.",Toast.LENGTH_SHORT).show();return;}
        List<String> rows=version==4?good4:(version==41?good4a:good5);synchronized(rows){rows.clear();}
        completedTasks.removeIf(key->key.contains(":"+version+":"));
        if(version==4)showEmpty(output4);else if(version==41)showEmpty(output4a);else showEmpty(output5);
        updateStats();
    }
    private void copy(String s){if(s==null||s.trim().isEmpty())return;ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("SOCKS results",s));Toast.makeText(this,"کپی شد",Toast.LENGTH_SHORT).show();}
    private void resetResults(){
        synchronized(good4){good4.clear();} synchronized(good4a){good4a.clear();} synchronized(good5){good5.clear();}
        completedTasks.clear();failures.clear();items.clear();showEmpty(output4);showEmpty(output4a);showEmpty(output5);
        if(count4!=null)count4.setText("SOCKS4: 0");if(count4a!=null)count4a.setText("SOCKS4a: 0");if(count5!=null)count5.setText("SOCKS5: 0");
        updateStats();
    }
    private void stopScan(){
        if(!scanning)return;stopRequested=true;stopButton.setEnabled(false);status.setText("در حال توقف...");
        for(Socket s:activeSockets){try{s.close();}catch(Exception ignored){}}
        ExecutorService p=workerPool;if(p!=null)p.shutdownNow();
    }
    private void startOrResume(){
        if(scanning)return;
        String raw=input.getText().toString();
        if(!raw.equals(loadedInput)){resetResults();items.clear();items.addAll(parseItems(raw));loadedInput=raw;}
        if(items.isEmpty()){Toast.makeText(this,"ابتدا IP و پورت پروکسی‌ها را وارد کنید.",Toast.LENGTH_LONG).show();return;}
        updateStats();
        List<TestTask> all=new ArrayList<>();
        for(ProxyItem p:items)all.add(new TestTask(p,selectedVersion));
        List<TestTask> pending=new ArrayList<>();for(TestTask t:all)if(!completedTasks.contains(t.key()))pending.add(t);
        if(pending.isEmpty()){Toast.makeText(this,"تست پروتکل انتخاب‌شده تمام شده است.",Toast.LENGTH_LONG).show();return;}
        stopRequested=false;scanning=true;setProtocolSelectorEnabled(false);startButton.setEnabled(false);stopButton.setEnabled(true);startButton.setText("در حال تست");
        AtomicInteger cursor=new AtomicInteger(0),finished=new AtomicInteger(0);int total=pending.size();
        int count=Math.min(28,total);workerPool=Executors.newFixedThreadPool(count);ExecutorService pool=workerPool;
        for(int w=0;w<count;w++)pool.execute(()->{
            while(!stopRequested&&!Thread.currentThread().isInterrupted()){
                int i=cursor.getAndIncrement();if(i>=pending.size())break;
                TestTask task=pending.get(i);if(stopRequested)break;
                try{long ms=testWithVersion(task.proxy,task.version);if(!stopRequested){addResult(task.version,task.proxy,ms);completedTasks.add(task.key());}}
                catch(Exception ex){if(!stopRequested){recordFailure(task.version,ex);completedTasks.add(task.key());}}
                int n=finished.incrementAndGet();
                runOnUiThread(()->{updateStats();if(scanning)status.setText("در حال بررسی پروتکل‌ها: "+n+" از "+total);});
            }
        });
        new Thread(()->{
            try{pool.shutdown();while(!pool.awaitTermination(200,TimeUnit.MILLISECONDS)){if(stopRequested){for(Socket x:activeSockets){try{x.close();}catch(Exception ignored){}}pool.shutdownNow();}}}
            catch(InterruptedException e){Thread.currentThread().interrupt();pool.shutdownNow();}
            runOnUiThread(()->{scanning=false;setProtocolSelectorEnabled(true);stopButton.setEnabled(true);startButton.setEnabled(true);
                if(stopRequested){startButton.setText("ادامه تست");status.setText("متوقف شد. موارد ناتمام در ادامه تست می‌شوند.");}
                else{startButton.setText("شروع تست");status.setText("تست پروتکل انتخاب‌شده تمام شد");}updateStats();
            });
        },"scan-coordinator").start();
    }
    private void recordFailure(int version,Exception error){
        Set<Throwable> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        List<Throwable> pending=new ArrayList<>();
        pending.add(error);
        boolean recorded=false;
        while(!pending.isEmpty()){
            Throwable t=pending.remove(pending.size()-1);
            if(t==null||!seen.add(t))continue;
            String kind=null;
            if(t instanceof StageException)kind=((StageException)t).stage;
            else if(t instanceof UnknownHostException)kind="DNS مقصد";
            else if(t instanceof SocketTimeoutException)kind="مهلت پاسخ (timeout)";
            else if(t instanceof ConnectException)kind="اتصال TCP به پروکسی";
            else if(t instanceof javax.net.ssl.SSLException)kind="TLS مقصد";
            else if(t instanceof EOFException)kind="پاسخ ناقص یا قطع اتصال";
            if(kind!=null){
                failures.computeIfAbsent(version+":"+kind,k->new AtomicInteger()).incrementAndGet();
                recorded=true;
            }
            if(t.getCause()!=null)pending.add(t.getCause());
            for(Throwable x:t.getSuppressed())if(x!=null)pending.add(x);
        }
        if(!recorded)failures.computeIfAbsent(version+":خطای نامشخص",k->new AtomicInteger()).incrementAndGet();
    }


    private static class StageException extends IOException{
        final String stage;
        StageException(String stage,Throwable cause){super(stage,cause);this.stage=stage;}
    }
    private int failureCount(int version){int n=0;for(Map.Entry<String,AtomicInteger> e:failures.entrySet())if(e.getKey().startsWith(version+":"))n+=e.getValue().get();return n;}

    // Accept a proxy only after at least one independent international HTTPS
    // endpoint returns its expected HTTP status and, where applicable, body.
    private final Object resultLock=new Object();
    private void addResult(int version,ProxyItem p,long ms){
        String row=p.host+"|"+p.port+"|"+ms+" ms|"+encodeStored(p.userInfo);
        synchronized(resultLock){
            List<String> list=version==4?good4:(version==41?good4a:good5);
            synchronized(list){
                if(!containsEndpoint(list,p.host+":"+p.port)){
                    list.add(row);
                    list.sort(Comparator.comparingLong(x->{try{return Long.parseLong(x.split("\\|")[2].replace(" ms","").trim());}catch(Exception e){return Long.MAX_VALUE;}}));
                }
            }
        }
        runOnUiThread(()->{
            renderResults(4,good4);
            renderResults(41,good4a);
            renderResults(5,good5);
            updateProtocolCounts();
        });
    }
    private boolean containsEndpoint(List<String> rows,String endpoint){
        synchronized(rows){for(String row:rows){String[] a=row.split("\\|");if(a.length>=2&&(a[0].trim()+":"+a[1].trim()).equalsIgnoreCase(endpoint))return true;}}
        return false;
    }
    private String normalizeProxyInput(String raw){
        if(raw==null)return "";
        String normalized=raw.replaceAll("(?<=\\d)\\\\?n(?=\\d)",System.lineSeparator());
        normalized=normalized.replaceAll("[\\s,;]+",System.lineSeparator());
        return normalized.trim();
    }
    private List<ProxyItem> parseItems(String raw){
        LinkedHashMap<String,ProxyItem> map=new LinkedHashMap<>();
        for(String line:normalizeProxyInput(raw).split("\\r?\\n")){
            if(line.trim().isEmpty())continue;
            try{
                String x=line.trim();
                if(x.contains("://")){
                    URI u=new URI(x);
                    String scheme=u.getScheme().toLowerCase(Locale.ROOT);
                    if(!scheme.equals("socks")&&!scheme.equals("socks4")&&!scheme.equals("socks4a")&&!scheme.equals("socks5")&&!scheme.equals("socks5h")&&!scheme.equals("socks5a"))continue;
                    String h=u.getHost();int p=u.getPort();
                    if(h==null||p<1||p>65535)continue;
                    ProxyItem q=new ProxyItem(h,p,0,u.getUserInfo());
                    map.put(h+":"+p+":"+q.userInfo,q);
                }else{
                    String[] a=x.split(":");
                    if(a.length!=2)continue;
                    int p=Integer.parseInt(a[1]);
                    if(p<1||p>65535)continue;
                    ProxyItem q=new ProxyItem(a[0],p,0,null);
                    map.put(a[0]+":"+p,q);
                }
            }catch(Exception ignored){}
        }
        return new ArrayList<>(map.values());
    }

    // Four independent HTTPS destinations are mandatory. Wikipedia additionally
    // verifies that real response-body data crosses the SOCKS tunnel.
    private static final String[][] INTERNATIONAL_TARGETS = {
            {"www.gstatic.com", "/generate_204", "204", ""},
            {"www.google.com", "/generate_204", "204", ""},
            {"telegram.org", "/", "200", ""},
            {"www.wikipedia.org", "/robots.txt", "200", "User-agent:"}
    };
    private static final int REQUIRED_SUCCESSFUL_ROUNDS = 3;
    private static final int TEST_PORT=443;
    private static final ExecutorService targetPool=Executors.newFixedThreadPool(96);

    private long testWithVersion(ProxyItem p,int version)throws Exception{
        // A proxy is accepted only after three complete rounds. Each round
        // requires all four independent HTTPS destinations to pass.
        long totalMs=0;
        int successfulChecks=0;
        for(int round=1;round<=REQUIRED_SUCCESSFUL_ROUNDS;round++){
            if(stopRequested||Thread.currentThread().isInterrupted())
                throw new IOException("Scan stopped");
            CompletionService<Long> completed=new ExecutorCompletionService<>(targetPool);
            List<Future<Long>> checks=new ArrayList<>();
            for(String[] target:INTERNATIONAL_TARGETS){
                checks.add(completed.submit(()->testTargetWithRetry(
                        p,version,target[0],target[1],Integer.parseInt(target[2]),target[3])));
            }
            Exception failure=new IOException("Strict international HTTPS round "+round+" failed");
            int finished=0;
            boolean roundPassed=true;
            try{
                while(finished<checks.size()){
                    if(stopRequested)throw new IOException("Scan stopped");
                    try{
                        Future<Long> result=completed.take();
                        finished++;
                        try{
                            totalMs+=result.get();
                            successfulChecks++;
                        }catch(ExecutionException e){
                            roundPassed=false;
                            failure.addSuppressed(e.getCause());
                            break;
                        }
                    }catch(InterruptedException e){
                        Thread.currentThread().interrupt();
                        throw new IOException("Scan interrupted",e);
                    }
                }
            }finally{
                for(Future<Long> check:checks)if(!check.isDone())check.cancel(true);
            }
            if(!roundPassed)throw failure;
        }
        int expected=INTERNATIONAL_TARGETS.length*REQUIRED_SUCCESSFUL_ROUNDS;
        if(successfulChecks!=expected)
            throw new IOException("Strict international verification incomplete");
        return Math.max(1,totalMs/successfulChecks);
    }

    private long testSocks5UdpDns(ProxyItem p)throws Exception{
        Socket control=new Socket(); activeSockets.add(control);
        DatagramSocket udp=null;
        long started=System.nanoTime();
        try{
            try{control.connect(new InetSocketAddress(p.host,p.port),3500);}
            catch(Exception e){throw new StageException("اتصال TCP برای UDP ASSOCIATE",e);}
            control.setSoTimeout(4500);
            InputStream in=control.getInputStream(); OutputStream out=control.getOutputStream();
            String[] credentials=p.userInfo==null?new String[0]:p.userInfo.split(":",2);
            boolean hasAuth=credentials.length==2;
            if(hasAuth)out.write(new byte[]{5,2,0,2});else out.write(new byte[]{5,1,0});
            out.flush();
            int ver=in.read(),method=in.read();
            if(ver!=5||method<0||method==255||(method!=0&&method!=2)||(!hasAuth&&method!=0))
                throw new StageException("مذاکره SOCKS5 برای UDP",new IOException("Unsupported authentication method"));
            if(method==2){
                byte[] user=credentials[0].getBytes("UTF-8"),pass=credentials[1].getBytes("UTF-8");
                if(user.length>255||pass.length>255)throw new IOException("SOCKS5 credentials too long");
                out.write(1);out.write(user.length);out.write(user);out.write(pass.length);out.write(pass);out.flush();
                if(in.read()!=1||in.read()!=0)throw new StageException("احراز هویت SOCKS5 UDP",new IOException("Authentication rejected"));
            }

            // RFC 1928 UDP ASSOCIATE request.
            out.write(new byte[]{5,3,0,1,0,0,0,0,0,0});out.flush();
            int rv=in.read(),rep=in.read(),rsv=in.read(),atyp=in.read();
            if(rv!=5||rsv!=0||rep!=0)throw new StageException("پاسخ UDP ASSOCIATE",new IOException("SOCKS5 UDP relay rejected: "+rep));
            String relayHost;
            if(atyp==1){byte[] a=new byte[4];readFully(in,a);relayHost=InetAddress.getByAddress(a).getHostAddress();}
            else if(atyp==4){byte[] a=new byte[16];readFully(in,a);relayHost=InetAddress.getByAddress(a).getHostAddress();}
            else if(atyp==3){int n=in.read();if(n<1)throw new IOException("Invalid UDP relay domain");byte[] a=new byte[n];readFully(in,a);relayHost=new String(a,"US-ASCII");}
            else throw new IOException("Invalid UDP relay address type");
            int relayPort=((in.read()&255)<<8)|(in.read()&255);
            if(relayPort<1)throw new IOException("Invalid UDP relay port");
            InetAddress relayAddress=InetAddress.getByName(relayHost);
            if(relayAddress.isAnyLocalAddress())relayAddress=InetAddress.getByName(p.host);

            byte[] dns=buildDnsAQuery();
            ByteArrayOutputStream packet=new ByteArrayOutputStream();
            packet.write(new byte[]{0,0,0,1,1,1,1,1,0,53}); // RSV, FRAG, IPv4 1.1.1.1:53
            packet.write(dns);
            udp=new DatagramSocket();udp.setSoTimeout(4500);
            byte[] payload=packet.toByteArray();
            udp.send(new DatagramPacket(payload,payload.length,relayAddress,relayPort));
            byte[] received=new byte[2048];
            DatagramPacket response=new DatagramPacket(received,received.length);
            try{udp.receive(response);}catch(SocketTimeoutException e){throw new StageException("پاسخ UDP بین‌المللی DNS",e);}
            int off=udpPayloadOffset(received,response.getLength());
            if(off<0||response.getLength()-off<12)throw new StageException("پاسخ UDP SOCKS5",new IOException("Malformed SOCKS5 UDP packet"));
            int id=((dns[0]&255)<<8)|(dns[1]&255);
            int rid=((received[off]&255)<<8)|(received[off+1]&255);
            int flags=((received[off+2]&255)<<8)|(received[off+3]&255);
            int answers=((received[off+6]&255)<<8)|(received[off+7]&255);
            int rcode=flags&15;
            if(rid!=id||(flags&0x8000)==0||rcode!=0||answers<1)
                throw new StageException("پاسخ UDP بین‌المللی DNS",new IOException("DNS response invalid or no answer"));
            return Math.max(1,(System.nanoTime()-started)/1000000);
        }catch(StageException e){throw e;}
        catch(Exception e){throw new StageException("تست UDP واقعی SOCKS5",e);}
        finally{
            activeSockets.remove(control);
            if(udp!=null)udp.close();
            try{control.close();}catch(Exception ignored){}
        }
    }

    private byte[] buildDnsAQuery()throws IOException{
        int id=new java.security.SecureRandom().nextInt(65536);
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        b.write((id>>8)&255);b.write(id&255);b.write(1);b.write(0);
        b.write(0);b.write(1);b.write(0);b.write(0);b.write(0);b.write(0);b.write(0);b.write(0);
        for(String label:"example.com".split("\\.")){byte[] part=label.getBytes("US-ASCII");b.write(part.length);b.write(part);}
        b.write(0);b.write(0);b.write(1);b.write(0);b.write(1);
        return b.toByteArray();
    }

    private int udpPayloadOffset(byte[] packet,int length)throws IOException{
        if(length<10||packet[0]!=0||packet[1]!=0||packet[2]!=0)throw new IOException("Invalid SOCKS5 UDP header");
        int atyp=packet[3]&255;
        if(atyp==1)return 10;
        if(atyp==4)return 22;
        if(atyp==3){int n=packet[4]&255;return 7+n;}
        throw new IOException("Unknown SOCKS5 UDP address type");
    }

    private long testTargetWithRetry(ProxyItem p,int version,String host,String path,int expectedStatus,String expectedBody)throws Exception{
        Exception first=null;
        try{return version==5?testSocks5Target(p,host,path,expectedStatus,expectedBody):testSocks4Mode(p,host,path,version==41,expectedStatus,expectedBody);}
        catch(Exception e){first=e;}
        if(stopRequested)throw new IOException("Scan stopped");
        try{return version==5?testSocks5Target(p,host,path,expectedStatus,expectedBody):testSocks4Mode(p,host,path,version==41,expectedStatus,expectedBody);}
        catch(Exception retry){retry.addSuppressed(first);throw retry;}
    }

    private long testSocks5Target(ProxyItem p,String host,String path,int expectedStatus,String expectedBody)throws Exception{
        Exception domainFailure=null;
        try{return testSocks5TargetMode(p,host,path,true,expectedStatus,expectedBody);}
        catch(Exception e){domainFailure=e;}
        if(stopRequested)throw new IOException("Scan stopped",domainFailure);
        try{return testSocks5TargetMode(p,host,path,false,expectedStatus,expectedBody);}
        catch(Exception ipFailure){ipFailure.addSuppressed(domainFailure);throw ipFailure;}
    }

    private long testSocks5TargetMode(ProxyItem p,String host,String path,boolean remoteDns,int expectedStatus,String expectedBody)throws Exception{
        Socket raw=new Socket();activeSockets.add(raw);
        long start=System.nanoTime();
        try{
            try{raw.connect(new InetSocketAddress(p.host,p.port),3000);}catch(Exception e){throw new StageException("اتصال TCP به پروکسی",e);}
            raw.setSoTimeout(5000);
            try{socks5(raw,p,host,remoteDns);}catch(Exception e){
                String m=e.getMessage()==null?"":e.getMessage().toLowerCase(Locale.ROOT);
                String stage=m.contains("auth")||m.contains("credentials")?"احراز هویت SOCKS5":
                        (m.contains("negotiation")?"مذاکره SOCKS5":"درخواست CONNECT در SOCKS5");
                throw new StageException(stage,e);
            }
            sendAndVerifyUrlTest(raw,host,path,expectedStatus,expectedBody);
            return Math.max(1,(System.nanoTime()-start)/1000000);
        }finally{activeSockets.remove(raw);try{raw.close();}catch(Exception ignored){}}
    }

    private long testSocks4Mode(ProxyItem p,String host,String path,boolean remoteDns,int expectedStatus,String expectedBody)throws Exception{
        Socket raw=new Socket();activeSockets.add(raw);
        long start=System.nanoTime();
        try{
            try{raw.connect(new InetSocketAddress(p.host,p.port),3000);}catch(Exception e){throw new StageException("اتصال TCP به پروکسی",e);}
            raw.setSoTimeout(4000);
            try{socks4(raw,p,host,remoteDns);}catch(Exception e){
                String m=e.getMessage()==null?"":e.getMessage().toLowerCase(Locale.ROOT);
                String stage=(e instanceof UnknownHostException||m.contains("no ipv4"))?"DNS محلی مقصد (SOCKS4)":
                        (remoteDns?"پاسخ CONNECT در SOCKS4a":"پاسخ CONNECT در SOCKS4");
                throw new StageException(stage,e);
            }
            sendAndVerifyUrlTest(raw,host,path,expectedStatus,expectedBody);
            return Math.max(1,(System.nanoTime()-start)/1000000);
        }finally{activeSockets.remove(raw);try{raw.close();}catch(Exception ignored){}}
    }

    private void sendAndVerifyUrlTest(Socket raw,String host,String path,int expectedStatus,String expectedBody)throws Exception{
        SSLSocket ssl=null;
        try{
            SSLSocketFactory factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
            ssl=(SSLSocket)factory.createSocket(raw,host,TEST_PORT,true);
            ssl.setSoTimeout(5000);
            SSLParameters parameters=ssl.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            ssl.setSSLParameters(parameters);
            try{ssl.startHandshake();}catch(Exception e){throw new StageException("TLS handshake / گواهی مقصد",e);}

            try{
                OutputStream out=ssl.getOutputStream();
                InputStream in=ssl.getInputStream();
                String request="GET "+path+" HTTP/1.1\\r\\n"+
                        "Host: "+host+"\\r\\n"+
                        "User-Agent: OnlySOCKSConverter/1.4.6\\r\\n"+
                        "Accept: */*\\r\\n"+
                        "Accept-Encoding: identity\\r\\n"+
                        "Connection: close\\r\\n"+
                        "\\r\\n";
                out.write(request.getBytes("US-ASCII"));out.flush();

                ByteArrayOutputStream header=new ByteArrayOutputStream();
                int matched=0;
                while(header.size()<16384){
                    int value=in.read();if(value<0)break;header.write(value);
                    if(matched==0&&value=='\\r')matched=1;
                    else if(matched==1&&value=='\\n')matched=2;
                    else if(matched==2&&value=='\\r')matched=3;
                    else if(matched==3&&value=='\\n')matched=4;
                    else matched=(value=='\\r')?1:0;
                    if(matched==4)break;
                }
                if(matched!=4)throw new IOException("HTTP GET response headers incomplete");
                String headerText=header.toString("US-ASCII");
                String first=headerText.split("\\r\\n",2)[0];
                if(!first.matches("HTTP/1\\.[01] "+expectedStatus+"(?: .*|)"))
                    throw new IOException("Expected HTTP "+expectedStatus+" from "+host+", got "+first);

                byte[] body=readCompleteHttpBody(in,headerText);
                if(expectedBody!=null&&!expectedBody.isEmpty()){
                    String actual=new String(body,"UTF-8");
                    if(!actual.contains(expectedBody))
                        throw new IOException("Response body validation failed for "+host);
                }
                if(host.equals("www.wikipedia.org")&&body.length<64)
                    throw new IOException("International response body too short");
            }catch(StageException e){throw e;}
            catch(Exception e){throw new StageException("پاسخ HTTPS / انتقال کامل داده",e);}
        }finally{if(ssl!=null)try{ssl.close();}catch(Exception ignored){}}
    }

    private byte[] readCompleteHttpBody(InputStream in,String headers)throws Exception{
        String lower=headers.toLowerCase(Locale.ROOT);
        if(lower.contains("\\r\\ntransfer-encoding:")&&lower.contains("chunked"))
            return readChunkedBody(in);
        int marker=lower.indexOf("\\r\\ncontent-length:");
        if(marker>=0){
            int start=marker+"\\r\\ncontent-length:".length();
            int end=lower.indexOf("\\r\\n",start);
            String value=lower.substring(start,end<0?lower.length():end).trim();
            long length=Long.parseLong(value);
            if(length<0||length>262144)throw new IOException("Invalid HTTP Content-Length");
            byte[] body=new byte[(int)length];
            int offset=0;
            while(offset<body.length){
                int count=in.read(body,offset,body.length-offset);
                if(count<0)throw new EOFException("Incomplete HTTP response body");
                offset+=count;
            }
            return body;
        }
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        byte[] buffer=new byte[1024];
        int count;
        while((count=in.read(buffer))!=-1){
            if(body.size()+count>262144)throw new IOException("HTTP response body exceeds limit");
            body.write(buffer,0,count);
        }
        return body.toByteArray();
    }

    private byte[] readChunkedBody(InputStream in)throws Exception{
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        while(true){
            String line=readHttpLine(in);
            int semicolon=line.indexOf(';');
            String sizeText=(semicolon>=0?line.substring(0,semicolon):line).trim();
            int size=Integer.parseInt(sizeText,16);
            if(size<0||body.size()+size>262144)throw new IOException("Invalid chunked HTTP body size");
            if(size==0){
                while(!readHttpLine(in).isEmpty()){}
                break;
            }
            byte[] chunk=new byte[size];
            int offset=0;
            while(offset<size){
                int count=in.read(chunk,offset,size-offset);
                if(count<0)throw new EOFException("Incomplete HTTP chunk");
                offset+=count;
            }
            body.write(chunk);
            if(in.read()!='\\r'||in.read()!='\\n')throw new IOException("Malformed HTTP chunk terminator");
        }
        return body.toByteArray();
    }

    private String readHttpLine(InputStream in)throws Exception{
        ByteArrayOutputStream line=new ByteArrayOutputStream();
        int previous=-1;
        while(line.size()<8192){
            int value=in.read();
            if(value<0)throw new EOFException("Unexpected end of HTTP chunk header");
            if(previous=='\\r'&&value=='\\n'){
                byte[] bytes=line.toByteArray();
                return new String(bytes,0,Math.max(0,bytes.length-1),"US-ASCII");
            }
            line.write(value);
            previous=value;
        }
        throw new IOException("HTTP line too long");
    }

    private void socks5(Socket s,ProxyItem p,String targetHost,boolean remoteDns)throws Exception{
        InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();
        String[] a=p.userInfo==null?new String[0]:p.userInfo.split(":",2);
        // A URI such as socks://username@host:port means username with an
        // empty password, not anonymous access. Offer both methods so the
        // server can select NO AUTH or RFC 1929 username/password.
        boolean hasUser=p.userInfo!=null&&!p.userInfo.isEmpty();
        if(hasUser) out.write(new byte[]{5,2,0,2});
        else out.write(new byte[]{5,1,0});
        out.flush();
        int ver=in.read(),method=in.read();
        if(ver!=5||method==255||method<0||(method!=0&&method!=2)||(!hasUser&&method!=0))
            throw new IOException("SOCKS5 negotiation failed: method "+method);
        if(method==2){
            byte[] u=a[0].getBytes("UTF-8"),pw=(a.length>1?a[1]:"").getBytes("UTF-8");
            if(u.length>255||pw.length>255)throw new IOException("Invalid credentials");
            out.write(1);out.write(u.length);out.write(u);out.write(pw.length);out.write(pw);out.flush();
            int authVer=in.read(),authStatus=in.read();
            if(authVer!=1||authStatus!=0)throw new IOException("SOCKS5 auth failed");
        }
        if(remoteDns){
            byte[] host=targetHost.getBytes("US-ASCII");
            if(host.length==0||host.length>255)throw new IOException("Invalid SOCKS5 domain length");
            out.write(new byte[]{5,1,0,3,(byte)host.length});out.write(host);
        }else{
            InetAddress resolved=null;
            for(InetAddress address:InetAddress.getAllByName(targetHost)){
                if(address instanceof Inet4Address){resolved=address;break;}
            }
            if(resolved==null)throw new UnknownHostException("No IPv4 address for SOCKS5 local-DNS fallback");
            out.write(new byte[]{5,1,0,1});out.write(resolved.getAddress());
        }
        out.write(new byte[]{1,(byte)187});out.flush();
        int rv=in.read(),rep=in.read(),rsv=in.read(),atyp=in.read();
        if(rv!=5||rsv!=0)throw new IOException("SOCKS5 malformed CONNECT response");
        if(rep!=0)throw new IOException("SOCKS5 CONNECT failed: "+rep);
        if(atyp==1)readFully(in,4);
        else if(atyp==3){int len=in.read();if(len<0)throw new IOException("SOCKS5 bad address");readFully(in,len);}
        else if(atyp==4)readFully(in,16);
        else throw new IOException("SOCKS5 invalid address type");
        readFully(in,2);
    }

    private void socks4(Socket s,ProxyItem p,String targetHost,boolean remoteDns)throws Exception{
        OutputStream out=s.getOutputStream();InputStream in=s.getInputStream();
        out.write(4);out.write(1);out.write(1);out.write(187); // CONNECT international HTTPS target:443
        if(remoteDns){
            // SOCKS4a: 0.0.0.1 followed by USERID and the domain name.
            out.write(new byte[]{0,0,0,1});
            String userId=p.userInfo==null?"":p.userInfo.split(":",2)[0];
            out.write(userId.getBytes("ISO-8859-1"));out.write(0);
            out.write(targetHost.getBytes("US-ASCII"));out.write(0);
        }else{
            InetAddress target=null;
            for(InetAddress address:InetAddress.getAllByName(targetHost)){
                if(address instanceof Inet4Address){target=address;break;}
            }
            if(target==null)throw new IOException("No IPv4 address for URL test");
            out.write(target.getAddress());
            String userId=p.userInfo==null?"":p.userInfo.split(":",2)[0];
            out.write(userId.getBytes("ISO-8859-1"));out.write(0);
        }
        out.flush();
        byte[] reply=new byte[8];readFully(in,reply);
        int code=reply[1]&0xff;
        if(reply[0]!=0||code!=90)throw new IOException((remoteDns?"SOCKS4a":"SOCKS4")+" CONNECT failed: "+code);
    }

    private void readFully(InputStream in,int count)throws IOException{
        byte[] b=new byte[count];readFully(in,b);
    }
    private void readFully(InputStream in,byte[] b)throws IOException{
        int off=0;while(off<b.length){int n=in.read(b,off,b.length-off);if(n<0)throw new EOFException("Unexpected end of proxy response");off+=n;}
    }

    private static class ProxyItem{String host,userInfo;int port,version;ProxyItem(String h,int p,int v,String u){host=h;port=p;version=v;userInfo=u;}}
    private static class TestTask{final ProxyItem proxy;final int version;TestTask(ProxyItem p,int v){proxy=p;version=v;}String key(){return proxy.host+":"+proxy.port+":"+version+":"+proxy.userInfo;}}
    @Override protected void onDestroy(){stopRequested=true;for(Socket s:activeSockets){try{s.close();}catch(Exception ignored){}}ExecutorService p=workerPool;if(p!=null)p.shutdownNow();super.onDestroy();}
}