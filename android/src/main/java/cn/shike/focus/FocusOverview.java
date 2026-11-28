package cn.shike.focus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.json.JSONObject;

final class FocusOverview {
    static final class Totals {
        long duration;
        int completed;
        int checkIns;

        boolean hasActivity() {
            return duration > 0 || completed > 0 || checkIns > 0;
        }
    }

    static final class Day {
        final Totals totals = new Totals();
        final List<JSONObject> sessions = new ArrayList<>();
        final List<String> habits = new ArrayList<>();
    }

    private final NavigableMap<LocalDate, Day> days = new TreeMap<>();
    final List<JSONObject> history = new ArrayList<>();

    FocusOverview(JSONObject data) {
        ZoneId zone = ZoneId.systemDefault();
        JSONObject records = data.optJSONObject("records");
        for (Iterator<String> ids = records.keys(); ids.hasNext();) {
            JSONObject record = records.optJSONObject(ids.next());
            long ended = record.optLong("ended");
            LocalDate date = Instant.ofEpochMilli(ended).atZone(zone).toLocalDate();
            Day day = dayForWrite(date);
            day.sessions.add(record);
            day.totals.duration += record.optLong("actual");
            if (record.optBoolean("complete")) day.totals.completed++;
            history.add(record);
        }
        history.sort((a, b) -> Long.compare(b.optLong("ended"), a.optLong("ended")));
        for (Day day : days.values()) {
            day.sessions.sort((a, b) -> Long.compare(b.optLong("ended"), a.optLong("ended")));
        }
        Habits habits = new Habits(data);
        addCheckIns(habits, habits.list(false));
        addCheckIns(habits, habits.list(true));
    }

    private void addCheckIns(Habits habits, List<JSONObject> entries) {
        for (JSONObject habit : entries) {
            for (String text : habits.history(habit)) {
                try {
                    Day day = dayForWrite(LocalDate.parse(text));
                    day.totals.checkIns++;
                    day.habits.add(habit.optString("name"));
                } catch (DateTimeParseException ignored) {
                    // A malformed legacy date cannot be assigned to a calendar day.
                }
            }
        }
    }

    private Day dayForWrite(LocalDate date) {
        return days.computeIfAbsent(date, ignored -> new Day());
    }

    Day day(LocalDate date) {
        Day day = days.get(date);
        return day == null ? new Day() : day;
    }

    Totals between(LocalDate first, LocalDate endExclusive) {
        return combine(days.subMap(first, true, endExclusive, false).values());
    }

    Totals all() { return combine(days.values()); }

    List<Map.Entry<String, Long>> taskDurations(LocalDate first, LocalDate endExclusive) {
        Map<String, Long> durations = new TreeMap<>();
        for (Day day : days.subMap(first, true, endExclusive, false).values()) {
            for (JSONObject record : day.sessions) {
                long actual = record.optLong("actual");
                if (actual > 0) durations.merge(record.optString("task"), actual, Long::sum);
            }
        }
        List<Map.Entry<String, Long>> ranked = new ArrayList<>(durations.entrySet());
        ranked.sort(Map.Entry.<String, Long>comparingByValue().reversed());
        return ranked;
    }

    private Totals combine(Iterable<Day> span) {
        Totals result = new Totals();
        for (Day day : span) {
            result.duration += day.totals.duration;
            result.completed += day.totals.completed;
            result.checkIns += day.totals.checkIns;
        }
        return result;
    }
}
