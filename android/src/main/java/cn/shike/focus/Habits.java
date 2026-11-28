package cn.shike.focus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import org.json.JSONObject;

final class Habits {
    private final JSONObject entries;

    Habits(JSONObject data) {
        JSONObject stored = data.optJSONObject("habits");
        if (stored == null) {
            stored = new JSONObject();
            FocusAlarm.put(data, "habits", stored);
            JSONObject reading = add(stored, "reading", "阅读");
            for (Iterator<String> keys = data.keys(); keys.hasNext();) {
                String key = keys.next();
                if (key.startsWith("read:") && data.optBoolean(key)) {
                    FocusAlarm.put(days(reading), key.substring(5), true);
                }
            }
        }
        entries = stored;
    }

    private static JSONObject add(JSONObject entries, String id, String name) {
        JSONObject habit = new JSONObject();
        FocusAlarm.put(habit, "id", id);
        FocusAlarm.put(habit, "name", name);
        FocusAlarm.put(habit, "days", new JSONObject());
        FocusAlarm.put(entries, id, habit);
        return habit;
    }

    JSONObject create(String name) { return add(entries, UUID.randomUUID().toString(), name); }
    JSONObject get(String id) { return entries.optJSONObject(id); }

    List<JSONObject> list(boolean archived) {
        List<JSONObject> result = new ArrayList<>();
        for (Iterator<String> keys = entries.keys(); keys.hasNext();) {
            JSONObject habit = get(keys.next());
            if (habit.optBoolean("archived") == archived) result.add(habit);
        }
        return result;
    }

    private static JSONObject days(JSONObject habit) { return habit.optJSONObject("days"); }

    boolean completed(JSONObject habit, LocalDate date) {
        return days(habit).optBoolean(date.toString());
    }

    void toggle(JSONObject habit, LocalDate date) {
        if (habit.optBoolean("archived")) return;
        if (completed(habit, date)) days(habit).remove(date.toString());
        else FocusAlarm.put(days(habit), date.toString(), true);
    }

    int streak(JSONObject habit, LocalDate today) {
        LocalDate date = completed(habit, today) ? today : today.minusDays(1);
        int count = 0;
        while (completed(habit, date)) {
            count++;
            date = date.minusDays(1);
        }
        return count;
    }

    List<String> history(JSONObject habit) {
        List<String> result = new ArrayList<>();
        for (Iterator<String> dates = days(habit).keys(); dates.hasNext();) result.add(dates.next());
        result.sort(Collections.reverseOrder());
        return result;
    }
}
