package cn.shike.focus;

import android.Manifest;
import android.app.*;
import android.content.pm.PackageManager;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.net.Uri;
import android.provider.Settings;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String[] tabs = {"首页","打卡","统计","成长","我的"};
    private String tab="首页";
    private JSONObject data;
    private LinearLayout body;
    private static final int INK = 0xff171a1f;
    private static final int MUTED = 0xff526078;
    private static final int BLUE = 0xff3656e4;
    private static final int TINT = 0xffedf1ff;
    private static final int MINT = 0xffdaf7ec;
    private TextView clock;
    private FocusDial dial;
    private FocusOverview overview;
    private boolean monthly;
    private int periodOffset;
    private int calendarOffset;
    private boolean historyOpen;
    private int historyLimit = 30;
    private LocalDate reportDay;
    private static final int EXPORT_BACKUP = 30;
    private static final int IMPORT_BACKUP = 31;
    private int selected = FocusBackup.DEFAULT_SECONDS;
    private boolean backupBusy;
    private boolean shortTest;
    private String recordId;
    private String habitId;
    private LocalDate renderedDate;
    private AlertDialog habitDialog;

    private LocalDate localToday() {
        String override = getPackageName().contains(".acceptance")
                ? getIntent().getStringExtra("habit_date") : null;
        return override == null ? LocalDate.now() : LocalDate.parse(override);
    }
    private final BroadcastReceiver recordUpdates = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            data = FocusAlarm.load(MainActivity.this);
            render();
        }
    };

    private final Runnable tick=new Runnable(){
        public void run() {
            JSONObject active = session();
            if (active != null && !active.optBoolean("paused") && remaining() == 0) {
                settleIfDue();
                render();
            } else if (renderedDate != null && !renderedDate.equals(localToday()) && habitDialog == null) {
                render();
            } else if (clock != null) {
                updateDial();
            }
            handler.postDelayed(this, 250);
        }
    };
    private void put(JSONObject object, String key, Object value) {
        FocusAlarm.put(object, key, value);
    }
    private void save() { FocusAlarm.save(this, data); }
    public void onCreate(Bundle b){
        super.onCreate(b);
        shortTest = getPackageName().contains(".acceptance") && getIntent().getBooleanExtra("acceptance", false);
        data = FocusAlarm.load(this);
        selected = data.optInt("durationSeconds", FocusBackup.DEFAULT_SECONDS);
        if (b == null) {
            openRecord(getIntent());
        } else {
            tab = b.getString("tab", "首页");
            selected = b.getInt("seconds", selected);
            recordId = b.getString("recordId");
            habitId = b.getString("habitId");
            monthly = b.getBoolean("monthly");
            periodOffset = b.getInt("periodOffset");
            calendarOffset = b.getInt("calendarOffset");
            historyOpen = b.getBoolean("historyOpen");
            historyLimit = b.getInt("historyLimit", 30);
            String day = b.getString("reportDay");
            reportDay = day == null ? null : LocalDate.parse(day);
        }
        getWindow().setStatusBarColor(0xfff7f9fc);
        getWindow().setNavigationBarColor(0xffffffff);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        render();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("tab", tab);
        state.putInt("seconds", selected);
        state.putString("recordId", recordId);
        state.putString("habitId", habitId);
        state.putBoolean("monthly", monthly);
        state.putInt("periodOffset", periodOffset);
        state.putInt("calendarOffset", calendarOffset);
        state.putBoolean("historyOpen", historyOpen);
        state.putInt("historyLimit", historyLimit);
        if (reportDay != null) state.putString("reportDay", reportDay.toString());
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        data = FocusAlarm.load(this);
        openRecord(intent);
        render();
    }
    private void openRecord(Intent intent) {
        recordId = intent.getStringExtra(FocusAlarm.RECORD_ID);
        if (recordId != null) {
            tab = "统计";
            reportDay = null;
        }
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
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(INK);
        view.setPadding(0, dp(7), 0, dp(7));
        body.addView(view);
        return view;
    }

    private Button control(String name, Runnable action, boolean primary) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(name);
        view.setTextColor(primary ? 0xffffffff : BLUE);
        view.setBackground(surface(primary ? BLUE : TINT, 12));
        view.setMinHeight(dp(48));
        view.setPadding(dp(10), dp(6), dp(10), dp(6));
        view.setOnClickListener(ignored -> action.run());
        return view;
    }

    private void button(String name, Runnable action) { addButton(name, action, false); }

    private void addButton(String name, Runnable action, boolean primary) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        body.addView(control(name, action, primary), params);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private void rowControl(LinearLayout row, String name, Runnable action, boolean selected, boolean enabled) {
        Button view = control(name, action, selected);
        view.setEnabled(enabled);
        if (!enabled) view.setAlpha(.48f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMargins(dp(3), dp(3), dp(3), dp(6));
        row.addView(view, params);
    }

    private String durationText(long duration) {
        long seconds = (duration + 999) / 1000;
        long hours = seconds / 3600;
        return (hours == 0 ? "" : hours + " 小时 ") + (seconds / 60 % 60) + " 分 " + (seconds % 60) + " 秒";
    }

    private void todaySummary() {
        FocusOverview.Totals totals = overview.day(localToday()).totals;
        label("今日专注 " + format(totals.duration) + "　完成 " + totals.completed + " 次", 19);
    }

    private void updateDial() {
        long left = remaining();
        JSONObject active = session();
        float progress = active == null ? 1 : Math.min(1, (float) left / Math.max(1, active.optLong("target")));
        dial.setProgress(progress);
        String text = format(left);
        if (!text.contentEquals(clock.getText())) clock.setText(text);
    }

    private void showDial() {
        FrameLayout frame = new FrameLayout(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(200), dp(200));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.setMargins(0, dp(11), 0, dp(15));
        body.addView(frame, params);
        dial = new FocusDial(this);
        frame.addView(dial, new FrameLayout.LayoutParams(-1, -1));
        clock = new TextView(this);
        clock.setGravity(Gravity.CENTER);
        clock.setTextColor(INK);
        clock.setTextSize(43);
        clock.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        frame.addView(clock, new FrameLayout.LayoutParams(-1, -1));
        updateDial();
    }
    private void home(){
        JSONObject s=session();String task=data.optString("task","机器学习复习");
        if(s==null){
            button("当前任务 · "+task,()->new AlertDialog.Builder(this).setTitle("选择任务").setItems(new String[]{"机器学习复习","阅读","自由专注"},(dlg,i)->{put(data,"task",new String[]{"机器学习复习","阅读","自由专注"}[i]);save();render();}).show());
            button("时长 · " + format(selected * 1000L), this::chooseDuration);
        }else label(s.optString("task")+" · "+(s.optBoolean("paused")?"已暂停":"正在专注"),18);
        showDial();
        addButton(s==null?"开始专注":s.optBoolean("paused")?"继续专注":"暂停",this::toggle,true);
        if(s!=null)button("提前结束",()->new AlertDialog.Builder(this).setMessage("保存已专注的时间并结束？").setNegativeButton("取消",null).setPositiveButton("结束",(dlg,i)->{if(!settleIfDue())interruptSession();render();}).show());
        todaySummary();
        button("查看统计", () -> selectTab("统计"));
        habitsOverview(false);
    }

    private void openHabit(String id) {
        tab = "打卡";
        recordId = null;
        habitId = id;
        render();
    }

    private void habitsOverview(boolean full) {
        Habits habits = new Habits(data);
        LocalDate date = localToday();
        List<JSONObject> active = habits.list(false);
        int done = 0;
        for (JSONObject habit : active) {
            if (habits.completed(habit, date)) done++;
        }
        label("今日已完成 " + done + "/" + active.size() + " 项", 20);
        if (full) {
            label("今日习惯", 18);
            addButton("新建习惯", () -> editHabit(null, ""), true);
        }
        int visible = full ? active.size() : Math.min(3, active.size());
        for (int i = 0; i < visible; i++) {
            JSONObject habit = active.get(i);
            habitCheckButton(habits, habit, date);
            if (full) button(habit.optString("name") + " · 详情", () -> openHabit(habit.optString("id")));
        }
        if (!full) button("全部习惯", () -> openHabit(null));
        if (full) {
            List<JSONObject> archived = habits.list(true);
            if (!archived.isEmpty()) label("已归档", 18);
            for (JSONObject habit : archived) {
                button(habit.optString("name") + " · 已归档", () -> openHabit(habit.optString("id")));
            }
        }
    }

    private void habitCheckButton(Habits habits, JSONObject habit, LocalDate date) {
        String id = habit.optString("id");
        boolean completed = habits.completed(habit, date);
        button(habit.optString("name") + (completed ? " · 撤销打卡" : " · 打卡"), () -> {
            data = FocusAlarm.load(this);
            Habits current = new Habits(data);
            current.toggle(current.get(id), localToday());
            save();
            render();
        });
    }

    private void editHabit(String id, String name) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("习惯名称");
        input.setText(name);
        input.setSelection(name.length());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(id == null ? "新建习惯" : "重命名习惯")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", null)
                .create();
        habitDialog = dialog;
        dialog.setOnDismissListener(ignored -> habitDialog = null);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String updated = input.getText().toString().trim();
            if (updated.isEmpty()) {
                input.setError("请输入习惯名称");
                return;
            }
            data = FocusAlarm.load(this);
            Habits habits = new Habits(data);
            if (id == null) habits.create(updated);
            else put(habits.get(id), "name", updated);
            save();
            dialog.dismiss();
            render();
        });
    }

    private void habitDetails() {
        Habits habits = new Habits(data);
        JSONObject habit = habits.get(habitId);
        if (habit == null) {
            habitsOverview(true);
            return;
        }
        String name = habit.optString("name");
        LocalDate date = localToday();
        label(name, 23);
        if (habit.optBoolean("archived")) {
            label("已归档", 17);
        } else {
            label("连续 " + habits.streak(habit, date) + " 天", 19);
            habitCheckButton(habits, habit, date);
            button("重命名", () -> editHabit(habitId, name));
            button("归档习惯", () -> {
                String id = habitId;
                new AlertDialog.Builder(this).setTitle("归档「" + name + "」？")
                        .setMessage("归档后从今日目标移除，历史打卡仍可查看。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("归档", (dialog, which) -> {
                            data = FocusAlarm.load(this);
                            put(new Habits(data).get(id), "archived", true);
                            save();
                            openHabit(null);
                        }).show();
            });
        }
        label("打卡历史", 18);
        List<String> history = habits.history(habit);
        if (history.isEmpty()) label("暂无打卡记录", 16);
        for (String day : history) label(day + " · 已打卡", 16);
        button("返回习惯列表", () -> openHabit(null));
    }
    private void changePeriod(boolean month) {
        if (monthly == month) return;
        monthly = month;
        periodOffset = 0;
        render();
    }

    private void movePeriod(int change) {
        periodOffset += change;
        render();
    }

    private void stats() {
        LocalDate today = localToday();
        LocalDate first = monthly
                ? today.withDayOfMonth(1).plusMonths(periodOffset)
                : today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(periodOffset);
        LocalDate end = monthly ? first.plusMonths(1) : first.plusWeeks(1);
        LinearLayout modes = row();
        rowControl(modes, "周统计", () -> changePeriod(false), !monthly, true);
        rowControl(modes, "月统计", () -> changePeriod(true), monthly, true);
        LinearLayout periods = row();
        rowControl(periods, monthly ? "上个月" : "上一周", () -> movePeriod(-1), false, true);
        rowControl(periods, monthly ? "下个月" : "下一周", () -> movePeriod(1), false, periodOffset < 0);
        label(first + " 至 " + end.minusDays(1), 16).setTextColor(MUTED);
        showTotals(overview.between(first, end));
        label(monthly ? "每日专注趋势 · 按 7 天分组" : "每日专注趋势", 18);
        trend(first, end);
        label("日期明细", 18);
        boolean found = false;
        for (LocalDate date = end.minusDays(1); !date.isBefore(first); date = date.minusDays(1)) {
            FocusOverview.Day day = overview.day(date);
            if (!day.sessions.isEmpty() || day.totals.checkIns > 0) {
                LocalDate selectedDate = date;
                button(date + " · " + durationText(day.totals.duration) + " · 打卡 " + day.totals.checkIns + " 次",
                        () -> showDay(selectedDate));
                found = true;
            }
        }
        if (!found) label("这一段时间还没有记录", 15).setTextColor(MUTED);
    }

    private void showTotals(FocusOverview.Totals totals) {
        TextView duration = label("专注时长 " + durationText(totals.duration), 23);
        duration.setTypeface(Typeface.DEFAULT_BOLD);
        label("完成专注 " + totals.completed + " 次 · 习惯打卡 " + totals.checkIns + " 次", 15)
                .setTextColor(MUTED);
    }

    private void trend(LocalDate first, LocalDate end) {
        int step = monthly ? 7 : 1;
        List<Long> durations = new ArrayList<>();
        List<String> captions = new ArrayList<>();
        long highest = 1;
        for (LocalDate start = first; start.isBefore(end); start = start.plusDays(step)) {
            LocalDate stop = start.plusDays(step);
            if (stop.isAfter(end)) stop = end;
            long duration = overview.between(start, stop).duration;
            durations.add(duration);
            highest = Math.max(highest, duration);
            captions.add(monthly ? start.getDayOfMonth() + "–" + stop.minusDays(1).getDayOfMonth()
                    : weekdays()[start.getDayOfWeek().getValue() - 1]);
        }
        LinearLayout chart = row();
        chart.setBackground(surface(0xffffffff, 16));
        chart.setPadding(dp(8), dp(12), dp(8), dp(8));
        for (int i = 0; i < durations.size(); i++) {
            long duration = durations.get(i);
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setContentDescription(captions.get(i) + " " + durationText(duration));
            column.setFocusable(true);
            chart.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
            FrameLayout track = new FrameLayout(this);
            track.setBackground(surface(TINT, 8));
            column.addView(track, new LinearLayout.LayoutParams(dp(18), dp(86)));
            if (duration > 0) {
                View bar = new View(this);
                bar.setBackground(surface(0xff4b6bfb, 8));
                int height = Math.max(dp(4), (int) Math.round(dp(86) * (double) duration / highest));
                track.addView(bar, new FrameLayout.LayoutParams(-1, height, Gravity.BOTTOM));
            }
            TextView caption = new TextView(this);
            caption.setText(captions.get(i));
            caption.setTextColor(MUTED);
            caption.setTextSize(11);
            caption.setPadding(0, dp(5), 0, 0);
            column.addView(caption);
        }
    }

    private String[] weekdays() { return new String[]{"一", "二", "三", "四", "五", "六", "日"}; }

    private void showDay(LocalDate date) {
        reportDay = date;
        render();
    }

    private void dayDetails() {
        FocusOverview.Day day = overview.day(reportDay);
        label(reportDay + " · 日期明细", 22);
        showTotals(day.totals);
        label("专注记录 " + day.sessions.size() + " 条", 18);
        sessionList(day.sessions, day.sessions.size(), false);
        label("已打卡习惯", 18);
        if (day.habits.isEmpty()) label("当天没有打卡记录", 15).setTextColor(MUTED);
        for (String habit : day.habits) label(habit, 16);
        button("返回" + tab, () -> {
            reportDay = null;
            render();
        });
    }

    private void growth() {
        YearMonth month = YearMonth.from(localToday()).plusMonths(calendarOffset);
        label(month.getYear() + " 年 " + month.getMonthValue() + " 月 · 成长日历", 20);
        LinearLayout controls = row();
        rowControl(controls, "上月日历", () -> { calendarOffset--; render(); }, false, true);
        rowControl(controls, "下月日历", () -> { calendarOffset++; render(); }, false, calendarOffset < 0);
        LinearLayout header = row();
        for (String weekday : weekdays()) header.addView(calendarText(weekday), new LinearLayout.LayoutParams(0, dp(30), 1));
        int leading = month.atDay(1).getDayOfWeek().getValue() - 1;
        int rows = (leading + month.lengthOfMonth() + 6) / 7;
        for (int week = 0; week < rows; week++) {
            LinearLayout days = row();
            for (int slot = 0; slot < 7; slot++) {
                int number = week * 7 + slot - leading + 1;
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(46), 1);
                params.setMargins(dp(2), dp(2), dp(2), dp(2));
                if (number < 1 || number > month.lengthOfMonth()) {
                    days.addView(new View(this), params);
                    continue;
                }
                LocalDate date = month.atDay(number);
                FocusOverview.Totals totals = overview.day(date).totals;
                TextView cell = calendarText(String.valueOf(number));
                cell.setBackground(surface(totals.hasActivity() ? MINT : 0xffffffff, 9));
                if (date.equals(localToday())) cell.setTypeface(Typeface.DEFAULT_BOLD);
                cell.setContentDescription(date + (totals.hasActivity() ? " 有记录" : " 无记录"));
                cell.setEnabled(!date.isAfter(localToday()));
                cell.setFocusable(cell.isEnabled());
                if (cell.isEnabled()) cell.setOnClickListener(view -> showDay(date));
                else cell.setAlpha(.48f);
                days.addView(cell, params);
            }
        }
        label("绿色日期有记录，点击日期查看", 13).setTextColor(MUTED);
        label("成长里程碑", 20);
        FocusOverview.Totals total = overview.all();
        milestone("第一次专注", total.completed, 1, "次");
        milestone("累计专注 10 次", total.completed, 10, "次");
        milestone("累计专注 1 小时", total.duration / 60000, 60, "分钟");
        milestone("累计习惯打卡 10 次", total.checkIns, 10, "次");
    }

    private TextView calendarText(String value) {
        TextView view = new TextView(this);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(INK);
        view.setTextSize(14);
        view.setText(value);
        return view;
    }

    private void milestone(String title, long progress, int goal, String unit) {
        TextView card = label(title + "   " + (progress >= goal ? "已达成" : progress + "/" + goal + " " + unit), 16);
        card.setBackground(surface(progress >= goal ? MINT : 0xffffffff, 12));
        card.setPadding(dp(14), dp(11), dp(14), dp(11));
        ((LinearLayout.LayoutParams) card.getLayoutParams()).bottomMargin = dp(8);
    }

    private void profile() {
        if (historyOpen) {
            label("全部专注记录", 22);
            label("共 " + overview.history.size() + " 条", 15).setTextColor(MUTED);
            sessionList(overview.history, Math.min(historyLimit, overview.history.size()), true);
            if (overview.history.size() > historyLimit) {
                button("加载更多记录", () -> { historyLimit += 30; render(); });
            }
            button("返回我的", () -> { historyOpen = false; render(); });
            return;
        }
        label("本地专注档案", 20);
        showTotals(overview.all());
        addButton("专注历史", () -> { historyOpen = true; historyLimit = 30; render(); }, true);
        label("设置", 20);
        boolean notifications = getSystemService(NotificationManager.class).areNotificationsEnabled();
        button("通知设置 · " + (notifications ? "已允许" : "未允许"), this::notificationSettings);
        label("数据备份", 20);
        label("备份可用于换机，包含专注、打卡和上次专注设置。", 14).setTextColor(MUTED);
        button("导出备份", () -> pickBackup(true));
        button("恢复备份", () -> pickBackup(false));
    }

    private String timestamp(JSONObject record) {
        return Instant.ofEpochMilli(record.optLong("ended")).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private void sessionList(List<JSONObject> sessions, int limit, boolean showDate) {
        if (sessions.isEmpty()) label("没有专注记录", 15).setTextColor(MUTED);
        for (int i = 0; i < limit; i++) {
            JSONObject item = sessions.get(i);
            String status = item.optBoolean("complete") ? "已完成" : "提前结束";
            String text = (showDate ? timestamp(item) + "\n" : "")
                    + item.optString("task") + " · " + format(item.optLong("actual")) + " · " + status;
            button(text, () -> { recordId = item.optString("id"); render(); });
        }
    }

    private void recordDetails() {
        JSONObject record = data.optJSONObject("records").optJSONObject(recordId);
        label("专注记录详情", 25);
        if (record == null) {
            label("这条记录已不可用", 16);
        } else {
            label(record.optString("task"), 20);
            label("专注时长 " + format(record.optLong("actual")), 18);
            label("结束时间 " + timestamp(record), 16);
            label(record.optBoolean("complete") ? "已完成" : "提前结束", 16);
        }
        String source = reportDay != null ? "日期明细" : ("我的".equals(tab) ? "专注历史" : tab);
        button("返回" + source, () -> { recordId = null; render(); });
    }

    private void selectTab(String name) {
        tab = name;
        recordId = null;
        habitId = null;
        reportDay = null;
        historyOpen = false;
        settleIfDue();
        render();
    }

    @Override public void onBackPressed() {
        if (recordId != null) {
            recordId = null;
            render();
        } else if (reportDay != null) {
            reportDay = null;
            render();
        } else if ("打卡".equals(tab) && habitId != null) {
            openHabit(null);
        } else if (historyOpen) {
            historyOpen = false;
            render();
        } else if (!"首页".equals(tab)) {
            selectTab("首页");
        } else {
            super.onBackPressed();
        }
    }

    private void render() {
        renderedDate = localToday();
        clock = null;
        dial = null;
        overview = new FocusOverview(data);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xfff7f9fc);
        setContentView(root);
        ScrollView scroll = new ScrollView(this);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(14), dp(20), dp(20));
        scroll.addView(body);
        label("拾刻  SHIKE", 13).setTextColor(BLUE);
        label(tab, 29).setTypeface(Typeface.DEFAULT_BOLD);
        if (recordId != null) {
            recordDetails();
        } else if (reportDay != null) {
            dayDetails();
        } else {
            switch (tab) {
                case "首页": home(); break;
                case "打卡": if (habitId == null) habitsOverview(true); else habitDetails(); break;
                case "统计": stats(); break;
                case "成长": growth(); break;
                default: profile(); break;
            }
        }

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(0xffffffff);
        nav.setPadding(dp(6), dp(6), dp(6), dp(6));
        root.addView(nav);
        for (String name : tabs) {
            Button view = control(name, () -> selectTab(name), false);
            boolean active = name.equals(tab);
            view.setTextColor(active ? BLUE : MUTED);
            view.setBackground(surface(active ? TINT : 0xffffffff, 11));
            view.setSelected(active);
            view.setPadding(0, 0, 0, 0);
            nav.addView(view, new LinearLayout.LayoutParams(0, dp(50), 1));
        }
    }
    private void chooseDuration() {
        ArrayList<String> names = new ArrayList<>(Arrays.asList("15 分钟", "25 分钟", "45 分钟", "60 分钟", "自定义时长"));
        if (shortTest) names.add("30 秒验收");
        int[] presets = {15, 25, 45, 60};
        new AlertDialog.Builder(this).setTitle("选择时长").setItems(names.toArray(new String[0]), (dialog, index) -> {
            if (index < presets.length) {
                saveDuration(presets[index]);
            } else if (index == presets.length) {
                customDuration();
            } else {
                selected = 30;
                render();
            }
        }).show();
    }

    private void customDuration() {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("分钟");
        input.setText(String.valueOf(data.optInt("durationSeconds", FocusBackup.DEFAULT_SECONDS) / 60));
        input.selectAll();
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("自定义时长")
                .setMessage("输入 1 到 " + FocusBackup.MAX_MINUTES + " 分钟")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存时长", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int minutes;
            try {
                minutes = Integer.parseInt(input.getText().toString().trim());
            } catch (NumberFormatException error) {
                minutes = 0;
            }
            if (minutes < 1 || minutes > FocusBackup.MAX_MINUTES) {
                input.setError("请输入 1 到 " + FocusBackup.MAX_MINUTES + " 的整数");
                return;
            }
            dialog.dismiss();
            saveDuration(minutes);
        });
    }

    private void saveDuration(int minutes) {
        data = FocusAlarm.load(this);
        if (data.optJSONObject("session") != null) return;
        selected = minutes * 60;
        put(data, "durationSeconds", selected);
        save();
        render();
    }

    private void notificationSettings() {
        Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        try {
            startActivity(settings);
        } catch (ActivityNotFoundException error) {
            backupMessage("通知设置", "请从系统设置的应用详情打开拾刻的通知设置。");
        }
    }

    private void backupMessage(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton("知道了", null).show();
    }

    private boolean canRestore() {
        if (settleIfDue()) render();
        if (session() == null) return true;
        backupMessage("专注会话尚未结束", "请结束当前专注，再恢复备份。");
        return false;
    }

    private void pickBackup(boolean export) {
        if (backupBusy || (!export && !canRestore())) return;
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(export ? "application/json" : "*/*");
        if (export) intent.putExtra(Intent.EXTRA_TITLE, "shike-backup-" + LocalDate.now() + ".json");
        try {
            startActivityForResult(intent, export ? EXPORT_BACKUP : IMPORT_BACKUP);
        } catch (ActivityNotFoundException error) {
            backupMessage("无法打开文件选择器", "当前设备没有可用的文件管理器。");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode != EXPORT_BACKUP && requestCode != IMPORT_BACKUP) return;
        if (resultCode != RESULT_OK || result == null || result.getData() == null) return;
        Uri uri = result.getData();
        boolean export = requestCode == EXPORT_BACKUP;
        if (export) settleIfDue();
        JSONObject snapshot = export ? FocusAlarm.load(this) : null;
        backupBusy = true;
        new Thread(() -> {
            FocusBackup.Snapshot imported = null;
            String problem = null;
            try {
                if (export) {
                    byte[] document = FocusBackup.encode(snapshot);
                    try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                        if (output == null) throw new IOException("无法打开目标文件");
                        output.write(document);
                    }
                } else {
                    try (InputStream input = getContentResolver().openInputStream(uri)) {
                        if (input == null) throw new IOException("无法读取备份文件");
                        imported = FocusBackup.decode(input);
                    }
                }
            } catch (JSONException error) {
                problem = "文件内容无效，请选择拾刻导出的备份。";
            } catch (IOException | SecurityException error) {
                problem = "无法读取或写入该文件，请检查文件权限、格式与大小后重试。";
            }
            FocusBackup.Snapshot ready = imported;
            String failure = problem;
            runOnUiThread(() -> {
                backupBusy = false;
                if (isFinishing() || isDestroyed()) return;
                if (failure != null) backupMessage(export ? "导出失败" : "恢复失败", failure);
                else if (export) backupMessage("导出成功", "备份文件已保存到所选位置。");
                else previewRestore(ready);
            });
        }, "shike-backup").start();
    }

    private void previewRestore(FocusBackup.Snapshot snapshot) {
        if (!canRestore()) return;
        new Habits(data);
        int records = data.optJSONObject("records").length();
        int habits = data.optJSONObject("habits").length();
        new AlertDialog.Builder(this).setTitle("恢复预览")
                .setMessage("备份含 " + snapshot.counts() + "。\n\n"
                        + "恢复会替换本机的 " + records + " 条专注记录、" + habits
                        + " 个习惯及其打卡历史，同时恢复上次任务与时长。")
                .setNegativeButton("取消", null)
                .setPositiveButton("确认恢复", (dialog, which) -> restoreBackup(snapshot))
                .show();
    }

    private void restoreBackup(FocusBackup.Snapshot snapshot) {
        if (!canRestore()) return;
        JSONObject previous = data;
        try {
            FocusAlarm.save(this, snapshot.data);
        } catch (IllegalStateException error) {
            getSharedPreferences("focus", 0).edit().putString("state", previous.toString()).apply();
            backupMessage("恢复失败", "设备未能保存备份数据，请检查存储空间后重试。");
            return;
        }
        FocusAlarm.update(this, null);
        data = snapshot.data;
        selected = data.optInt("durationSeconds", FocusBackup.DEFAULT_SECONDS);
        periodOffset = 0;
        calendarOffset = 0;
        selectTab("首页");
        backupMessage("恢复成功", "已恢复 " + snapshot.counts() + "。");
    }
}
