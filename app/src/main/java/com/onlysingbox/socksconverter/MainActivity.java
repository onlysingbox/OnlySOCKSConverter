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
    private final int lavender=0xFFF0E6FA, purple=0xFF8054A6, blueBg=0xFFEAF4FF, blueLine=0xFF69A9F5, purpleBg=0xFFF1E6FA, purpleLine=0xFFAD83D1;
    private EditText input; private LinearLayout output4,output5; private TextView status; private Button startButton,stopButton;
    private volatile boolean stopRequested=false,scanning=false; private volatile ExecutorService workerPool;
    private final Set<Socket> activeSockets=ConcurrentHashMap.newKeySet(); private final Set<String> completedTasks=ConcurrentHashMap.newKeySet();
    private List<ProxyItem> items=new ArrayList<>(); private final List<String> good4=new ArrayList<>(),good5=new ArrayList<>();
    private final ConcurrentHashMap<String,AtomicInteger> failures=new ConcurrentHashMap<>(); private String loadedInput="";

    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(lavender);getWindow().setNavigationBarColor(lavender);getWindow().getDecorView().setSystemUiVisibility( View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);buildUi();}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int c,int s){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(14));if(s!=0)d.setStroke(dp(1),s);return d;}
    private TextView label(String s,int c,int z){TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(z);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(12),dp(8),dp(12),dp(10));root.setBackgroundColor(lavender);setContentView(root);
        TextView title=label("Only SOCKS Converter",0xFF57366F,20);title.setGravity(Gravity.CENTER);root.addView(title,lp(-1,38));
        LinearLayout in=new LinearLayout(this);in.setOrientation(1);in.setPadding(dp(10),dp(8),dp(10),dp(8));in.setBackground(shape(blueBg,blueLine));
        in.addView(label("ورودی SOCKS",0xFF2866A5,15),lp(-1,28));
        input=new EditText(this);input.setGravity(Gravity.TOP|Gravity.START);input.setTextSize(13);input.setHint("IP:PORT یا socks4:// و socks5://\\nهر پروکسی در یک خط");input.setPadding(dp(10),dp(8),dp(10),dp(8));input.setTextColor(0xFF234B78);input.setHintTextColor(0xFF6E91B4);input.setBackground(shape(Color.WHITE,blueLine));input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setSingleLine(false);input.setHorizontallyScrolling(false);input.setVerticalScrollBarEnabled(true);input.setMinLines(5);
        ScrollView inputScroll=new ScrollView(this);inputScroll.setFillViewport(true);inputScroll.setVerticalScrollBarEnabled(true);inputScroll.setSmoothScrollingEnabled(true);inputScroll.setBackground(shape(Color.WHITE,blueLine));input.setBackgroundColor(Color.TRANSPARENT);inputScroll.addView(input,new ScrollView.LayoutParams(-1,-1));in.addView(inputScroll,new LinearLayout.LayoutParams(-1,0,1f));
        input.addTextChangedListener(new TextWatcher(){private boolean formatting=false;public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){}public void afterTextChanged(Editable e){if(formatting)return;String current=e.toString();String formatted=normalizeProxyInput(current);if(!current.equals(formatted)){formatting=true;int cursor=input.getSelectionStart();int newCursor=cursor;if(cursor>0&&cursor<=current.length()){String prefix=current.substring(0,cursor).replaceAll("[\\s,;]+","\\n").replaceAll("\\n+","\\n");newCursor=prefix.length();}input.setText(formatted);input.setSelection(Math.min(newCursor,formatted.length()));formatting=false;}}});
        LinearLayout.LayoutParams inLp=new LinearLayout.LayoutParams(-1,0,0.5f);inLp.bottomMargin=dp(8);root.addView(in,inLp);
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(0);
        Button clear=makeButton("پاک کردن",0xFFD9535D);stopButton=makeButton("توقف",0xFFD99A36);startButton=makeButton("شروع تست",purple);
        buttons.addView(clear,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout.LayoutParams mid=new LinearLayout.LayoutParams(0,dp(48),1);mid.setMargins(dp(6),0,dp(6),0);buttons.addView(stopButton,mid);buttons.addView(startButton,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons,lp(-1,48));
        status=new TextView(this);status.setText("آماده تست | SOCKS4: 0 | SOCKS5: 0");status.setTextColor(0xFF57366F);status.setTextSize(11);status.setGravity(Gravity.CENTER);status.setPadding(dp(2),dp(2),dp(2),dp(2));root.addView(status,lp(-1,26));
        clear.setOnClickListener(v->{if(scanning){Toast.makeText(this,"ابتدا تست را متوقف کنید.",Toast.LENGTH_SHORT).show();return;}input.setText("");resetResults();loadedInput="";status.setText("آماده تست");startButton.setText("شروع تست");});
        stopButton.setOnClickListener(v->{if(scanning){stopRequested=true;stopButton.setEnabled(false);status.setText("در حال توقف...");}});
        startButton.setOnClickListener(v->startOrResume());
        LinearLayout out=new LinearLayout(this);out.setOrientation(1);out.setPadding(dp(8),dp(8),dp(8),dp(8));out.setBackground(shape(purpleBg,purpleLine));
        LinearLayout p4=makeResultPanel("خروجی SOCKS4",0xFFE7F7EF,0xFF55A982,0xFF216B4A,true);
        LinearLayout p5=makeResultPanel("خروجی SOCKS5",0xFFF2E9FC,0xFFAD83D1,0xFF70449A,false);
        out.addView(p4,new LinearLayout.LayoutParams(-1,0,1f));LinearLayout.LayoutParams p5lp=new LinearLayout.LayoutParams(-1,0,1f);out.addView(p5,p5lp);
        LinearLayout.LayoutParams outLp=new LinearLayout.LayoutParams(-1,0,1.5f);outLp.topMargin=dp(8);root.addView(out,outLp);
    }
    private LinearLayout makeResultPanel(String title,int bg,int border,int textColor,boolean is4){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(8),dp(5),dp(8),dp(6));panel.setBackground(shape(bg,border));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label(title,textColor,14),new LinearLayout.LayoutParams(0,dp(28),1));
        TextView copyAll=label("کپی همه",textColor,11);copyAll.setPadding(dp(8),dp(4),dp(4),dp(4));head.addView(copyAll,lp(-2,28));panel.addView(head,lp(-1,28));
        LinearLayout columns=new LinearLayout(this);columns.setGravity(Gravity.CENTER_VERTICAL);columns.setPadding(dp(5),dp(3),dp(5),dp(3));
        addColumn(columns,"IP",1.35f,textColor);addColumn(columns,"Port",0.75f,textColor);addColumn(columns,"Ping",0.85f,textColor);addColumn(columns,"",0.55f,textColor);
        panel.addView(columns,lp(-1,25));
        LinearLayout result=new LinearLayout(this);result.setOrientation(1);result.setPadding(dp(3),dp(3),dp(3),dp(3));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(true);scroll.addView(result,new ScrollView.LayoutParams(-1,-2));panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        if(is4){output4=result;copyAll.setOnClickListener(v->copyAll(good4));}
        else{output5=result;copyAll.setOnClickListener(v->copyAll(good5));}
        showEmpty(result);
        return panel;
    }
    private void addColumn(LinearLayout row,String text,float weight,int color){
        TextView t=label(text,color,10);t.setGravity(Gravity.CENTER);row.addView(t,new LinearLayout.LayoutParams(0,dp(22),weight));
    }
    private void showEmpty(LinearLayout box){
        box.removeAllViews();TextView t=new TextView(this);t.setText("هنوز نتیجه‌ای ثبت نشده است.");t.setTextColor(0xFF777777);t.setTextSize(11);t.setGravity(Gravity.CENTER);box.addView(t,lp(-1,42));
    }
    private void copyAll(List<String> rows){
        StringBuilder s=new StringBuilder();
        synchronized(rows){for(String row:rows){String[] p=row.split("\\|");if(p.length>=2){if(s.length()>0)s.append('\n');s.append(p[0].trim()).append(':').append(p[1].trim());}}}
        if(s.length()>0)copy(s.toString());
    }

        private void renderResults(int version,List<String> rows){
        LinearLayout target=version==4?output4:output5;
        target.removeAllViews();
        synchronized(rows){
            for(String item:rows){
                String[] parts=item.split("\\|");
                if(parts.length<3)continue;
                LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(3),dp(2),dp(3),dp(2));
                line.setBackground(shape(Color.WHITE,version==4?0xFFB5DEC9:0xFFD8C2EB));
                addValue(line,parts[0],1.35f,version==4?0xFF216B4A:0xFF70449A);
                addValue(line,parts[1],0.75f,version==4?0xFF216B4A:0xFF70449A);
                addValue(line,parts[2],0.85f,version==4?0xFF216B4A:0xFF70449A);
                TextView cp=label("کپی",version==4?0xFF216B4A:0xFF70449A,10);cp.setGravity(Gravity.CENTER);cp.setBackground(shape(version==4?0xFFE7F7EF:0xFFF2E9FC,0));line.addView(cp,new LinearLayout.LayoutParams(0,dp(30),0.55f));
                String address=parts[0].trim()+":"+parts[1].trim();cp.setOnClickListener(v->copy(address));
                LinearLayout.LayoutParams rowLp=lp(-1,36);rowLp.bottomMargin=dp(3);target.addView(line,rowLp);
            }
        }
        if(target.getChildCount()==0)showEmpty(target);
    }
    private void addValue(LinearLayout row,String value,float weight,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(10);t.setGravity(Gravity.CENTER);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(t,new LinearLayout.LayoutParams(0,dp(30),weight));
    }
    private Button makeButton(String s,int c){Button b=new Button(this);b.setText(s);b.setTextColor(Color.WHITE);b.setTextSize(12);b.setAllCaps(false);b.setPadding(dp(2),0,dp(2),0);b.setBackground(shape(c,0));return b;}
    private void copy(String s){if(s==null||s.trim().isEmpty())return;ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("SOCKS results",s));Toast.makeText(this,"کپی شد",Toast.LENGTH_SHORT).show();}
    private void resetResults(){
        synchronized(good4){good4.clear();} synchronized(good5){good5.clear();}
        completedTasks.clear();failures.clear();items.clear();showEmpty(output4);showEmpty(output5);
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
        List<TestTask> all=new ArrayList<>();
        for(ProxyItem p:items){if(p.version==0||p.version==4)all.add(new TestTask(p,4));if(p.version==0||p.version==5)all.add(new TestTask(p,5));}
        List<TestTask> pending=new ArrayList<>();for(TestTask t:all)if(!completedTasks.contains(t.key()))pending.add(t);
        if(pending.isEmpty()){Toast.makeText(this,"تست همه پروتکل‌ها تمام شده است.",Toast.LENGTH_LONG).show();return;}
        stopRequested=false;scanning=true;startButton.setEnabled(false);stopButton.setEnabled(true);startButton.setText("در حال تست");
        AtomicInteger cursor=new AtomicInteger(0),finished=new AtomicInteger(0);int total=pending.size();
        int count=Math.min(16,total);workerPool=Executors.newFixedThreadPool(count);ExecutorService pool=workerPool;
        for(int w=0;w<count;w++)pool.execute(()->{
            while(!stopRequested&&!Thread.currentThread().isInterrupted()){
                int i=cursor.getAndIncrement();if(i>=pending.size())break;
                TestTask task=pending.get(i);if(stopRequested)break;
                try{long ms=testWithVersion(task.proxy,task.version);if(!stopRequested){addResult(task.version,task.proxy,ms);completedTasks.add(task.key());}}
                catch(Exception ex){if(!stopRequested){recordFailure(task.version,ex);completedTasks.add(task.key());}}
                int n=finished.incrementAndGet();
                runOnUiThread(()->{if(scanning)status.setText("بررسی: "+n+" از "+total+" | SOCKS4: "+good4.size()+" | SOCKS5: "+good5.size());});
            }
        });
        new Thread(()->{
            try{pool.shutdown();while(!pool.awaitTermination(200,TimeUnit.MILLISECONDS)){if(stopRequested){for(Socket x:activeSockets){try{x.close();}catch(Exception ignored){}}pool.shutdownNow();}}}
            catch(InterruptedException e){Thread.currentThread().interrupt();pool.shutdownNow();}
            runOnUiThread(()->{scanning=false;stopButton.setEnabled(true);startButton.setEnabled(true);
                if(stopRequested){startButton.setText("ادامه تست");status.setText("متوقف شد. موارد ناتمام در ادامه تست می‌شوند.");}
                else{startButton.setText("پایان تست");status.setText("پایان: SOCKS4 "+good4.size()+" | SOCKS5 "+good5.size()+" | خطاهای SOCKS4: "+failureCount(4)+" | خطاهای SOCKS5: "+failureCount(5));}
            });
        },"scan-coordinator").start();
    }
    private void recordFailure(int version,Exception e){
        String m=e.getMessage()==null?"":e.getMessage().toLowerCase(Locale.ROOT);String kind;
        if(e instanceof SocketTimeoutException)kind="timeout";else if(e instanceof ConnectException)kind="connection-refused";
        else if(m.contains("auth"))kind="auth";else if(m.contains("negotiation")||m.contains("protocol"))kind="handshake";else kind="other";
        failures.computeIfAbsent(version+":"+kind,k->new AtomicInteger()).incrementAndGet();
    }
    private int failureCount(int version){int n=0;for(Map.Entry<String,AtomicInteger> e:failures.entrySet())if(e.getKey().startsWith(version+":"))n+=e.getValue().get();return n;}

        private void addResult(int version,ProxyItem p,long ms){
        String row=p.host+"|"+p.port+"|"+ms+" ms";
        List<String> list=version==4?good4:good5;
        synchronized(list){
            list.add(row);
            list.sort(Comparator.comparingLong(x->{try{return Long.parseLong(x.split("\\|")[2].replace(" ms","").trim());}catch(Exception e){return Long.MAX_VALUE;}}));
        }
        runOnUiThread(()->renderResults(version,list));
    }
    private String normalizeProxyInput(String raw){
        if(raw==null)return "";
        String normalized=raw.replaceAll("(?<=\\d)\\\\?n(?=\\d)",System.lineSeparator());
        normalized=normalized.replaceAll("[\\s,;]+",System.lineSeparator());
        return normalized.trim();
    }
    private List<ProxyItem> parseItems(String raw){
        LinkedHashMap<String,ProxyItem> map=new LinkedHashMap<>();
        for(String line:normalizeProxyInput(raw).split("\\r?\\n")){if(line.trim().isEmpty())continue;try{
            String x=line.trim();
            if(x.contains("://")){URI u=new URI(x);String scheme=u.getScheme().toLowerCase(Locale.ROOT);
                if(!scheme.equals("socks4")&&!scheme.equals("socks4a")&&!scheme.equals("socks5")&&!scheme.equals("socks5h")&&!scheme.equals("socks5a"))continue;
                String h=u.getHost();int p=u.getPort();if(h==null||p<1||p>65535)continue;
                int v=(scheme.equals("socks4")||scheme.equals("socks4a"))?4:5;ProxyItem q=new ProxyItem(h,p,v,u.getUserInfo());map.put(h+":"+p+":"+v+":"+q.userInfo,q);
            }else{String[] a=x.split(":");if(a.length!=2)continue;int p=Integer.parseInt(a[1]);if(p<1||p>65535)continue;ProxyItem q=new ProxyItem(a[0],p,0,null);map.put(a[0]+":"+p,q);}
        }catch(Exception ignored){}}
        return new ArrayList<>(map.values());
    }

    
    // NekoBox-style URL test: HTTPS GET through the SOCKS tunnel.
    private static final String TEST_HOST="www.gstatic.com";
    private static final String TEST_PATH="/generate_204";
    private static final int TEST_PORT=443;

    private long testWithVersion(ProxyItem p,int version)throws Exception{
        if(version==4){
            Exception standardError;
            try{return testSocks4Mode(p,false);}catch(Exception e){standardError=e;}
            try{return testSocks4Mode(p,true);}catch(Exception remoteDnsError){
                remoteDnsError.addSuppressed(standardError);
                throw remoteDnsError;
            }
        }
        Socket raw=new Socket();activeSockets.add(raw);
        long start=System.nanoTime();
        try{
            raw.connect(new InetSocketAddress(p.host,p.port),5000);
            raw.setSoTimeout(5000);
            socks5(raw,p);
            sendAndVerifyUrlTest(raw);
            return Math.max(1,(System.nanoTime()-start)/1000000);
        }finally{
            activeSockets.remove(raw);
            try{raw.close();}catch(Exception ignored){}
        }
    }

    private long testSocks4Mode(ProxyItem p,boolean remoteDns)throws Exception{
        Socket raw=new Socket();activeSockets.add(raw);
        long start=System.nanoTime();
        try{
            raw.connect(new InetSocketAddress(p.host,p.port),5000);
            raw.setSoTimeout(5000);
            socks4(raw,p,remoteDns);
            sendAndVerifyUrlTest(raw);
            return Math.max(1,(System.nanoTime()-start)/1000000);
        }finally{
            activeSockets.remove(raw);
            try{raw.close();}catch(Exception ignored){}
        }
    }

    private void sendAndVerifyUrlTest(Socket raw)throws Exception{
        SSLSocket ssl=null;
        try{
            SSLSocketFactory factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
            ssl=(SSLSocket)factory.createSocket(raw,TEST_HOST,TEST_PORT,true);
            ssl.setSoTimeout(5000);
            SSLParameters parameters=ssl.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            ssl.setSSLParameters(parameters);
            ssl.startHandshake();

            OutputStream out=ssl.getOutputStream();
            InputStream in=ssl.getInputStream();
            String request="GET "+TEST_PATH+" HTTP/1.1\r\n"+
                    "Host: "+TEST_HOST+"\r\n"+
                    "User-Agent: Go-http-client/1.1\r\n"+
                    "Accept-Encoding: gzip\r\n"+
                    "Accept: */*\r\n"+
                    "\r\n";
            out.write(request.getBytes("US-ASCII"));out.flush();

            ByteArrayOutputStream header=new ByteArrayOutputStream();
            int matched=0;
            while(header.size()<16384){
                int value=in.read();
                if(value<0)break;
                header.write(value);
                if(matched==0&&value=='\r')matched=1;
                else if(matched==1&&value=='\n')matched=2;
                else if(matched==2&&value=='\r')matched=3;
                else if(matched==3&&value=='\n')matched=4;
                else matched=(value=='\r')?1:0;
                if(matched==4)break;
            }
            if(matched!=4)throw new IOException("URL Test: HTTP response headers incomplete");
            String response=header.toString("US-ASCII");
            String first=response.split("\r\n",2)[0];
            if(!first.matches("HTTP/1\\.[01] [1-5][0-9][0-9](?: .*|)"))
                throw new IOException("URL Test: invalid HTTP response: "+first);
            // Like NekoBox, any valid HTTP response counts as a completed URL test.
        }finally{
            if(ssl!=null){try{ssl.close();}catch(Exception ignored){}}
        }
    }

    private void socks5(Socket s,ProxyItem p)throws Exception{
        InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();
        String[] a=p.userInfo==null?new String[0]:p.userInfo.split(":",2);boolean auth=a.length==2;
        out.write(new byte[]{5,2,0,2});out.flush();
        int ver=in.read(),method=in.read();
        if(ver!=5||method==255||method<0||(method!=0&&method!=2))
            throw new IOException("SOCKS5 negotiation failed");
        if(method==2){
            if(!auth)throw new IOException("SOCKS5 requires username/password");
            byte[] u=a[0].getBytes("UTF-8"),pw=a[1].getBytes("UTF-8");
            if(u.length>255||pw.length>255)throw new IOException("Invalid credentials");
            out.write(1);out.write(u.length);out.write(u);out.write(pw.length);out.write(pw);out.flush();
            if(in.read()!=1||in.read()!=0)throw new IOException("SOCKS5 auth failed");
        }
        byte[] host=TEST_HOST.getBytes("US-ASCII");
        out.write(new byte[]{5,1,0,3,(byte)host.length});out.write(host);
        out.write(new byte[]{1,(byte)187});out.flush();
        int rv=in.read(),rep=in.read(),rsv=in.read(),atyp=in.read();
        if(rv!=5||rep!=0)throw new IOException("SOCKS5 CONNECT failed: "+rep);
        if(atyp==1)readFully(in,4);
        else if(atyp==3){int len=in.read();if(len<0)throw new IOException("SOCKS5 bad address");readFully(in,len);}
        else if(atyp==4)readFully(in,16);
        else throw new IOException("SOCKS5 invalid address type");
        readFully(in,2);
    }

    private void socks4(Socket s,ProxyItem p,boolean remoteDns)throws Exception{
        OutputStream out=s.getOutputStream();InputStream in=s.getInputStream();
        out.write(4);out.write(1);out.write(1);out.write(187); // CONNECT www.gstatic.com:443
        if(remoteDns){
            // SOCKS4a: 0.0.0.1 followed by USERID and the domain name.
            out.write(new byte[]{0,0,0,1});
            String userId=p.userInfo==null?"":p.userInfo.split(":",2)[0];
            out.write(userId.getBytes("ISO-8859-1"));out.write(0);
            out.write(TEST_HOST.getBytes("US-ASCII"));out.write(0);
        }else{
            InetAddress target=null;
            for(InetAddress address:InetAddress.getAllByName(TEST_HOST)){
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