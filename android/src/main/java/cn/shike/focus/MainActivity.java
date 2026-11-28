package cn.shike.focus;

import android.Manifest;
import cn.shike.focus.ui.ShikeArt;
import cn.shike.focus.ui.ShikeArt.Icon;
import cn.shike.focus.ui.TrendChart;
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
    private static final int GREEN = 0xff117c68;
    private static final int MINT = 0xffdaf7ec;
    private TextView clock;
    private FocusDial dial;
    private FocusOverview overview;
    private int statSpan;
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
    private boolean taskListOpen;
    private TextView miniTimer;
    private LocalDate renderedDate;
    private Dialog habitDialog;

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
            if (miniTimer != null) miniTimer.setText(format(remaining()) + "   ›");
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
            taskListOpen = b.getBoolean("taskListOpen");
            habitId = b.getString("habitId");
            statSpan = b.getInt("statSpan");
            periodOffset = b.getInt("periodOffset");
            calendarOffset = b.getInt("calendarOffset");
            historyOpen = b.getBoolean("historyOpen");
            historyLimit = b.getInt("historyLimit", 30);
            String day = b.getString("reportDay");
            reportDay = day == null ? null : LocalDate.parse(day);
        }
        getWindow().setStatusBarColor(0xffeef3ff);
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
        state.putBoolean("taskListOpen", taskListOpen);
        state.putString("habitId", habitId);
        state.putInt("statSpan", statSpan);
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
        if (recordId != null || intent.getBooleanExtra("restFinished", false)) {
            taskListOpen = false;
            tab = recordId == null ? "首页" : "统计";
            habitId = null;
            historyOpen = false;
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
    private void toggle() {
        if (settleIfDue()) {
            render();
            return;
        }
        JSONObject active = session();
        if (active == null) {
            active = newSession(selected, false);
            put(data, "restFinished", null);
        }
        if (active.optBoolean("paused")) {
            resumeTimer(active);
        } else {
            put(active, "left", remaining());
            put(active, "paused", true);
        }
        saveTimer(active);
    }

    private void resumeTimer(JSONObject active) {
        long left = active.optLong("left");
        put(active, "deadline", SystemClock.elapsedRealtime() + left);
        put(active, "wallEnd", System.currentTimeMillis() + left);
        put(active, "paused", false);
    }

    private void saveTimer(JSONObject active) {
        save();
        FocusAlarm.update(this, active);
        render();
        if (Build.VERSION.SDK_INT >= 33 && !active.optBoolean("paused")
                && !getPreferences(0).getBoolean("askedNotifications", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            getPreferences(0).edit().putBoolean("askedNotifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }
    private JSONObject newSession(int seconds, boolean rest) {
        JSONObject s = new JSONObject();
        put(s, "id", UUID.randomUUID().toString());
        put(s, "target", seconds * 1000L);
        put(s, "left", seconds * 1000L);
        put(s, "paused", true);
        put(s, "rest", rest);
        put(s, "task", data.optString("task", FocusTasks.FREE));
        put(data, "session", s);
        return s;
    }

    private void startRest() {
        data = FocusAlarm.load(this);
        if (session() != null) { render(); return; }
        JSONObject rest = newSession(5 * 60, true);
        resumeTimer(rest);
        saveTimer(rest);
    }

    private void finishRest() {
        data = FocusAlarm.load(this);
        if (session() != null && session().optBoolean("rest")) {
            put(data, "session", null);
            put(data, "restFinished", true);
            save();
            FocusAlarm.update(this, null);
        }
        render();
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
        view.setStateListAnimator(null);
        view.setMinHeight(dp(48));
        view.setPadding(dp(10), dp(6), dp(10), dp(6));
        clickable(view, action);
        return view;
    }

    private void button(String name, Runnable action) { addButton(name, action, false); }

    private void addButton(String name, Runnable action, boolean primary) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        body.addView(control(name, action, primary), params);
    }

    private String durationText(long duration) {
        long seconds = (duration + 999) / 1000;
        long hours = seconds / 3600;
        return (hours == 0 ? "" : hours + " 小时 ") + (seconds / 60 % 60) + " 分 " + (seconds % 60) + " 秒";
    }

    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(view);
        return view;
    }

    private LinearLayout stack() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout horizontal(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private void weight(LinearLayout row, View view) {
        row.addView(view, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void gap(LinearLayout parent, int size) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(size)));
    }

    private void line(LinearLayout parent) {
        View rule = new View(this);
        rule.setBackgroundColor(0xffeef1f6);
        parent.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void clickable(View view, Runnable action) {
        view.setForeground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x184b6bfb), null, surface(0xffffffff, 12)));
        view.setFocusable(true);
        view.setOnClickListener(ignored -> action.run());
    }

    private LinearLayout card(LinearLayout parent, int color, int inset) {
        LinearLayout box = stack();
        GradientDrawable panel = surface(color, 12);
        panel.setStroke(dp(1), 0xffe5ebf6);
        box.setBackground(panel);
        box.setElevation(dp(1));
        box.setPadding(dp(inset), dp(inset), dp(inset), dp(inset));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(9);
        parent.addView(box, params);
        return box;
    }

    private void heading(LinearLayout box, String title, String action, Runnable click) {
        LinearLayout row = horizontal(box);
        LinearLayout left = stack();
        weight(row, left);
        text(left, title, 16, INK, true);
        if (action != null) {
            TextView link = text(row, action, 12, MUTED, false);
            link.setGravity(Gravity.CENTER);
            link.setMinHeight(dp(40));
            link.setPadding(dp(8), 0, 0, 0);
            if (click != null) clickable(link, click);
        }
        gap(box, 5);
    }

    private ShikeArt icon(Icon glyph, int color) { return new ShikeArt(this, glyph, color); }

    private void glyph(LinearLayout parent, Icon glyph, int color, int size) {
        parent.addView(icon(glyph, color), new LinearLayout.LayoutParams(dp(size), dp(size)));
    }

    private void mark(LinearLayout parent, Icon glyph, int color, int background, int size) {
        FrameLayout chip = new FrameLayout(this);
        chip.setBackground(surface(background, size / 3));
        int iconSize = dp(Math.round(size * .56f));
        chip.addView(icon(glyph, color), new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(size), dp(size));
        params.rightMargin = dp(8);
        parent.addView(chip, params);
    }

    private void iconAction(LinearLayout parent, Icon glyph, String name, Runnable action) {
        FrameLayout touch = new FrameLayout(this);
        touch.setContentDescription(name);
        touch.addView(icon(glyph, INK), new FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER));
        parent.addView(touch, new LinearLayout.LayoutParams(dp(48), dp(48)));
        clickable(touch, action);
    }

    private void pageTitle(String title, String subtitle) {
        text(body, title, 26, INK, true);
        if (subtitle != null) text(body, subtitle, 13, MUTED, false);
        gap(body, 14);
    }

    private String shortDuration(long duration) {
        long seconds = (duration + 999) / 1000;
        long minutes = seconds / 60;
        if (minutes >= 60) return String.format(Locale.ROOT, "%.1f 小时", seconds / 3600d);
        return minutes == 0 ? seconds + " 秒" : minutes + " 分 " + seconds % 60 + " 秒";
    }

    private void overviewTile(LinearLayout row, Icon glyph, String title, String value, boolean mint, Runnable action) {
        LinearLayout tile = stack();
        tile.setBackground(surface(mint ? 0xffedf9f4 : 0xfff1f5ff, 10));
        tile.setPadding(dp(7), dp(8), dp(4), dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMargins(dp(2), 0, dp(2), 0);
        row.addView(tile, params);
        glyph(tile, glyph, mint ? GREEN : BLUE, 17);
        gap(tile, 4);
        text(tile, title, 10, MUTED, false);
        text(tile, value, 13, INK, true);
        tile.setContentDescription(title + "，" + value + "，查看详情");
        clickable(tile, action);
    }

    private int completedHabits(Habits habits, List<JSONObject> active, LocalDate date) {
        int count = 0;
        for (JSONObject habit : active) if (habits.completed(habit, date)) count++;
        return count;
    }

    private int longestActiveStreak(Habits habits, List<JSONObject> active, LocalDate date) {
        int longest = 0;
        for (JSONObject habit : active) longest = Math.max(longest, habits.streak(habit, date));
        return longest;
    }

    private void streakTitle(LinearLayout parent, String label, int days, int color) {
        String prefix = label + " ";
        String count = Integer.toString(days);
        android.text.SpannableString title = new android.text.SpannableString(prefix + count + " 天");
        int end = prefix.length() + count.length();
        title.setSpan(new android.text.style.ForegroundColorSpan(color), prefix.length(), end, 0);
        title.setSpan(new android.text.style.RelativeSizeSpan(1.35f), prefix.length(), end, 0);
        text(parent, "", 19, INK, true).setText(title);
    }

    private void updateDial() {
        long left = remaining();
        JSONObject active = session();
        float progress = active == null ? 1f : Math.min(1, (float) left / Math.max(1, active.optLong("target")));
        dial.setProgress(progress);
        String value = format(left);
        if (!value.contentEquals(clock.getText())) clock.setText(value);
    }

    private void showDial(JSONObject active) {
        FrameLayout frame = new FrameLayout(this);
        int diameter = Math.min(dp(248), Math.round(getResources().getDisplayMetrics().widthPixels * .56f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(diameter, diameter);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.setMargins(0, 0, 0, dp(10));
        body.addView(frame, params);
        dial = new FocusDial(this);
        frame.addView(dial, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout center = stack();
        center.setGravity(Gravity.CENTER);
        center.setPadding(0, dp(16), 0, 0);
        frame.addView(center, new FrameLayout.LayoutParams(-1, -1));
        clock = text(center, "", 44, INK, true);
        clock.setFontFeatureSettings("tnum");
        clock.setGravity(Gravity.CENTER);
        clock.setMaxLines(1);
        boolean rest = active != null && active.optBoolean("rest");
        String state = active == null ? "准备专注" : active.optBoolean("paused") ? "已暂停" : rest ? "正在休息" : "正在专注";
        text(center, state, 12, MUTED, false).setGravity(Gravity.CENTER);
        gap(center, 9);
        String action = active == null ? "开始专注" : active.optBoolean("paused") ? (rest ? "继续休息" : "继续专注") : "暂停";
        LinearLayout start = new LinearLayout(this);
        start.setGravity(Gravity.CENTER);
        GradientDrawable blue = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff557fff, 0xff294fe5});
        blue.setCornerRadius(dp(26));
        start.setBackground(blue);
        start.setElevation(dp(2));
        FrameLayout actionIcon = new FrameLayout(this);
        actionIcon.setBackground(surface(0x35ffffff, 12));
        actionIcon.addView(icon("暂停".equals(action) ? Icon.PAUSE : Icon.PLAY, 0xffffffff),
                new FrameLayout.LayoutParams(dp(12), dp(12), Gravity.CENTER));
        start.addView(actionIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView caption = text(start, action, 14, 0xffffffff, true);
        caption.setPadding(dp(5), 0, 0, 0);
        FrameLayout touch = new FrameLayout(this);
        touch.addView(start, new FrameLayout.LayoutParams(-1, dp(40), Gravity.CENTER));
        center.addView(touch, new LinearLayout.LayoutParams(dp(128), dp(48)));
        touch.setContentDescription(action);
        clickable(touch, this::toggle);
        updateDial();
    }

    private void home() {
        LocalDate date = localToday();
        pageTitle(date.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE)), null);
        JSONObject active = session();
        String task = active == null ? data.optString("task", FocusTasks.FREE) : active.optString("task");
        LinearLayout taskCard = card(body, 0xffffffff, 9);
        taskCard.setPadding(dp(9), dp(2), dp(9), dp(2));
        LinearLayout taskRow = horizontal(taskCard);
        LinearLayout taskControl = new LinearLayout(this);
        taskControl.setGravity(Gravity.CENTER_VERTICAL);
        weight(taskRow, taskControl);
        boolean rest = active != null && active.optBoolean("rest");
        TextView key = text(taskControl, active == null ? "选择待办 ›" : rest ? "休息中" : "当前任务", 12, MUTED, false);
        key.setPadding(dp(3), 0, dp(8), 0);
        TextView taskName = text(taskControl, task, 15, INK, true);
        taskName.setMaxLines(1);
        taskName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        taskControl.setMinimumHeight(dp(48));
        if (active == null) clickable(taskControl, this::chooseTask);
        String duration = active == null ? (selected == 30 ? "30 秒" : selected / 60 + " 分钟")
                : shortDuration(active.optLong("target"));
        TextView timeChip = text(taskRow, duration + (active == null ? "  ›" : ""), 12, GREEN, true);
        timeChip.setGravity(Gravity.CENTER);
        timeChip.setMinHeight(dp(48));
        timeChip.setPadding(dp(10), 0, dp(10), 0);
        timeChip.setBackground(surface(0xffe9f8f1, 18));
        if (active == null) {
            timeChip.setContentDescription("选择时长，当前 " + duration);
            clickable(timeChip, this::chooseDuration);
        }
        if (active != null) {
            LinearLayout endTouch = new LinearLayout(this);
            endTouch.setGravity(Gravity.CENTER);
            endTouch.setMinimumHeight(dp(48));
            endTouch.setPadding(dp(6), 0, 0, 0);
            taskRow.addView(endTouch);
            String endAction = rest ? "结束休息" : "提前结束";
            TextView end = text(endTouch, endAction, 12, 0xff6d5260, true);
            GradientDrawable endChip = surface(0xfffaf4f5, 12);
            endChip.setStroke(dp(1), 0xffeadbe0);
            end.setBackground(endChip);
            end.setPadding(dp(10), dp(6), dp(10), dp(6));
            endTouch.setContentDescription(endAction);
            end.setGravity(Gravity.CENTER);
            clickable(endTouch, () -> { if (rest) finishRest(); else confirmEnd(active); });
        }
        if (active == null && data.optBoolean("restFinished"))
            text(body, "休息结束，可以开始下一轮了", 14, GREEN, true).setGravity(Gravity.CENTER);
        showDial(active);
        if (active == null) {
            List<JSONObject> recent = overview.day(date).sessions;
            if (!recent.isEmpty()) {
                JSONObject last = recent.get(0);
                LinearLayout result = card(body, 0xfff2faf6, 12);
                heading(result, last.optBoolean("complete") ? "本轮专注已完成" : "提前结束 · 已保存",
                        "查看记录  ›", () -> { recordId = last.optString("id"); render(); });
                text(result, last.optString("task") + " · " + durationText(last.optLong("actual"))
                        + " · " + timestamp(last).substring(11), 14, INK, false);
                if (last.optBoolean("complete") && !data.optBoolean("restFinished")) {
                    gap(result, 8);
                    result.addView(control("休息 5 分钟", this::startRest, false));
                }
            }
            LinearLayout tasks = card(body, 0xffffffff, 12);
            JSONObject items = FocusTasks.list(data);
            List<String> pending = new ArrayList<>();
            for (Iterator<String> names = items.keys(); names.hasNext();) {
                String name = names.next();
                if (!items.optBoolean(name)) pending.add(name);
            }
            heading(tasks, "我的待办 · " + pending.size() + " 项待做", "查看全部  ›", this::chooseTask);
            for (String name : pending.subList(0, Math.min(2, pending.size()))) {
                LinearLayout row = horizontal(tasks);
                mark(row, Icon.BOOK, BLUE, TINT, 30);
                LinearLayout caption = stack();
                weight(row, caption);
                TextView title = text(caption, name, 15, INK, true);
                title.setMaxLines(2);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                iconAction(row, Icon.PLAY, "开始专注：" + name, () -> selectTask(name, true));
            }
            tasks.addView(control("＋ 新建待办", this::createTask, false));
        }


        Habits habits = new Habits(data);
        List<JSONObject> current = habits.list(false);
        FocusOverview.Totals today = overview.day(date).totals;
        LinearLayout summary = card(body, 0xffffffff, 10);
        heading(summary, "今日概览", "查看今日  ›", () -> showDay(date));
        LinearLayout tiles = horizontal(summary);
        overviewTile(tiles, Icon.CLOCK, "今日专注", shortDuration(today.duration), false, () -> showDay(date));
        overviewTile(tiles, Icon.TARGET, "专注次数", today.completed + " 次", true, () -> showDay(date));
        overviewTile(tiles, Icon.CHECK, "打卡完成", completedHabits(habits, current, date) + "/" + current.size() + " 项", false, () -> selectTab("打卡"));
        overviewTile(tiles, Icon.FLAME, "连续打卡", longestActiveStreak(habits, current, date) + " 天", true, () -> showStreaks(habits, current, date));
        LinearLayout checkIns = card(body, 0xffffffff, 10);
        heading(checkIns, "今日打卡", "全部习惯  ›", () -> openHabit(null));
        if (current.isEmpty()) text(checkIns, "暂无习惯", 13, MUTED, false);
        for (int i = 0; i < Math.min(3, current.size()); i++) {
            habitRow(checkIns, habits, current.get(i), date);
        }
    }

    private void chooseTask() {
        taskListOpen = true;
        render();
    }

    private void createTask() {
        Modal modal = new Modal("新建待办", Icon.PLUS, BLUE, TINT);
        EditText input = modal.field("待办名称", "例如，读完第三章");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        modal.show("取消", "保存并选用", () -> {
            String name = input.getText().toString().trim();
            data = FocusAlarm.load(this);
            JSONObject items = FocusTasks.list(data);
            if (name.isEmpty() || items.has(name) || FocusTasks.FREE.equals(name)) {
                input.setError(name.isEmpty() ? "请输入待办名称" : "名称已存在，请换一个");
                return;
            }
            if (session() == null) {
                put(items, name, false);
                selectTask(name, false);
            }
            modal.dialog.dismiss();
        });
    }

    private void selectTask(String name, boolean start) {
        put(data, "task", name);
        save();
        taskListOpen = false;
        if (start) toggle(); else render();
    }

    private void taskList() {
        JSONObject items = FocusTasks.list(data);
        pageTitle("我的待办", null);
        addButton("＋ 新建待办", this::createTask, true);
        for (boolean done : new boolean[]{false, true}) {
            LinearLayout group = card(body, 0xffffffff, 12);
            heading(group, done ? "已完成" : "待做", null, null);
            int count = 0;
            List<String> names = new ArrayList<>();
            items.keys().forEachRemaining(names::add);
            for (String name : names) {
                if (items.optBoolean(name) != done) continue;
                count++;
                LinearLayout row = horizontal(group);
                CheckBox check = new CheckBox(this);
                check.setChecked(done);
                check.setMinWidth(dp(48));
                check.setMinHeight(dp(48));
                check.setContentDescription((done ? "恢复待办 " : "完成待办 ") + name);
                row.addView(check);
                check.setOnClickListener(v -> {
                    put(FocusTasks.list(data), name, !done);
                    if (!done && name.equals(data.optString("task"))) put(data, "task", FocusTasks.FREE);
                    save();
                    render();
                });
                LinearLayout content = stack();
                weight(row, content);
                text(content, name, 16, done ? MUTED : INK, !done);
                if (!done) {
                    content.setGravity(Gravity.CENTER_VERTICAL);
                    content.setMinimumHeight(dp(48));
                    text(content, name.equals(data.optString("task")) ? "当前选用" : "选用待办", 12, BLUE, false);
                    clickable(content, () -> selectTask(name, false));
                    iconAction(row, Icon.PLAY, "开始专注：" + name, () -> selectTask(name, true));
                }
                line(group);
            }
            if (count == 0) text(group, done ? "完成的待办会出现在这里" : "添加一件今天想完成的事", 14, MUTED, false);
        }
        button("选用自由专注", () -> selectTask(FocusTasks.FREE, false));
    }

    private void openHabit(String id) {
        tab = "打卡";
        recordId = null;
        reportDay = null;
        historyOpen = false;
        habitId = id;
        render();
    }

    private Icon habitIcon(String name) {
        switch (name.trim()) {
            case "阅读": return Icon.BOOK;
            case "背单词": return Icon.VOCABULARY;
            case "晚间拉伸": return Icon.STRETCH;
            case "喝水": return Icon.WATER;
            case "早睡打卡": return Icon.MOON;
            default: return Icon.CHECK;
        }
    }

    private void habitRow(LinearLayout card, Habits habits, JSONObject habit, LocalDate date) {
        String id = habit.optString("id");
        String name = habit.optString("name");
        boolean done = habits.completed(habit, date);
        LinearLayout row = horizontal(card);
        row.setMinimumHeight(dp(50));
        row.setPadding(dp(5), dp(3), dp(5), dp(3));
        if (done) row.setBackground(surface(0xffeffaf5, 9));
        Icon symbol = habitIcon(name);
        mark(row, symbol, symbol == Icon.STRETCH ? GREEN : BLUE, symbol == Icon.STRETCH ? MINT : TINT, 32);
        LinearLayout nameBox = stack();
        nameBox.setGravity(Gravity.CENTER_VERTICAL);
        nameBox.setMinimumHeight(dp(48));
        weight(row, nameBox);
        TextView title = text(nameBox, name, 14, INK, true);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text(nameBox, "每日一次", 11, MUTED, false);
        row.setContentDescription(name + " · 详情");
        clickable(row, () -> openHabit(id));

        LinearLayout status = new LinearLayout(this);
        status.setMinimumHeight(dp(48));
        status.setGravity(Gravity.CENTER);
        row.addView(status);
        TextView state = text(status, done ? "✓ 已完成" : "○ 未开始", 12, done ? GREEN : MUTED, false);
        if (done) state.setBackground(surface(MINT, 14));
        state.setGravity(Gravity.CENTER);
        state.setPadding(dp(8), dp(3), dp(8), dp(3));
        status.setContentDescription(name + (done ? " · 撤销打卡" : " · 打卡"));
        clickable(status, () -> toggleHabit(id));
        line(card);
    }

    private void showStreaks(Habits habits, List<JSONObject> active, LocalDate date) {
        Modal modal = new Modal("连续打卡明细", Icon.FLAME, GREEN, MINT);
        text(modal.content, "连续天数取当前习惯中最长的一项。", 14, MUTED, false);
        if (active.isEmpty()) text(modal.content, "暂无进行中的习惯", 15, INK, false);
        for (JSONObject habit : active) {
            gap(modal.content, 8);
            text(modal.content, habit.optString("name") + " · " + habits.streak(habit, date) + " 天", 16, INK, true);
        }
        modal.show(null, "知道了", modal.dialog::dismiss);
    }

    private void habitsOverview() {
        pageTitle("打卡", "养成今天的好习惯");
        Habits habits = new Habits(data);
        LocalDate date = localToday();
        List<JSONObject> active = habits.list(false);
        int done = completedHabits(habits, active, date);
        LinearLayout hero = card(body, 0xffeaf8f6, 14);
        LinearLayout heroRow = horizontal(hero);
        mark(heroRow, Icon.FLAME, GREEN, MINT, 49);
        LinearLayout heroText = stack();
        weight(heroRow, heroText);
        streakTitle(heroText, "连续打卡", longestActiveStreak(habits, active, date), GREEN);
        text(heroText, "今日已完成 " + done + " / " + active.size() + " 项", 12, MUTED, false);

        clickable(hero, () -> showStreaks(habits, active, date));
        LinearLayout week = card(body, 0xffffffff, 10);
        LinearLayout weekRow = horizontal(week);
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int day = 0; day < 7; day++) {
            LocalDate item = monday.plusDays(day);
            boolean checked = overview.day(item).totals.checkIns > 0 && !item.isAfter(date);
            LinearLayout column = stack();
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            weight(weekRow, column);
            text(column, weekdays()[day], 11, MUTED, false);
            gap(column, 4);
            TextView mark = text(column, String.valueOf(item.getDayOfMonth()), 14, item.equals(date) ? 0xffffffff : checked ? GREEN : MUTED, true);
            mark.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(30)));
            mark.setGravity(Gravity.CENTER);
            mark.setBackground(surface(item.equals(date) ? BLUE : checked ? MINT : 0xfff4f6fb, 15));
            column.setMinimumHeight(dp(52));
            if (checked) {
                View dot = new View(this);
                dot.setBackground(surface(GREEN, 2));
                column.addView(dot, new LinearLayout.LayoutParams(dp(4), dp(4)));
            }
            column.setContentDescription(item + (checked ? " 有打卡" : " 无打卡") + "，查看日期明细");
            clickable(column, () -> showDay(item));
        }

        LinearLayout today = card(body, 0xffffffff, 10);
        heading(today, "今日习惯", "完成 " + done + "/" + active.size() + " 项", null);
        if (active.isEmpty()) text(today, "还没有习惯，创建一个每日目标。", 13, MUTED, false);
        for (JSONObject habit : active) habitRow(today, habits, habit, date);

        LinearLayout allHabits = card(body, 0xffffffff, 10);
        heading(allHabits, "全部习惯", "共 " + active.size() + " 个", null);
        for (JSONObject habit : active) {
            menuRow(allHabits, habitIcon(habit.optString("name")), habit.optString("name"), "查看历史或管理习惯", BLUE,
                    () -> openHabit(habit.optString("id")));
        }
        for (JSONObject habit : habits.list(true)) {
            menuRow(allHabits, Icon.BACKUP, habit.optString("name"), "已归档 · 可查看历史", MUTED,
                    () -> openHabit(habit.optString("id")));
        }
        Button create = control("＋  新建习惯", () -> editHabit(null, ""), false);
        allHabits.addView(create, new LinearLayout.LayoutParams(-1, -2));
    }

    private void habitCheckButton(Habits habits, JSONObject habit, LocalDate date) {
        button(habit.optString("name") + (habits.completed(habit, date) ? " · 撤销打卡" : " · 打卡"),
                () -> toggleHabit(habit.optString("id")));
    }

    private void toggleHabit(String id) {
        data = FocusAlarm.load(this);
        Habits current = new Habits(data);
        JSONObject habit = current.get(id);
        if (habit == null || habit.optBoolean("archived")) return;
        current.toggle(habit, localToday());
        save();
        render();
    }

    private final class Modal {
        final Dialog dialog = new Dialog(MainActivity.this);
        final LinearLayout content = stack();

        Modal(String title, Icon symbol, int accent, int tint) {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setTitle(title);
            LinearLayout panel = stack();
            panel.setBackground(surface(0xffffffff, 24));
            panel.setClipToOutline(true);
            ScrollView scroll = new ScrollView(MainActivity.this);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(panel);
            dialog.setContentView(scroll);

            FrameLayout header = new FrameLayout(MainActivity.this);
            panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
            ImageView hills = illustration(R.drawable.header_hills);
            hills.setScaleType(ImageView.ScaleType.CENTER_CROP);
            header.addView(hills, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout heading = stack();
            heading.setPadding(dp(22), dp(20), dp(22), dp(16));
            header.addView(heading, new FrameLayout.LayoutParams(-1, -2));
            if (symbol == Icon.BRAND) glyph(heading, symbol, BLUE, 38);
            else mark(heading, symbol, accent, tint, 38);
            gap(heading, 8);
            text(heading, title, 23, INK, true);
            content.setPadding(dp(22), dp(18), dp(22), dp(20));
            panel.addView(content);
        }

        EditText field(String title, String hint) {
            TextView label = text(content, title, 13, MUTED, true);
            gap(content, 7);
            EditText input = new EditText(MainActivity.this);
            input.setId(View.generateViewId());
            label.setLabelFor(input.getId());
            input.setSingleLine(true);
            input.setHint(hint);
            input.setTextSize(16);
            input.setTextColor(INK);
            input.setHintTextColor(MUTED);
            input.setMinHeight(dp(52));
            input.setPadding(dp(14), dp(8), dp(14), dp(8));
            GradientDrawable field = surface(0xfff7f9fd, 12);
            field.setStroke(dp(1), 0xffafc3f5);
            input.setBackground(field);
            content.addView(input);
            return input;
        }

        void option(String title, Icon symbol, String subtitle, Runnable action) {
            menuRow(content, symbol, title, subtitle, BLUE, () -> {
                dialog.dismiss();
                action.run();
            });
        }

        void show(String cancel, String action, Runnable accept) {
            gap(content, 18);
            LinearLayout actions = horizontal(content);
            if (cancel != null) {
                weight(actions, control(cancel, dialog::dismiss, false));
                actions.addView(new View(MainActivity.this), new LinearLayout.LayoutParams(dp(10), 1));
            }
            weight(actions, control(action, accept, cancel != null || !"取消".equals(action)));
            Window window = dialog.getWindow();
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setDimAmount(.32f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            window.setLayout(Math.min(dp(396), getResources().getDisplayMetrics().widthPixels - dp(40)), -2);
            dialog.setCanceledOnTouchOutside(true);
            dialog.show();
        }
    }

    private void confirmEnd(JSONObject active) {
        Modal modal = new Modal("结束本次专注？", Icon.CLOCK, BLUE, TINT);
        text(modal.content, active.optString("task"), 18, INK, true);
        gap(modal.content, 5);
        text(modal.content, "已专注的时间会保存到专注记录中。", 14, MUTED, false);
        modal.show("取消", "保存并结束", () -> {
            modal.dialog.dismiss();
            if (!settleIfDue() && session() != null && active.optString("id").equals(session().optString("id"))) {
                interruptSession();
            }
            render();
        });
    }

    private void editHabit(String id, String name) {
        Modal modal = new Modal(id == null ? "新建习惯" : "重命名习惯", Icon.GROWTH, GREEN, MINT);
        EditText input = modal.field("习惯名称", "例如，晚饭后散步");
        input.setText(name);
        input.setSelection(name.length());
        Dialog dialog = modal.dialog;
        habitDialog = dialog;
        dialog.setOnDismissListener(ignored -> habitDialog = null);
        modal.show("取消", "保存", () -> {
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
            habitsOverview();
            return;
        }
        String name = habit.optString("name");
        LocalDate date = localToday();
        pageTitle(name, "习惯详情");
        if (habit.optBoolean("archived")) {
            label("已归档", 17);
        } else {
            label("连续 " + habits.streak(habit, date) + " 天", 19);
            habitCheckButton(habits, habit, date);
            button("重命名", () -> editHabit(habitId, name));
            button("归档习惯", () -> {
                String id = habitId;
                Modal modal = new Modal("归档习惯", Icon.BACKUP, GREEN, MINT);
                text(modal.content, name, 18, INK, true);
                gap(modal.content, 6);
                text(modal.content, "归档后从今日目标移除，历史打卡仍可查看。", 14, MUTED, false);
                modal.show("取消", "归档", () -> {
                    modal.dialog.dismiss();
                    data = FocusAlarm.load(this);
                    put(new Habits(data).get(id), "archived", true);
                    save();
                    openHabit(null);
                });
            });
        }
        label("打卡历史", 18);
        List<String> history = habits.history(habit);
        if (history.isEmpty()) label("暂无打卡记录", 16);
        for (String day : history) label(day + " · 已打卡", 16);
        button("返回习惯列表", () -> openHabit(null));
    }
    private void changePeriod(int span) {
        if (statSpan == span) return;
        statSpan = span;
        periodOffset = 0;
        render();
    }

    private void movePeriod(int change) {
        periodOffset += change;
        render();
    }

    private void stats() {
        pageTitle("统计", null);
        LocalDate today = localToday();
        LocalDate first;
        LocalDate end;
        if (statSpan == 2) {
            first = today.withDayOfYear(1).plusYears(periodOffset);
            end = first.plusYears(1);
        } else if (statSpan == 1) {
            first = today.withDayOfMonth(1).plusMonths(periodOffset);
            end = first.plusMonths(1);
        } else {
            first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(periodOffset);
            end = first.plusWeeks(1);
        }
        LinearLayout segments = card(body, 0xffedf2fc, 3);
        LinearLayout modes = horizontal(segments);
        String[] periodLabels = {"周", "月", "年"};
        for (int i = 0; i < periodLabels.length; i++) {
            int index = i;
            TextView chip = text(modes, periodLabels[i], 14, i == statSpan ? BLUE : MUTED, i == statSpan);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(44));
            if (i == statSpan) chip.setBackground(surface(0xffdce7ff, 11));
            ((LinearLayout.LayoutParams) chip.getLayoutParams()).width = 0;
            ((LinearLayout.LayoutParams) chip.getLayoutParams()).weight = 1;
            chip.setContentDescription(periodLabels[i] + "统计");
            chip.setSelected(i == statSpan);
            clickable(chip, () -> changePeriod(index));
        }

        LinearLayout chart = card(body, 0xffffffff, 11);
        periodNavigation(chart, first + " 至 " + end.minusDays(1), () -> movePeriod(-1),
                periodOffset < 0 ? () -> movePeriod(1) : null, "上一个统计周期", "下一个统计周期");
        FocusOverview.Totals totals = overview.between(first, end);
        LinearLayout chartHead = horizontal(chart);
        LinearLayout left = stack();
        weight(chartHead, left);
        text(left, "专注时长", 15, INK, true);
        text(chartHead, shortDuration(totals.duration), 25, INK, true);
        gap(chart, 6);
        trend(chart, first, end);

        LinearLayout metrics = card(body, 0xffffffff, 10);
        LinearLayout pair = horizontal(metrics);
        metricTrend(pair, Icon.TARGET, "专注次数", totals.completed, first, end, false);
        metricTrend(pair, Icon.CHECK, "习惯打卡", totals.checkIns, first, end, true);

        LinearLayout allocation = card(body, 0xffffffff, 12);
        heading(allocation, "专注用在哪里", null, null);
        List<Map.Entry<String, Long>> ranked = overview.taskDurations(first, end);
        if (ranked.isEmpty()) text(allocation, "这个周期还没有专注时长", 14, MUTED, false);
        for (Map.Entry<String, Long> item : ranked.subList(0, Math.min(3, ranked.size()))) {
            LinearLayout row = horizontal(allocation);
            LinearLayout caption = stack();
            weight(row, caption);
            text(caption, item.getKey(), 15, INK, true);
            text(row, shortDuration(item.getValue()), 14, BLUE, true);
            gap(allocation, 4);
            ProgressBar share = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            share.setProgress((int) Math.round(100d * item.getValue() / totals.duration));
            share.setContentDescription("占本周期专注时长 " + share.getProgress() + "%");
            share.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
            allocation.addView(share);
            gap(allocation, 6);
        }
        if (ranked.size() > 3) text(allocation, "按专注时长展示前三项", 12, MUTED, false);

        LinearLayout heatmap = card(body, 0xffffffff, 11);
        heading(heatmap, "专注热力图", "查看日历  ›", () -> selectTab("成长"));
        showHeatmap(heatmap, today);

        LinearLayout dates = card(body, 0xffffffff, 11);
        heading(dates, "日期明细", null, null);
        boolean found = false;
        for (LocalDate date = end.minusDays(1); !date.isBefore(first); date = date.minusDays(1)) {
            FocusOverview.Day day = overview.day(date);
            if (day.sessions.isEmpty() && day.totals.checkIns == 0) continue;
            LocalDate selectedDate = date;
            menuRow(dates, Icon.CALENDAR, date.toString(),
                    shortDuration(day.totals.duration) + " · 打卡 " + day.totals.checkIns + " 次",
                    BLUE, () -> showDay(selectedDate));
            found = true;
        }
        if (!found) text(dates, "这一段时间还没有记录", 14, MUTED, false);
    }

    private void metricTrend(LinearLayout pair, Icon glyph, String title, int count,
                             LocalDate from, LocalDate end, boolean checks) {
        LinearLayout metric = stack();
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMargins(dp(3), 0, dp(3), 0);
        pair.addView(metric, params);
        metric.setPadding(dp(8), dp(7), dp(8), dp(7));
        metric.setBackground(surface(checks ? 0xfff0f9f6 : 0xfff2f6ff, 11));
        LinearLayout row = horizontal(metric);
        glyph(row, glyph, checks ? GREEN : BLUE, 15);
        TextView heading = text(row, title, 11, MUTED, false);
        heading.setPadding(dp(5), 0, 0, 0);
        text(metric, count + " 次", 18, INK, true);
        int[] values = new int[7];
        int span = (int) java.time.temporal.ChronoUnit.DAYS.between(from, end);
        for (int i = 0; i < values.length; i++) {
            FocusOverview.Totals bucket = overview.between(
                    from.plusDays((long) span * i / values.length),
                    from.plusDays((long) span * (i + 1) / values.length));
            values[i] = checks ? bucket.checkIns : bucket.completed;
        }
        miniBars(metric, values, checks ? 0xff55bca4 : 0xff6f92f4, checks ? 0xffd8efe8 : 0xffdce7fd);
    }

    private void miniBars(LinearLayout parent, int[] values, int color, int track) {
        int highest = 1;
        for (int value : values) highest = Math.max(highest, value);
        LinearLayout bars = horizontal(parent);
        bars.setGravity(Gravity.BOTTOM);
        bars.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        for (int value : values) {
            View bar = new View(this);
            bar.setBackground(surface(value == 0 ? track : color, 3));
            int height = value == 0 ? 3 : Math.max(5, 21 * value / highest);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(height), 1);
            params.setMargins(dp(2), 0, dp(2), 0);
            bars.addView(bar, params);
        }
    }

    private void periodNavigation(LinearLayout parent, String title, Runnable prev, Runnable next,
                                  String previousLabel, String nextLabel) {
        LinearLayout dates = horizontal(parent);
        iconAction(dates, Icon.BACK, previousLabel, prev);
        LinearLayout range = stack();
        range.setGravity(Gravity.CENTER);
        weight(dates, range);
        text(range, title, 12, MUTED, true).setGravity(Gravity.CENTER);
        if (next == null) {
            dates.addView(new View(this), new LinearLayout.LayoutParams(dp(48), dp(48)));
        } else {
            iconAction(dates, Icon.CHEVRON, nextLabel, next);
        }
    }

    private void showTotals(FocusOverview.Totals totals) {
        LinearLayout totalsCard = card(body, 0xffffffff, 14);
        text(totalsCard, "专注时长 " + durationText(totals.duration), 21, INK, true);
        text(totalsCard, "完成专注 " + totals.completed + " 次 · 习惯打卡 " + totals.checkIns + " 次",
                13, MUTED, false);
    }

    private void trend(LinearLayout parent, LocalDate first, LocalDate end) {
        List<Long> durations = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        StringBuilder accessible = new StringBuilder("专注时长趋势");
        for (LocalDate date = first; date.isBefore(end);) {
            LocalDate next = statSpan == 2 ? date.plusMonths(1) : date.plusDays(statSpan == 1 ? 7 : 1);
            if (next.isAfter(end)) next = end;
            long duration = overview.between(date, next).duration;
            String title;
            if (statSpan == 2) title = date.getMonthValue() + "月";
            else if (statSpan == 1) title = date.getDayOfMonth() + "–" + next.minusDays(1).getDayOfMonth();
            else title = weekdays()[date.getDayOfWeek().getValue() - 1];
            labels.add(title);
            durations.add(duration);
            accessible.append("，").append(title).append(" ").append(shortDuration(duration));
            date = next;
        }
        long[] values = new long[durations.size()];
        for (int i = 0; i < values.length; i++) values[i] = durations.get(i);
        parent.addView(new TrendChart(this, values, labels.toArray(new String[0]), accessible.toString()),
                new LinearLayout.LayoutParams(-1, dp(116)));
    }

    private void showHeatmap(LinearLayout parent, LocalDate today) {
        LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(11);
        int[] colors = {0xffeef2fb, 0xffcedcff, 0xff9cb6ff, 0xff6185f8, 0xff3153df};
        for (int day = 0; day < 7; day++) {
            LinearLayout row = horizontal(parent);
            TextView caption = text(row, weekdays()[day], 10, MUTED, false);
            caption.setWidth(dp(20));
            for (int week = 0; week < 12; week++) {
                LocalDate date = start.plusWeeks(week).plusDays(day);
                long duration = overview.day(date).totals.duration;
                long minutes = duration / 60000;
                int intensity = duration == 0 || date.isAfter(today) ? 0 :
                        minutes < 10 ? 1 : minutes < 25 ? 2 : minutes < 50 ? 3 : 4;
                View cell = new View(this);
                cell.setBackground(surface(colors[intensity], 3));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(11), 1);
                params.setMargins(dp(2), dp(2), dp(2), dp(2));
                row.addView(cell, params);
            }
        }
        gap(parent, 5);
        text(parent, "近 12 周 · 颜色越深，专注时间越长", 11, MUTED, false);
    }

    private String[] weekdays() { return new String[]{"一", "二", "三", "四", "五", "六", "日"}; }

    private void showDay(LocalDate date) {
        reportDay = date;
        render();
    }

    private void dayDetails() {
        FocusOverview.Day day = overview.day(reportDay);
        pageTitle(reportDay.toString(), "日期明细");
        showTotals(day.totals);
        label("专注记录 " + day.sessions.size() + " 条", 18);
        sessionList(day.sessions, day.sessions.size(), false);
        LinearLayout habits = card(body, 0xffffffff, 12);
        heading(habits, "已打卡习惯", null, null);
        if (day.habits.isEmpty()) text(habits, "当天没有打卡记录", 14, MUTED, false);
        for (String habit : day.habits) text(habits, habit, 15, INK, false);
        button("返回" + tab, () -> {
            reportDay = null;
            render();
        });
    }

    private void growth() {
        text(body, "把专注积累成看得见的进步", 13, MUTED, false);
        gap(body, 16);
        LocalDate today = localToday();
        LocalDate date = overview.day(today).totals.completed > 0 ? today : today.minusDays(1);
        int consecutive = 0;
        while (overview.day(date).totals.completed > 0) {
            consecutive++;
            date = date.minusDays(1);
        }
        LinearLayout hero = card(body, 0xffe8f7fa, 14);
        LinearLayout inside = horizontal(hero);
        glyph(inside, Icon.RISING_BARS, 0xff588eff, 59);
        inside.addView(new View(this), new LinearLayout.LayoutParams(dp(16), 1));
        LinearLayout caption = stack();
        weight(inside, caption);
        streakTitle(caption, "连续专注", consecutive, BLUE);
        text(caption, "按完成专注的日期累计", 12, MUTED, false);

        FocusOverview.Totals total = overview.all();
        LinearLayout awards = card(body, 0xffffffff, 11);
        heading(awards, "我的成就", null, null);
        LinearLayout awardRow = horizontal(awards);
        achievement(awardRow, R.drawable.badge_first_focus, "初次专注", total.completed, 1, "次专注");
        achievement(awardRow, R.drawable.badge_ten_sessions, "专注十次", total.completed, 10, "次专注");
        achievement(awardRow, R.drawable.badge_focus_hour, "专注一小时", total.duration / 60000, 60, "分钟专注");
        achievement(awardRow, R.drawable.badge_ten_checkins, "打卡十次", total.checkIns, 10, "次打卡");

        LinearLayout goals = card(body, 0xffffffff, 11);
        heading(goals, "成长记录", null, null);
        milestone(goals, "累计专注", total.completed, 10, "次");
        milestone(goals, "累计专注时长", total.duration / 60000, 60, "分钟");
        milestone(goals, "累计习惯打卡", total.checkIns, 10, "次");

        YearMonth month = YearMonth.from(today).plusMonths(calendarOffset);
        LinearLayout calendar = card(body, 0xffffffff, 11);
        LinearLayout calendarHeader = horizontal(calendar);
        LinearLayout calendarTitle = stack();
        weight(calendarHeader, calendarTitle);
        text(calendarTitle, calendarOffset == 0 ? "本月专注日历" : "专注日历", 16, INK, true);
        text(calendarTitle, month.getYear() + " 年 " + month.getMonthValue() + " 月", 12, MUTED, false);
        iconAction(calendarHeader, Icon.BACK, "上月日历", () -> { calendarOffset--; render(); });
        if (calendarOffset < 0) {
            iconAction(calendarHeader, Icon.CHEVRON, "下月日历", () -> { calendarOffset++; render(); });
        }

        FocusOverview.Totals monthTotals = overview.between(month.atDay(1), month.plusMonths(1).atDay(1));
        int focusDays = 0;
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            if (overview.day(month.atDay(day)).totals.duration > 0) focusDays++;
        }
        LinearLayout monthOverview = horizontal(calendar);
        LinearLayout monthNumbers = stack();
        monthNumbers.setPadding(dp(8), dp(10), dp(5), dp(10));
        monthNumbers.setBackground(surface(0xffedf8f6, 10));
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(dp(92), -2);
        summaryParams.rightMargin = dp(6);
        monthOverview.addView(monthNumbers, summaryParams);
        text(monthNumbers, "专注天数", 10, MUTED, false);
        text(monthNumbers, focusDays + " 天", 16, INK, true);
        gap(monthNumbers, 8);
        text(monthNumbers, "本月专注", 10, MUTED, false);
        text(monthNumbers, shortDuration(monthTotals.duration), 13, GREEN, true);
        LinearLayout calendarDays = stack();
        weight(monthOverview, calendarDays);
        showCalendar(calendarDays, month, today);

        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        FocusOverview.Totals week = overview.between(monday, monday.plusWeeks(1));
        LinearLayout report = card(body, 0xffedf6ff, 9);
        menuRow(report, Icon.CHART, "成长周报", "本周专注 " + shortDuration(week.duration),
                BLUE, () -> { statSpan = 0; periodOffset = 0; selectTab("统计"); });
    }

    private void showCalendar(LinearLayout calendar, YearMonth month, LocalDate today) {
        LinearLayout header = horizontal(calendar);
        for (String weekday : weekdays()) {
            header.addView(calendarText(weekday), new LinearLayout.LayoutParams(0, dp(20), 1));
        }
        int leading = month.atDay(1).getDayOfWeek().getValue() - 1;
        int rows = (leading + month.lengthOfMonth() + 6) / 7;
        for (int week = 0; week < rows; week++) {
            LinearLayout days = horizontal(calendar);
            for (int slot = 0; slot < 7; slot++) {
                int number = week * 7 + slot - leading + 1;
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(31), 1);
                params.setMargins(dp(1), dp(1), dp(1), dp(1));
                if (number < 1 || number > month.lengthOfMonth()) {
                    days.addView(new View(this), params);
                    continue;
                }
                LocalDate date = month.atDay(number);
                boolean hasActivity = overview.day(date).totals.hasActivity();
                TextView cell = calendarText(String.valueOf(number));
                cell.setBackground(surface(date.equals(today) ? 0xffcbdcff : hasActivity ? TINT : 0xffffffff, 16));
                cell.setContentDescription(date + (hasActivity ? " 有记录" : " 无记录"));
                cell.setEnabled(!date.isAfter(today));
                if (cell.isEnabled()) clickable(cell, () -> showDay(date));
                else cell.setAlpha(.48f);
                days.addView(cell, params);
            }
        }

    }

    private TextView calendarText(String value) {
        TextView view = new TextView(this);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(INK);
        view.setTextSize(13);
        view.setText(value);
        return view;
    }

    private ImageView illustration(int drawable) {
        ImageView image = new ImageView(this);
        image.setImageResource(drawable);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private void achievement(LinearLayout row, int drawable, String name, long progress, int goal, String unit) {
        boolean reached = progress >= goal;
        LinearLayout cell = stack();
        cell.setGravity(Gravity.CENTER);
        weight(row, cell);
        ImageView gem = illustration(drawable);
        if (!reached) gem.setImageAlpha(145);
        cell.addView(gem, new LinearLayout.LayoutParams(dp(56), dp(56)));
        gap(cell, 5);
        text(cell, name, 11, INK, true).setGravity(Gravity.CENTER);
        gap(cell, 3);
        TextView status = text(cell, reached ? "已达成 ✓" : "待达成", 10, reached ? GREEN : MUTED, false);
        status.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        status.setPadding(dp(8), dp(2), dp(8), dp(2));
        status.setBackground(surface(reached ? MINT : TINT, 10));
        clickable(cell, () -> {
            Modal modal = new Modal(name, Icon.TARGET, BLUE, TINT);
            LinearLayout details = horizontal(modal.content);
            details.addView(illustration(drawable), new LinearLayout.LayoutParams(dp(64), dp(64)));
            LinearLayout words = stack();
            weight(details, words);
            text(words, reached ? "已获得这枚徽章" : "尚未达成", 16, INK, true);
            text(words, "累计 " + progress + " / " + goal + " " + unit, 14, MUTED, false);
            modal.show(null, "知道了", modal.dialog::dismiss);
        });
    }

    private void milestone(LinearLayout parent, String title, long progress, int goal, String unit) {
        LinearLayout row = horizontal(parent);
        LinearLayout left = stack();
        weight(row, left);
        text(left, title, 13, INK, true);
        text(row, progress >= goal ? "已达成" : progress + " / " + goal + " " + unit, 12, GREEN, false);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(goal);
        bar.setProgress((int) Math.min(progress, goal));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff5ecab0));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffe8f3f1));
        parent.addView(bar, new LinearLayout.LayoutParams(-1, dp(7)));
        gap(parent, 7);
    }

    private void menuRow(LinearLayout parent, Icon glyph, String title, String subtitle, int color, Runnable action) {
        LinearLayout row = horizontal(parent);
        row.setMinimumHeight(dp(55));
        row.setPadding(dp(4), dp(5), dp(3), dp(5));
        mark(row, glyph, color, color == GREEN ? MINT : TINT, 33);
        LinearLayout labels = stack();
        weight(row, labels);
        text(labels, title, 14, INK, true);
        if (subtitle != null) text(labels, subtitle, 11, MUTED, false);
        glyph(row, Icon.CHEVRON, MUTED, 17);
        clickable(row, action);
        line(parent);
    }

    private void profile() {
        if (historyOpen) {
            pageTitle("全部专注记录", "共 " + overview.history.size() + " 条");
            sessionList(overview.history, Math.min(historyLimit, overview.history.size()), true);
            if (overview.history.size() > historyLimit) {
                button("加载更多记录", () -> { historyLimit += 30; render(); });
            }
            button("返回我的", () -> { historyOpen = false; render(); });
            return;
        }
        text(body, "管理本地记录与个人偏好", 13, MUTED, false);
        gap(body, 16);
        LinearLayout profile = card(body, 0xffffffff, 12);
        LinearLayout user = horizontal(profile);
        FrameLayout avatar = new FrameLayout(this);
        avatar.setBackground(surface(0xffafcaff, 32));
        ShikeArt portrait = icon(Icon.PERSON, 0xffffffff);
        portrait.setSelected(true);
        avatar.addView(portrait, new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER));
        LinearLayout.LayoutParams avatarSize = new LinearLayout.LayoutParams(dp(56), dp(56));
        avatarSize.rightMargin = dp(12);
        user.addView(avatar, avatarSize);
        LinearLayout identity = stack();
        weight(user, identity);
        text(identity, "拾刻用户", 19, INK, true);
        text(identity, "本地专注档案", 12, MUTED, false);

        FocusOverview.Totals totals = overview.all();
        LinearLayout cumulative = card(body, BLUE, 16);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff527bfd, 0xff2574f5});
        gradient.setCornerRadius(dp(16));
        cumulative.setBackground(gradient);
        LinearLayout banner = horizontal(cumulative);
        LinearLayout stats = stack();
        weight(banner, stats);
        text(stats, "累计专注时长", 13, 0xffe4edff, false);
        text(stats, shortDuration(totals.duration), 27, 0xffffffff, true);
        text(stats, "完成 " + totals.completed + " 次 · 打卡 " + totals.checkIns + " 次", 12, 0xffedf2ff, false);
        banner.addView(icon(Icon.RISING_BARS, 0xffd1e4ff), new LinearLayout.LayoutParams(dp(91), dp(64)));

        LinearLayout records = card(body, 0xffffffff, 10);
        menuRow(records, Icon.CALENDAR, "打卡日历", "查看每日专注与打卡记录", BLUE, () -> selectTab("成长"));
        menuRow(records, Icon.CLOCK, "专注记录", "按时间查看所有专注会话", BLUE,
                () -> { historyOpen = true; historyLimit = 30; render(); });
        menuRow(records, Icon.CHART, "成长报告", "查看周、月、年统计", GREEN, () -> selectTab("统计"));

        LinearLayout settings = card(body, 0xffffffff, 10);
        boolean notifications = getSystemService(NotificationManager.class).areNotificationsEnabled();
        menuRow(settings, Icon.BELL, "提醒设置", notifications ? "已允许完成通知" : "通知尚未开启",
                BLUE, this::notificationSettings);
        menuRow(settings, Icon.BACKUP, "数据备份", "导出记录或从备份恢复", GREEN, this::backupOptions);
        menuRow(settings, Icon.INFO, "关于拾刻", "版本与本地数据", GREEN,
                this::showAbout);
        LinearLayout brand = card(body, 0xffeff4ff, 11);
        LinearLayout brandRow = horizontal(brand);
        markBrand(brandRow);
        LinearLayout words = stack();
        weight(brandRow, words);
        text(words, "拾刻 SHIKE 0.6", 14, INK, true);
        text(words, "每一次专注，都算数。", 11, MUTED, false);
    }

    private void backupOptions() {
        Modal modal = new Modal("数据备份", Icon.BACKUP, GREEN, MINT);
        modal.option("导出备份", Icon.BACKUP, "保存一份本机数据到文件", () -> pickBackup(true));
        modal.option("恢复备份", Icon.BOOK, "选择备份文件，预览后恢复", () -> pickBackup(false));
        modal.show(null, "取消", modal.dialog::dismiss);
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
        pageTitle("专注记录详情", null);
        if (record == null) {
            label("这条记录已不可用", 16);
        } else {
            boolean complete = record.optBoolean("complete");
            LinearLayout result = card(body, complete ? 0xffeffaf5 : 0xffffffff, 18);
            text(result, complete ? "已完成" : "提前结束 · 已保存", 14, complete ? GREEN : MUTED, true);
            gap(result, 8);
            text(result, record.optString("task"), 21, INK, true);
            text(result, format(record.optLong("actual")), 38, INK, true);
            text(result, "实际专注时长", 13, MUTED, false);
            gap(result, 14);
            line(result);
            gap(result, 12);
            text(result, "计划时长  " + durationText(record.optLong("target", record.optLong("actual"))), 14, MUTED, false);
            text(result, "结束时间  " + timestamp(record), 14, MUTED, false);
        }
        String source = reportDay != null ? "日期明细" : ("我的".equals(tab) ? "专注历史" : tab);
        button("返回" + source, () -> { recordId = null; render(); });
    }

    private void selectTab(String name) {
        taskListOpen = false;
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
        } else if (taskListOpen) {
            taskListOpen = false;
            render();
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
        miniTimer = null;
        clock = null;
        dial = null;
        overview = new FocusOverview(data);

        LinearLayout root = stack();
        root.setBackgroundColor(0xfff7f9fc);
        setContentView(root);
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout canvas = new FrameLayout(this);
        scroll.addView(canvas);
        canvas.addView(illustration(R.drawable.header_hills), new FrameLayout.LayoutParams(-1, -2));
        body = stack();
        body.setPadding(dp(13), dp(3), dp(13), dp(12));
        canvas.addView(body, new FrameLayout.LayoutParams(-1, -2));

        boolean nested = taskListOpen || recordId != null || reportDay != null || habitId != null || historyOpen;
        toolbar(nested);
        if (recordId != null) {
            recordDetails();
        } else if (reportDay != null) {
            dayDetails();
        } else {
            switch (tab) {
                case "首页": if (taskListOpen) taskList(); else home(); break;
                case "打卡": if (habitId == null) habitsOverview(); else habitDetails(); break;
                case "统计": stats(); break;
                case "成长": growth(); break;
                default: profile(); break;
            }
        }
        JSONObject active = session();
        if (active != null && (!"首页".equals(tab) || nested)) {
            LinearLayout bar = horizontal(root);
            bar.setPadding(dp(16), 0, dp(16), 0);
            bar.setMinimumHeight(dp(48));
            bar.setBackgroundColor(TINT);
            LinearLayout content = stack();
            weight(bar, content);
            String state = active.optBoolean("rest") ? "休息" : "专注";
            if (active.optBoolean("paused")) state += "已暂停";
            TextView title = text(content, state + " · " + active.optString("task"), 14, BLUE, true);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            miniTimer = text(bar, format(remaining()) + "   ›", 15, BLUE, true);
            clickable(bar, () -> selectTab("首页"));
        }
        bottomNav(root);
    }

    private void toolbar(boolean nested) {
        LinearLayout bar = horizontal(body);
        if (nested) iconAction(bar, Icon.BACK, "返回", this::onBackPressed);
        markBrand(bar);
        LinearLayout title = stack();
        weight(bar, title);
        String brand = !nested && ("成长".equals(tab) || "我的".equals(tab)) ? tab
                : !nested && "打卡".equals(tab) ? "拾刻 SHIKE" : "拾刻";
        text(title, brand, 19, INK, true);
        if (!nested && "打卡".equals(tab)) {
            iconAction(bar, Icon.PLUS, "新建习惯", () -> editHabit(null, ""));
        } else if (!nested) {
            iconAction(bar, Icon.CALENDAR, "打开成长日历", () -> selectTab("成长"));
        }
        iconAction(bar, Icon.BELL, "通知设置", this::notificationSettings);
        gap(body, 8);
    }

    private void markBrand(LinearLayout bar) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(31), dp(31));
        params.rightMargin = dp(8);
        bar.addView(icon(Icon.BRAND, BLUE), params);
    }

    private void bottomNav(LinearLayout root) {
        line(root);
        LinearLayout nav = horizontal(root);
        nav.setBackgroundColor(0xffffffff);
        nav.setPadding(dp(6), 0, dp(6), 0);
        Icon[] symbols = {Icon.HOME, Icon.CHECK, Icon.CHART, Icon.GROWTH, Icon.PERSON};
        for (int i = 0; i < tabs.length; i++) {
            String destination = tabs[i];
            boolean active = destination.equals(tab);
            LinearLayout item = stack();
            item.setGravity(Gravity.CENTER);
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(58), 1));
            int color = active ? BLUE : MUTED;
            glyph(item, symbols[i], color, 22);
            gap(item, 2);
            text(item, destination, 11, color, active).setGravity(Gravity.CENTER);
            item.setSelected(active);
            clickable(item, () -> selectTab(destination));
        }
    }

    private void chooseDuration() {
        Modal modal = new Modal("选择时长", Icon.CLOCK, BLUE, TINT);
        text(modal.content, "当前时长 · " + (selected == 30 ? "30 秒" : selected / 60 + " 分钟"), 13, MUTED, true);
        int[] presets = {15, 25, 45, 60};
        for (int i = 0; i < presets.length; i += 2) {
            gap(modal.content, 9);
            LinearLayout row = horizontal(modal.content);
            for (int j = i; j < i + 2; j++) {
                int minutes = presets[j];
                boolean chosen = selected == minutes * 60;
                Button button = control(minutes + " 分钟", () -> {
                    modal.dialog.dismiss();
                    saveDuration(minutes);
                }, chosen);
                button.setSelected(chosen);
                if (j > i) row.addView(new View(this), new LinearLayout.LayoutParams(dp(10), 1));
                weight(row, button);
            }
        }
        gap(modal.content, 10);
        modal.option("自定义时长", Icon.CLOCK, "1 至 " + FocusBackup.MAX_MINUTES + " 分钟", this::customDuration);
        if (shortTest) modal.option("30 秒验收", Icon.PLAY, null, () -> { selected = 30; render(); });
        modal.show(null, "取消", modal.dialog::dismiss);
    }

    private void customDuration() {
        Modal modal = new Modal("自定义时长", Icon.CLOCK, BLUE, TINT);
        EditText input = modal.field("专注时长（分钟）", "1 至 " + FocusBackup.MAX_MINUTES);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(data.optInt("durationSeconds", FocusBackup.DEFAULT_SECONDS) / 60));
        input.selectAll();
        gap(modal.content, 6);
        text(modal.content, "可设置 1 至 " + FocusBackup.MAX_MINUTES + " 分钟", 12, MUTED, false);
        modal.show("取消", "保存时长", () -> {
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
            modal.dialog.dismiss();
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
        Modal modal = new Modal(title, Icon.INFO, BLUE, TINT);
        text(modal.content, message, 15, INK, false);
        modal.show(null, "知道了", modal.dialog::dismiss);
    }

    private void showAbout() {
        Modal modal = new Modal("拾刻 SHIKE", Icon.BRAND, BLUE, TINT);
        text(modal.content, "每一次专注，都算数。", 18, INK, true);
        gap(modal.content, 6);
        text(modal.content, "版本 0.6", 13, MUTED, false);
        modal.show(null, "知道了", modal.dialog::dismiss);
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
        Modal modal = new Modal("恢复预览", Icon.BACKUP, GREEN, MINT);
        text(modal.content, "备份含 " + snapshot.counts() + "。", 16, INK, true);
        gap(modal.content, 9);
        text(modal.content, "恢复会替换本机的 " + records + " 条专注记录、" + habits
                + " 个习惯及其打卡历史，同时替换待办清单、上次任务与时长。", 14, MUTED, false);
        modal.show("取消", "确认恢复", () -> {
            modal.dialog.dismiss();
            restoreBackup(snapshot);
        });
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
