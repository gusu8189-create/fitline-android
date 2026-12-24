package app.fitline.train;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MainActivity extends Activity {
    static final int BG=0xff0e1010,SURFACE=0xff171a19,RAISED=0xff222624,LINE=0xff2d3430,FG=0xfff4f5ef,
        MUTED=0xffa6b0a8,ACC=0xffd9f96f,INK=0xff202611,TEAL=0xff8be2d1;
    static final String[] SPLITS={"推","拉","腿","其他"};
    static final String[][] TEMPLATES={{"器械推胸","坐姿推肩","站姿推举","侧平举","绳索下压"},{"高位下拉","坐姿划船","面拉","二头弯举"},{"深蹲","腿举","罗马尼亚硬拉","腿弯举","提踵"},{"自定义动作"}};
    static final String[] WEEK={"一","二","三","四","五","六","日"};
    static final DateTimeFormatter SHORT=DateTimeFormatter.ofPattern("M月d日",Locale.CHINA);
    final Handler handler=new Handler(Looper.getMainLooper());
    final List<Training.Set> sets=new ArrayList<>();
    final Map<String,String> savedSplits=new HashMap<>();
    SharedPreferences prefs, rest;
    LinearLayout root, body;
    ScrollView scroll;
    LocalDate date=LocalDate.now(), statsEnd=LocalDate.now();
    int tab=0,period=7,graphMetric=0,restPreset=90;
    long shownAt;
    boolean resumed=false, awaitingExact=false, lastNotify, lastExact;
    TextView clockText,timerCaption,miniClock;
    Ring ring;
    final Runnable ticker=new Runnable(){public void run(){
        if(!resumed)return;
        long at=rest.getLong("at",0);
        if(at>0 && at<=SystemClock.elapsedRealtime()){RestAlarm.finish(MainActivity.this,rest.getLong("token",0));show(true);}
        else if(at!=shownAt)show(true);
        else paintClock();
        handler.postDelayed(this,125);
    }};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
        prefs=getSharedPreferences("fitline_training",MODE_PRIVATE);
        rest=RestAlarm.prefs(this);
        int boot=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,-1);
        if(boot>=0 && rest.getInt("boot",boot)!=boot)RestAlarm.cancel(this,0);
        rest.edit().putInt("boot",boot).apply();
        restPreset=prefs.getInt("preset",90);
        RestAlarm.channel(this);
        load();
        if(state!=null){
            tab=state.getInt("tab",0);period=state.getInt("period",7);graphMetric=state.getInt("metric",0);
            date=LocalDate.parse(state.getString("date",date.toString()));
            statsEnd=LocalDate.parse(state.getString("statsEnd",statsEnd.toString()));
        }
        if(getIntent().getBooleanExtra("open_rest",false))tab=1;
        show(false);
    }
    @Override public void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("tab",tab);b.putInt("period",period);b.putInt("metric",graphMetric);
        b.putString("date",date.toString());b.putString("statsEnd",statsEnd.toString());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(intent.getBooleanExtra("open_rest",false)){tab=1;show(false);}
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        boolean exact=RestAlarm.exact(this),notify=notifications();
        long at=rest.getLong("at",0);
        if(awaitingExact && exact && at>SystemClock.elapsedRealtime())RestAlarm.schedule(this,at,rest.getLong("token",0));
        awaitingExact=false;
        if(exact!=lastExact||notify!=lastNotify||at!=shownAt)show(true);
        handler.removeCallbacks(ticker);handler.post(ticker);
    }
    @Override protected void onPause(){resumed=false;handler.removeCallbacks(ticker);super.onPause();}
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] grants){super.onRequestPermissionsResult(req,p,grants);show(true);}
    void load(){
        try {
            JSONArray a=new JSONArray(prefs.getString("sets","[]"));
            for(int i=0;i<a.length();i++){try{
                JSONObject o=a.getJSONObject(i);
                sets.add(new Training.Set(o.getString("id"),o.getString("date"),o.getString("split"),o.getString("exercise"),o.getDouble("kg"),o.getInt("reps"),o.optDouble("rpe",0)));
            }catch(Exception ignored){}}
            JSONObject m=new JSONObject(prefs.getString("splits","{}"));
            Iterator<String> it=m.keys();while(it.hasNext()){String k=it.next();savedSplits.put(k,m.getString(k));}
        } catch(JSONException ignored){}
    }
    boolean save(){
        try{
            JSONArray a=new JSONArray();
            for(Training.Set s:sets)a.put(new JSONObject().put("id",s.id).put("date",s.day).put("split",s.split).put("exercise",s.exercise).put("kg",s.kg).put("reps",s.reps).put("rpe",s.rpe));
            return prefs.edit().putString("sets",a.toString()).putString("splits",new JSONObject(savedSplits).toString()).commit();
        }catch(JSONException e){return false;}
    }
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setFontFeatureSettings("tnum");
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    GradientDrawable bg(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);l.setBaselineAligned(false);return l;}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void push(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    void inline(LinearLayout l,View v,int w,int h){l.addView(v,new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h)));}
    void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    void gap(LinearLayout l,int n){View v=new View(this);if(l.getOrientation()==1)inline(l,v,1,n);else inline(l,v,n,1);}
    void divider(LinearLayout l){View v=new View(this);v.setBackgroundColor(LINE);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    void click(View v,Runnable run){
        v.setOnClickListener(x->{v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);run.run();});v.setFocusable(true);
    }
    TextView button(String label,int fill,int color,Runnable run){
        TextView t=txt(label,14,color,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));pad(t,12,10);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x337b8b76),bg(fill,15,0),bg(0xffffffff,15,0)));
        click(t,run);return t;
    }
    LinearLayout card(int c){LinearLayout l=col();pad(l,16,15);l.setBackground(bg(c,22,c==SURFACE?LINE:0));return l;}
    void title(String eyebrow,String heading,String subtitle){
        TextView e=txt(eyebrow,11,ACC,true);e.setLetterSpacing(.17f);push(body,e);gap(body,3);
        TextView h=txt(heading,34,FG,true);h.setTypeface(Typeface.create("sans-serif-black",0));push(body,h);
        if(subtitle!=null){gap(body,3);push(body,txt(subtitle,13,MUTED,false));}
        gap(body,18);
    }
    void section(String heading,String meta){
        LinearLayout l=row();weight(l,txt(heading,19,FG,true));
        if(meta!=null)inline(l,txt(meta,12,MUTED,false),-2,-2);
        push(body,l);gap(body,9);
    }
    void show(boolean same){
        int y=same && scroll!=null?scroll.getScrollY():0;
        lastExact=RestAlarm.exact(this);lastNotify=notifications();shownAt=rest.getLong("at",0);
        clockText=null;timerCaption=null;miniClock=null;ring=null;
        root=col();root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35){
            root.setOnApplyWindowInsetsListener((v,in)->{
                android.graphics.Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets k=in.getInsets(WindowInsets.Type.ime());
                v.setPadding(a.left,a.top,a.right,Math.max(a.bottom,k.bottom));return in;
            });
        }
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        body=col();body.setPadding(dp(20),dp(16),dp(20),dp(18));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(tab==0)journal();else if(tab==1)timer();else stats();
        if(tab!=1 && (rest.getLong("at",0)>0||rest.getInt("pause",0)>0)){
            miniClock=button("",RAISED,ACC,()->nav(1));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(dp(20),0,dp(20),dp(5));root.addView(miniClock,p);
        }
        divider(root);
        LinearLayout navbar=row();pad(navbar,14,5);navbar.setBackgroundColor(BG);
        String[] names={"记录","计时","趋势"};
        for(int i=0;i<3;i++){
            final int index=i;LinearLayout item=col();item.setGravity(Gravity.CENTER);item.setMinimumHeight(dp(56));
            item.setBackground(bg(i==tab?RAISED:BG,17,0));item.setContentDescription(names[i]);item.setSelected(i==tab);
            inline(item,new NavIcon(i,i==tab?ACC:MUTED),23,23);
            TextView label=txt(names[i],11,i==tab?ACC:MUTED,true);inline(item,label,-2,-2);
            click(item,()->nav(index));weight(navbar,item);if(i<2)gap(navbar,7);
        }
        push(root,navbar);setContentView(root);
        if(y>0)scroll.post(()->scroll.scrollTo(0,y));
        paintClock();
    }
    void nav(int n){if(tab!=n){tab=n;show(false);}}
    String fmt(double d){return String.format(Locale.CHINA,d==Math.rint(d)?"%,.0f":"%,.1f",d);}
    String todayTag(){return date.equals(LocalDate.now())?"今天":"周"+WEEK[date.getDayOfWeek().getValue()-1];}
    String split(){
        String s=savedSplits.get(date.toString());if(s!=null)return s;
        for(int i=sets.size()-1;i>=0;i--)if(sets.get(i).day.equals(date.toString()))return sets.get(i).split;
        return "推";
    }
    void pickDate(LocalDate current,java.util.function.Consumer<LocalDate> action){
        DatePickerDialog d=new DatePickerDialog(this,(v,y,m,n)->action.accept(LocalDate.of(y,m+1,n)),current.getYear(),current.getMonthValue()-1,current.getDayOfMonth());
        d.show();
    }
    void select(LocalDate date){this.date=date;show(false);}
    void journal(){
        title("FITLINE   /   01","训练记录",date.format(SHORT)+" · "+todayTag());
        LinearLayout dateRow=row();weight(dateRow,button("‹  前一天",RAISED,FG,()->select(date.minusDays(1))));
        gap(dateRow,7);weight(dateRow,button("选择日期",RAISED,ACC,()->pickDate(date,this::select)));
        gap(dateRow,7);weight(dateRow,button("后一天  ›",RAISED,FG,()->select(date.plusDays(1))));
        push(body,dateRow);gap(body,8);
        LinearLayout week=row();
        LocalDate monday=date.minusDays(date.getDayOfWeek().getValue()-1);
        for(int i=0;i<7;i++){
            LocalDate day=monday.plusDays(i);boolean selected=day.equals(date),has=false;
            for(Training.Set s:sets)if(s.day.equals(day.toString())){has=true;break;}
            LinearLayout cell=col();cell.setGravity(Gravity.CENTER);pad(cell,1,6);cell.setBackground(bg(selected?ACC:SURFACE,13,0));
            TextView w=txt(WEEK[i],11,selected?INK:MUTED,false);inline(cell,w,-2,-2);
            inline(cell,txt(String.valueOf(day.getDayOfMonth()),16,selected?INK:FG,true),-2,-2);
            TextView dot=txt("●",6,has?(selected?INK:ACC):(selected?ACC:SURFACE),false);inline(cell,dot,-2,-2);
            cell.setContentDescription(day.format(SHORT)+(has?"，已记录":""));cell.setSelected(selected);click(cell,()->select(day));
            weight(week,cell);if(i<6)gap(week,4);
        }
        push(body,week);gap(body,18);
        String s=split();String session=s.equals("其他")?"自定义":s+"日";
        Training.Stats dayStat=Training.between(sets,date,1);
        LinearLayout summary=card(ACC);
        TextView kicker=txt("SESSION LOG    /    "+session,11,INK,true);kicker.setLetterSpacing(.12f);push(summary,kicker);gap(summary,3);
        push(summary,txt(fmt(dayStat.volume)+" kg",30,INK,true));
        push(summary,txt("容量（重量 × 次数）   ·   "+dayStat.sets+" 组   ·   "+dayStat.reps+" 次",12,INK,false));
        push(body,summary);gap(body,14);
        LinearLayout splits=row();for(String x:SPLITS){
            if(splits.getChildCount()>0)gap(splits,7);
            weight(splits,button(x,x.equals(s)?0xff323c24:RAISED,x.equals(s)?ACC:FG,()->{savedSplits.put(date.toString(),x);save();show(true);}));
        }
        push(body,splits);gap(body,15);push(body,button("+   记录一组",ACC,INK,()->edit(null)));gap(body,18);
        section("当天动作",dayStat.sets+" 组");
        LinkedHashMap<String,List<Training.Set>> groups=new LinkedHashMap<>();
        for(Training.Set set:sets)if(set.day.equals(date.toString()))groups.computeIfAbsent(set.exercise,k->new ArrayList<>()).add(set);
        if(groups.isEmpty()){
            LinearLayout empty=card(SURFACE);
            push(empty,txt("还没有记录",16,FG,true));gap(empty,4);
            push(empty,txt("选训练类型，记下第一组。重量可以填 0 来记录自重动作。",13,MUTED,false));
            push(body,empty);return;
        }
        int k=0;for(Map.Entry<String,List<Training.Set>> e:groups.entrySet()){
            LinearLayout stack=card(SURFACE),head=row();weight(head,txt(e.getKey(),18,FG,true));
            inline(head,txt(String.format(Locale.US,"%02d",++k),13,ACC,true),-2,-2);
            push(stack,head);gap(stack,8);
            int j=0;for(Training.Set set:e.getValue()){
                divider(stack);LinearLayout l=row();l.setMinimumHeight(dp(47));int ordinal=++j;
                inline(l,txt("组 "+ordinal,12,MUTED,true),48,-2);
                weight(l,txt(fmt(set.kg)+" kg   ×   "+set.reps+" 次",15,FG,true));
                if(set.rpe>0)inline(l,txt("RPE "+fmt(set.rpe),11,TEAL,false),-2,-2);
                gap(l,10);inline(l,txt("›",19,MUTED,false),-2,-2);l.setContentDescription(e.getKey()+"第"+ordinal+"组，点击编辑");
                click(l,()->edit(set));push(stack,l);
            }
            push(body,stack);gap(body,9);
        }
    }
    EditText field(String hint,String value,int type){
        EditText e=new EditText(this);e.setHint(hint);e.setText(value);e.setTextSize(16);e.setSingleLine(true);e.setInputType(type);
        e.setTextColor(FG);e.setHintTextColor(MUTED);e.setBackground(bg(RAISED,13,LINE));pad(e,12,10);e.setMinHeight(dp(49));return e;
    }
    void labelField(LinearLayout l,String label,View f){
        push(l,txt(label,12,MUTED,true));gap(l,4);push(l,f);gap(l,12);
    }
    int number(){return InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL;}
    void edit(Training.Set old){
        String s=old==null?split():old.split;
        int index=Math.max(0,Arrays.asList(SPLITS).indexOf(s));
        LinearLayout p=col();pad(p,22,9);p.setFocusableInTouchMode(true);
        EditText exercise=field("如：器械推胸",old==null?"":old.exercise,InputType.TYPE_CLASS_TEXT);
        EditText kg=field("0",old==null?"":plain(old.kg),number());
        EditText reps=field("例如 8",old==null?"":""+old.reps,InputType.TYPE_CLASS_NUMBER);
        EditText rpe=field("选填，1–10",old==null||old.rpe==0?"":plain(old.rpe),number());
        labelField(p,"动作",exercise);
        if(old==null){
            TextView choose=button("从"+s+"日动作选取  ▾",RAISED,ACC,()->new AlertDialog.Builder(this).setTitle("选择动作").setItems(TEMPLATES[index],(dialog,which)->{
                String value=TEMPLATES[index][which];if(value.equals("自定义动作")){exercise.requestFocus();return;}
                exercise.setText(value);
                for(int j=sets.size()-1;j>=0;j--){Training.Set prior=sets.get(j);if(prior.exercise.equals(value)&&LocalDate.parse(prior.day).compareTo(date)<=0){kg.setText(plain(prior.kg));reps.setText(""+prior.reps);break;}}
            }).show());
            push(p,choose);gap(p,12);
        }
        LinearLayout line=row(),a=col(),b=col();labelField(a,"重量 (kg)",kg);labelField(b,"重复次数",reps);
        weight(line,a);gap(line,10);weight(line,b);push(p,line);labelField(p,"主观强度 · RPE",rpe);
        CheckBox start=new CheckBox(this);start.setText("保存后开始 "+restPreset+" 秒休息");if(old==null)push(p,start);
        ScrollView sc=new ScrollView(this);sc.addView(p);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(old==null?"记录一组":"编辑记录").setView(sc)
            .setNegativeButton("取消",null).setPositiveButton("保存",null);
        if(old!=null)builder.setNeutralButton("删除",(dialog,which)->new AlertDialog.Builder(this).setTitle("删除这组记录？").setNegativeButton("取消",null)
            .setPositiveButton("删除",(d,w)->{int at=sets.indexOf(old);sets.remove(old);if(!save()){sets.add(at,old);toast("删除未保存");}show(true);}).show());
        AlertDialog dialog=builder.create();dialog.setOnShowListener(x->{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    String w=kg.getText().toString().trim(),rating=rpe.getText().toString().trim(),rv=reps.getText().toString().trim();
                    Training.Set record=new Training.Set(old==null?UUID.randomUUID().toString():old.id,date.toString(),s,exercise.getText().toString(),
                        w.isEmpty()?0:Double.parseDouble(w),Integer.parseInt(rv),rating.isEmpty()?0:Double.parseDouble(rating));
                    if(!rating.isEmpty()&&record.rpe==0){rpe.setError("请填 1–10，或留空");return;}
                    int at=old==null?sets.size():sets.indexOf(old);
                    if(old==null)sets.add(record);else sets.set(at,record);
                    if(!save()){if(old==null)sets.remove(at);else sets.set(at,old);toast("保存失败，请重试");return;}
                    dialog.dismiss();if(start.isChecked()){startTimer(restPreset);tab=1;show(false);} else show(true);
                }catch(IllegalArgumentException e){toast("请输入动作、有效重量和次数；RPE 选填 1–10");}
            });
        });dialog.show();
    }
    String plain(double d){return d==Math.rint(d)?Long.toString((long)d):Double.toString(d);}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    boolean notifications(){
        NotificationManager n=getSystemService(NotificationManager.class);
        NotificationChannel ch=n.getNotificationChannel(RestAlarm.CHANNEL);
        return (Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
            && n.areNotificationsEnabled() && (ch==null||ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    void requestAlerts(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                && (!prefs.getBoolean("asked",false)||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))){
            prefs.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},31);return;
        }
        Intent i=new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,RestAlarm.CHANNEL);
        try{startActivity(i);}catch(ActivityNotFoundException e){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    }
    void exactSettings(){
        if(Build.VERSION.SDK_INT>=31){
            Intent i=new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName()));
            try{awaitingExact=true;startActivity(i);}catch(ActivityNotFoundException e){awaitingExact=false;toast("请到系统设置允许「闹钟和提醒」");}
        }
    }
    void timer(){
        title("FITLINE   /   02","组间计时","休息到点，回来做下一组。");
        LinearLayout hero=card(SURFACE);hero.setGravity(Gravity.CENTER_HORIZONTAL);
        int port=Math.max(180,Math.min(264,getResources().getConfiguration().screenWidthDp-106));
        FrameLayout face=new FrameLayout(this);
        ring=new Ring();face.addView(ring,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout center=col();center.setGravity(Gravity.CENTER);
        timerCaption=txt("",12,MUTED,true);timerCaption.setLetterSpacing(.12f);inline(center,timerCaption,-2,-2);
        clockText=txt("01:30",port<215?49:58,FG,true);clockText.setTypeface(Typeface.create("sans-serif-black",0));inline(center,clockText,-2,-2);
        inline(center,txt("MIN  :  SEC",10,ACC,true),-2,-2);
        face.addView(center,new FrameLayout.LayoutParams(-1,-1));inline(hero,face,port,port);
        gap(hero,10);LinearLayout controls=row();
        int paused=rest.getInt("pause",0);boolean running=rest.getLong("at",0)>0;
        weight(controls,button(running?"暂停":paused>0?"继续":"开始计时",ACC,INK,()->{
            long at=rest.getLong("at",0);
            if(at>0){RestAlarm.cancel(this,Training.secondsLeft(at,SystemClock.elapsedRealtime()));show(true);}
            else if(rest.getInt("pause",0)>0){startTimer(rest.getInt("pause",0),rest.getInt("total",restPreset));show(true);}
            else {startTimer(restPreset);show(true);}
        }));
        gap(controls,8);weight(controls,button("+15 秒",RAISED,FG,()->{
            long at=rest.getLong("at",0);int pause=rest.getInt("pause",0),total=rest.getInt("total",restPreset);
            if(at>0){int left=Training.secondsLeft(at,SystemClock.elapsedRealtime());if(left<=5985)RestAlarm.arm(this,left+15,Math.max(total,left)+15);}
            else if(pause>0&&pause<=5985)rest.edit().putInt("pause",pause+15).putInt("total",Math.max(total,pause)+15).apply();
            else if(pause==0&&restPreset<=5985)setPreset(restPreset+15);
            show(true);
        }));
        push(hero,controls);gap(hero,5);
        push(hero,button("重置",SURFACE,MUTED,()->{RestAlarm.cancel(this,0);show(true);}));
        push(body,hero);gap(body,19);section("时长预设",restPreset+" 秒");
        LinearLayout presets=row();
        for(int n:new int[]{45,60,90,120}){
            if(presets.getChildCount()>0)gap(presets,6);
            weight(presets,button(n+" 秒",restPreset==n?0xff323c24:RAISED,restPreset==n?ACC:FG,()->{setPreset(n);show(true);}));
        }
        push(body,presets);gap(body,7);push(body,button("自定义时长",RAISED,FG,this::customTime));gap(body,17);
        section("后台提醒",notifications()?(RestAlarm.exact(this)?"精确提醒":"可能延迟"):"未开启");
        LinearLayout info=card(SURFACE);
        push(info,txt("切到其他应用或锁屏后，结束时发出系统通知。横幅、声音和振动取决于系统通知设置。",13,MUTED,false));
        gap(info,5);
        push(info,button(notifications()?"通知设置":"开启通知",RAISED,FG,this::requestAlerts));
        if(!RestAlarm.exact(this)){gap(info,6);push(info,button("开启精确提醒",RAISED,ACC,this::exactSettings));}
        push(body,info);
    }
    void setPreset(int n){restPreset=n;prefs.edit().putInt("preset",n).apply();}
    void customTime(){
        EditText e=field("5–6000 秒",""+restPreset,InputType.TYPE_CLASS_NUMBER);
        LinearLayout l=col();pad(l,22,7);labelField(l,"时长（秒）",e);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("自定义时长").setView(l).setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{int s=Integer.parseInt(e.getText().toString());if(s<5||s>6000)throw new NumberFormatException();setPreset(s);d.dismiss();show(true);}
            catch(NumberFormatException ex){e.setError("请填 5–6000 之间的整数");}
        }));d.show();
    }
    void startTimer(int seconds){startTimer(seconds,seconds);}
    void startTimer(int seconds,int total){
        RestAlarm.arm(this,seconds,total);
        if(!notifications()&&Build.VERSION.SDK_INT>=33&&!prefs.getBoolean("asked",false))requestAlerts();
    }
    void paintClock(){
        long at=rest.getLong("at",0);
        int pause=rest.getInt("pause",0);boolean finished=rest.getBoolean("finished",false);
        int left=at>0?Training.secondsLeft(at,SystemClock.elapsedRealtime()):pause>0?pause:finished?0:restPreset;
        int total=(at>0||pause>0)?Math.max(1,rest.getInt("total",restPreset)):Math.max(1,restPreset);
        String s=String.format(Locale.US,"%02d:%02d",left/60,left%60);
        if(clockText!=null&&!s.contentEquals(clockText.getText()))clockText.setText(s);
        String caption=at>0?"休息中":pause>0?"已暂停":finished?"休息结束":"准备开始";
        if(timerCaption!=null&&!caption.contentEquals(timerCaption.getText()))timerCaption.setText(caption);
        if(miniClock!=null){String m=caption+"   "+s+"   ›";if(!m.contentEquals(miniClock.getText()))miniClock.setText(m);}
        if(ring!=null){float f=at>0?(at-SystemClock.elapsedRealtime())/(total*1000f):left/(float)total;ring.progress=Math.max(0,Math.min(1,f));ring.invalidate();}
    }
    void stats(){
        title("FITLINE   /   03","训练趋势","次数、训练日和负荷，分开看。");
        LinearLayout filters=row();
        for(int n:new int[]{7,28,90}){
            if(filters.getChildCount()>0)gap(filters,7);
            weight(filters,button(n+" 天",n==period?ACC:RAISED,n==period?INK:FG,()->{period=n;show(true);}));
        }
        push(body,filters);gap(body,7);
        LocalDate start=statsEnd.minusDays(period-1);
        push(body,button(start.format(SHORT)+"  至  "+statsEnd.format(SHORT)+"   ▾",RAISED,MUTED,()->pickDate(statsEnd,d->{statsEnd=d;show(true);})));
        gap(body,13);
        Training.Stats st=Training.between(sets,statsEnd,period),prev=Training.between(sets,start.minusDays(1),period);
        LinearLayout grid1=row();tile(grid1,"训练日",st.days+"","天");gap(grid1,8);tile(grid1,"训练组数",st.sets+"","组");push(body,grid1);gap(body,8);
        LinearLayout grid2=row();tile(grid2,"动作总次数",fmt(st.reps),"次");gap(grid2,8);tile(grid2,"平均 RPE",st.rated>0?fmt(st.meanRpe):"—",st.rated>0?st.rated+" 组填写":"未填写");push(body,grid2);gap(body,16);
        section("周期趋势",null);
        LinearLayout choose=row();
        weight(choose,button("训练容量",graphMetric==0?0xff323c24:RAISED,graphMetric==0?ACC:FG,()->{graphMetric=0;show(true);}));
        gap(choose,7);
        weight(choose,button("训练组数",graphMetric==1?0xff323c24:RAISED,graphMetric==1?ACC:FG,()->{graphMetric=1;show(true);}));
        push(body,choose);gap(body,8);
        LinearLayout chart=card(SURFACE);
        boolean volume=graphMetric==0;double now=volume?st.volume:st.sets,before=volume?prev.volume:prev.sets;
        push(chart,txt(fmt(now)+(volume?" kg":" 组"),30,FG,true));
        push(chart,txt(before==0?"上个同长度周期无可比数据":String.format(Locale.CHINA,"对比上一周期  %+.0f%%",(now/before-1)*100),12,MUTED,false));
        gap(chart,10);Trend graph=new Trend(st,start,volume);graph.setContentDescription((volume?"按日训练容量":"按日训练组数")+"，本周期 "+fmt(now));inline(chart,graph,-1,151);
        if(st.sets==0){gap(chart,7);push(chart,txt("这个周期还没有训练记录。",13,MUTED,false));}
        push(body,chart);gap(body,13);
        push(body,txt("容量 = 每组重量 × 次数之和，自重动作仍计入组数和次数。RPE 只统计填写过的组，不用容量替代主观强度。",12,MUTED,false));
    }
    void tile(LinearLayout row,String title,String value,String unit){
        LinearLayout c=card(SURFACE);push(c,txt(title,12,MUTED,true));gap(c,2);
        push(c,txt(value,26,FG,true));push(c,txt(unit,11,MUTED,false));weight(row,c);
    }
    final class NavIcon extends View {
        final int type,color;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        NavIcon(int t,int c){super(MainActivity.this);type=t;color=c;}
        @Override protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/24f,getHeight()/24f);p.setColor(color);p.setStrokeWidth(1.65f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
            if(type==0){c.drawRoundRect(5,5,19,20,2,2,p);c.drawLine(8,11,16,11,p);c.drawLine(8,15,14,15,p);c.drawLine(9,3,15,3,p);}
            else if(type==1){c.drawCircle(12,13,7,p);c.drawLine(12,13,12,9,p);c.drawLine(9,3,15,3,p);c.drawLine(18,6,20,8,p);}
            else{c.drawLine(5,19,20,19,p);c.drawLine(7,15,7,12,p);c.drawLine(12,15,12,8,p);c.drawLine(17,15,17,5,p);}
            c.restore();
        }
    }
    final class Ring extends View{
        float progress=1;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Ring(){super(MainActivity.this);}
        @Override protected void onDraw(Canvas c){
            float w=Math.min(getWidth(),getHeight()),m=w*.5f,r=m-dp(14);
            if(r<=0)return;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(LINE);c.drawCircle(m,m,r-dp(13),p);
            p.setStrokeWidth(dp(8));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(RAISED);c.drawCircle(m,m,r,p);
            p.setColor(ACC);if(progress>0)c.drawArc(m-r,m-r,m+r,m+r,-90,progress*360,false,p);
        }
    }
    final class Trend extends View{
        final Training.Stats data;final LocalDate start;final boolean volume;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Trend(Training.Stats d,LocalDate s,boolean v){super(MainActivity.this);data=d;start=s;volume=v;}
        String numberShort(double n){return n>=1000?fmt(n/1000)+"k":fmt(n);}
        @Override protected void onDraw(Canvas c){
            int n=data.daily.length;float left=dp(37),right=getWidth()-dp(3),bottom=getHeight()-dp(23),top=dp(10);
            if(right<=left||bottom<=top)return;
            double max=0;for(int i=0;i<n;i++)max=Math.max(max,volume?data.daily[i]:data.dailySets[i]);
            double step=max>0?Math.pow(10,Math.floor(Math.log10(max))/1.0):1;double cap=Math.max(1,Math.ceil(max/step)*step);
            if(!volume&&cap<3)cap=3;
            p.setTextSize(dp(10));p.setStrokeWidth(dp(1));p.setTextAlign(Paint.Align.LEFT);
            for(int i=0;i<=3;i++){
                float y=bottom-(bottom-top)*i/3f;
                p.setColor(LINE);c.drawLine(left,y,right,y,p);p.setColor(MUTED);if(max>0||i==0)c.drawText(numberShort(max==0?0:cap*i/3),0,y+dp(4),p);
            }
            float lane=(right-left)/n;
            for(int i=0;i<n;i++){
                double value=volume?data.daily[i]:data.dailySets[i];if(value==0)continue;
                float height=Math.max(dp(2),(float)(value/cap)*(bottom-top)),x=left+i*lane+lane*.16f;
                p.setColor(volume?ACC:TEAL);c.drawRoundRect(x,bottom-height,x+lane*.68f,bottom,Math.min(dp(3),lane*.22f),Math.min(dp(3),lane*.22f),p);
            }
            DateTimeFormatter f=DateTimeFormatter.ofPattern("M/d");p.setColor(MUTED);
            c.drawText(start.format(f),left,getHeight()-dp(4),p);
            p.setTextAlign(Paint.Align.CENTER);c.drawText(start.plusDays((n-1)/2).format(f),(left+right)/2,getHeight()-dp(4),p);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText(start.plusDays(n-1).format(f),right,getHeight()-dp(4),p);
        }
    }
}
