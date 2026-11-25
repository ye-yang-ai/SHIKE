package cn.shike.focus;

import android.Manifest;
import android.app.*;
import android.content.pm.PackageManager;
import android.content.*;
import android.graphics.Typeface;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String[] tabs = {"首页","打卡","统计","成长","我的"};
    private String tab="首页";
    private JSONObject data;
    private LinearLayout body;
    private TextView clock;
    private int selected=1500;
    private boolean shortTest;
    private String recordId;
    private final BroadcastReceiver recordUpdates = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            data = FocusAlarm.load(MainActivity.this);
            render();
        }
    };

    private final Runnable tick=new Runnable(){
        public void run(){ if(session()!=null && !session().optBoolean("paused") && remaining()==0){settleIfDue();render();} else if(clock!=null) clock.setText(format(remaining())); handler.postDelayed(this,200); }
    };
    private void put(JSONObject object, String key, Object value) {
        FocusAlarm.put(object, key, value);
    }
    private void save() { FocusAlarm.save(this, data); }
    public void onCreate(Bundle b){
        super.onCreate(b);
        shortTest=getIntent().getBooleanExtra("acceptance",false);
        data = FocusAlarm.load(this);
        if(b!=null){tab=b.getString("tab","首页");selected=b.getInt("seconds",1500);recordId=b.getString("recordId");}
        else openRecord(getIntent());
        getWindow().setStatusBarColor(0xff273459);render();
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("tab",tab);b.putInt("seconds",selected);b.putString("recordId",recordId);}
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        data = FocusAlarm.load(this);
        openRecord(intent);
        render();
    }
    private void openRecord(Intent intent) {
        recordId = intent.getStringExtra(FocusAlarm.RECORD_ID);
        if (recordId != null) tab = "统计";
    }
    @Override protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(FocusAlarm.RECORD_SAVED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(recordUpdates, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(recordUpdates, filter);
        data = FocusAlarm.load(this);
        if (!settleIfDue()) FocusAlarm.update(this, session());
        render();
        handler.post(tick);
    }
    @Override protected void onPause() {
        handler.removeCallbacks(tick);
        unregisterReceiver(recordUpdates);
        super.onPause();
    }
    private JSONObject session(){return data.optJSONObject("session");}
    private long remaining(){
        JSONObject s=session();if(s==null)return selected*1000L;
        if(s.optBoolean("paused"))return s.optLong("left");
        return Math.max(0,s.optLong("deadline")-SystemClock.elapsedRealtime());
    }
    private boolean settleIfDue() {
        // The alarm may have already committed while this activity was visible.
        data = FocusAlarm.load(this);
        return FocusAlarm.settleIfDue(this, data);
    }
    private void interruptSession() {
        JSONObject session = session();
        if (session == null) return;
        put(session, "actual", Math.max(0, session.optLong("target") - remaining()));
        put(session, "ended", System.currentTimeMillis());
        put(session, "complete", false);
        put(data.optJSONObject("records"), session.optString("id"), session);
        put(data, "session", null);
        save();
        FocusAlarm.update(this, null);
    }
    private void toggle(){
        if(settleIfDue()){render();return;}
        JSONObject s=session();
        if(s==null){s=new JSONObject();put(s,"id",UUID.randomUUID().toString());put(s,"target",selected*1000L);put(s,"left",selected*1000L);put(s,"task",data.optString("task","机器学习复习"));put(s,"paused",true);put(data,"session",s);}
        if(s.optBoolean("paused")){
            put(s,"deadline",SystemClock.elapsedRealtime()+s.optLong("left"));
            put(s,"wallEnd",System.currentTimeMillis()+s.optLong("left"));put(s,"paused",false);
        }else{put(s,"left",remaining());put(s,"paused",true);}
        save();
        FocusAlarm.update(this, session());
        render();
        if (Build.VERSION.SDK_INT >= 33 && !session().optBoolean("paused")
                && !getPreferences(0).getBoolean("askedNotifications", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            getPreferences(0).edit().putBoolean("askedNotifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }
    private String format(long ms){long sec=(ms+999)/1000;return String.format(Locale.ROOT,"%02d:%02d",sec/60,sec%60);}
    private String day(long time){return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date(time));}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5);}
    private TextView label(String text,int size){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(0xff1b2743);v.setPadding(0,dp(8),0,dp(8));body.addView(v);return v;
    }
    private void button(String name,Runnable action){
        Button v=new Button(this);v.setText(name);v.setOnClickListener(w->action.run());body.addView(v);
    }
    private void summary(boolean details){
        JSONObject records=data.optJSONObject("records");long total=0;int count=0;
        List<JSONObject> today=new ArrayList<>();
        for(Iterator<String> it=records.keys();it.hasNext();){
            JSONObject r=records.optJSONObject(it.next());if(!day(r.optLong("ended")).equals(day(System.currentTimeMillis())))continue;
            total+=r.optLong("actual");if(r.optBoolean("complete"))count++;today.add(r);
        }
        label("今日专注 "+format(total)+"　完成 "+count+" 次",20);
        if(details){label("今日记录 "+today.size()+" 条",17);today.sort((a,b)->Long.compare(b.optLong("ended"),a.optLong("ended")));
            for(JSONObject r:today)label(r.optString("task")+"　"+format(r.optLong("actual"))+"　"+(r.optBoolean("complete")?"已完成":"提前结束"),16);}
    }
    private void home(){
        JSONObject s=session();String task=data.optString("task","机器学习复习");
        if(s==null){
            button("当前任务 · "+task,()->new AlertDialog.Builder(this).setTitle("选择任务").setItems(new String[]{"机器学习复习","阅读","自由专注"},(dlg,i)->{put(data,"task",new String[]{"机器学习复习","阅读","自由专注"}[i]);save();render();}).show());
            button("时长 · "+format(selected*1000L),()->new AlertDialog.Builder(this).setTitle("选择时长").setItems(shortTest?new String[]{"25 分钟","45 分钟","30 秒验收"}:new String[]{"25 分钟","45 分钟"},(dlg,i)->{selected=new int[]{1500,2700,30}[i];render();}).show());
        }else label(s.optString("task")+" · "+(s.optBoolean("paused")?"已暂停":"正在专注"),18);
        clock=label(format(remaining()),54);clock.setGravity(Gravity.CENTER);clock.setTypeface(Typeface.MONOSPACE);
        button(s==null?"开始专注":s.optBoolean("paused")?"继续专注":"暂停",this::toggle);
        if(s!=null)button("提前结束",()->new AlertDialog.Builder(this).setMessage("保存已专注的时间并结束？").setNegativeButton("取消",null).setPositiveButton("结束",(dlg,i)->{if(!settleIfDue())interruptSession();render();}).show());
        summary(false);
    }
    private void recordDetails() {
        JSONObject record = data.optJSONObject("records").optJSONObject(recordId);
        label("专注记录详情", 25);
        if (record == null) {
            label("这条记录已不可用", 16);
        } else {
            label(record.optString("task"), 20);
            label("专注时长 " + format(record.optLong("actual")), 18);
            label(record.optBoolean("complete") ? "已完成" : "提前结束", 16);
        }
        button("返回统计", () -> { recordId = null; render(); });
    }
    @Override public void onBackPressed() {
        if (recordId != null) {
            recordId = null;
            render();
        } else super.onBackPressed();
    }
    private void render(){
        clock=null;LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xfff7f9fc);setContentView(root);
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(20),dp(20),dp(20),dp(20));scroll.addView(body);
        label("拾刻  SHIKE",14);label(tab,28).setTypeface(Typeface.DEFAULT_BOLD);
        switch(tab){
            case "首页":home();break;
            case "打卡":String key="read:"+day(System.currentTimeMillis());label("今日习惯",18);button(data.optBoolean(key)?"阅读 · 已打卡":"阅读 · 打卡",()->{put(data,key,!data.optBoolean(key));save();render();});break;
            case "统计":if(recordId!=null)recordDetails();else summary(true);break;
            case "成长":label("今天的投入",18);summary(false);break;
            default:label("本地专注档案",18);summary(true);
        }
        LinearLayout nav=new LinearLayout(this);root.addView(nav);
        for(String name:tabs){Button v=new Button(this);v.setText(name);v.setPadding(0,0,0,0);v.setTextColor(name.equals(tab)?0xff405bd9:0xff525d70);nav.addView(v,new LinearLayout.LayoutParams(0,dp(56),1));v.setOnClickListener(w->{tab=name;recordId=null;settleIfDue();render();});}
    }
}
