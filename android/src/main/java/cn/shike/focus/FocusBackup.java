package cn.shike.focus;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Iterator;
import org.json.JSONException;
import org.json.JSONObject;

final class FocusBackup {
    static final int DEFAULT_SECONDS = 25 * 60;
    static final int MAX_MINUTES = 180;
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final String FORMAT = "shike-backup";
    private static final int VERSION = 1;

    static final class Snapshot {
        final JSONObject data;
        final int records;
        final int habits;
        final int checkIns;

        Snapshot(JSONObject data, int records, int habits, int checkIns) {
            this.data = data;
            this.records = records;
            this.habits = habits;
            this.checkIns = checkIns;
        }

        String counts() {
            return FocusTasks.list(data).length() + " 项待办、" + records + " 条专注记录、" + habits + " 个习惯、" + checkIns + " 次打卡";
        }
    }

    static byte[] encode(JSONObject state) throws IOException, JSONException {
        new Habits(state); // Include check-ins migrated from the original reading button.
        JSONObject backup = new JSONObject();
        backup.put("format", FORMAT);
        backup.put("version", VERSION);
        backup.put("data", validated(state).data);
        byte[] bytes = backup.toString(2).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IOException("备份超过 8 MB");
        return bytes;
    }

    static Snapshot decode(InputStream input) throws IOException, JSONException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int count; (count = input.read(buffer)) != -1;) {
            if (bytes.size() + count > MAX_BYTES) throw new IOException("备份超过 8 MB");
            bytes.write(buffer, 0, count);
        }
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        JSONObject root;
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            root = readObject(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw invalid();
        } catch (IllegalStateException | NumberFormatException error) {
            throw invalid();
        }
        if (!FORMAT.equals(root.opt("format"))) throw invalid();
        if (integer(root, "version") != VERSION) throw new IOException("此版本无法读取该备份格式");
        JSONObject payload = root.getJSONObject("data");
        requiredText(payload, "task");
        integer(payload, "durationSeconds");
        return validated(payload);
    }

    static Snapshot validated(JSONObject source) throws JSONException {
        JSONObject data = new JSONObject();
        long duration = source.has("durationSeconds") ? integer(source, "durationSeconds") : DEFAULT_SECONDS;
        if (duration < 60 || duration > MAX_MINUTES * 60L || duration % 60 != 0) throw invalid();
        data.put("durationSeconds", duration);
        data.put("task", source.has("task") ? requiredText(source, "task") : FocusTasks.FREE);

        if (source.has("tasks")) {
            JSONObject original = source.getJSONObject("tasks");
            JSONObject tasks = new JSONObject();
            for (Iterator<String> keys = original.keys(); keys.hasNext();) {
                String name = keys.next();
                if (name.trim().isEmpty() || FocusTasks.FREE.equals(name)) throw invalid();
                tasks.put(name, flag(original, name));
            }
            String selected = data.getString("task");
            if (!FocusTasks.FREE.equals(selected) && (!tasks.has(selected) || tasks.getBoolean(selected))) throw invalid();
            data.put("tasks", tasks);
        }
        FocusTasks.list(data); // Older backups only stored the selected task.

        JSONObject records = new JSONObject();
        JSONObject originalRecords = source.getJSONObject("records");
        for (Iterator<String> ids = originalRecords.keys(); ids.hasNext();) {
            String id = ids.next();
            JSONObject original = originalRecords.getJSONObject(id);
            if (!id.equals(requiredText(original, "id"))) throw invalid();
            long actual = integer(original, "actual");
            long target = original.has("target") ? integer(original, "target") : actual;
            long ended = integer(original, "ended");
            boolean complete = flag(original, "complete");
            if (actual < 0 || target < actual || target > MAX_MINUTES * 60_000L
                    || ended <= 0 || ended > 253402300799999L
                    || (complete && (actual == 0 || actual != target))) throw invalid();
            JSONObject record = new JSONObject();
            record.put("id", id);
            record.put("task", requiredText(original, "task"));
            record.put("actual", actual);
            record.put("target", target);
            record.put("ended", ended);
            record.put("complete", complete);
            records.put(id, record);
        }
        data.put("records", records);

        int checkIns = 0;
        JSONObject habits = new JSONObject();
        JSONObject originalHabits = source.getJSONObject("habits");
        for (Iterator<String> ids = originalHabits.keys(); ids.hasNext();) {
            String id = ids.next();
            JSONObject original = originalHabits.getJSONObject(id);
            if (!id.equals(requiredText(original, "id"))) throw invalid();
            JSONObject habit = new JSONObject();
            habit.put("id", id);
            habit.put("name", requiredText(original, "name"));
            habit.put("archived", original.has("archived") && flag(original, "archived"));
            JSONObject days = original.getJSONObject("days");
            for (Iterator<String> keys = days.keys(); keys.hasNext();) {
                String date = keys.next();
                try {
                    if (!LocalDate.parse(date).toString().equals(date) || !flag(days, date)) throw invalid();
                } catch (DateTimeParseException error) {
                    throw invalid();
                }
                checkIns++;
            }
            habit.put("days", days);
            habits.put(id, habit);
        }
        data.put("habits", habits);
        return new Snapshot(data, records.length(), habits.length(), checkIns);
    }

    private static JSONObject readObject(JsonReader reader, int depth) throws IOException, JSONException {
        if (depth > 12) throw invalid();
        JSONObject object = new JSONObject();
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            if (object.has(name)) throw invalid();
            switch (reader.peek()) {
                case BEGIN_OBJECT:
                    object.put(name, readObject(reader, depth + 1));
                    break;
                case STRING:
                    object.put(name, reader.nextString());
                    break;
                case NUMBER:
                    object.put(name, Long.parseLong(reader.nextString()));
                    break;
                case BOOLEAN:
                    object.put(name, reader.nextBoolean());
                    break;
                default:
                    throw invalid();
            }
        }
        reader.endObject();
        return object;
    }

    private static String requiredText(JSONObject object, String name) throws JSONException {
        Object value = object.get(name);
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) throw invalid();
        return (String) value;
    }

    private static long integer(JSONObject object, String name) throws JSONException {
        Object value = object.get(name);
        if (!(value instanceof Integer) && !(value instanceof Long)) throw invalid();
        return ((Number) value).longValue();
    }

    private static boolean flag(JSONObject object, String name) throws JSONException {
        Object value = object.get(name);
        if (!(value instanceof Boolean)) throw invalid();
        return (Boolean) value;
    }

    private static JSONException invalid() {
        return new JSONException("备份内容无效");
    }

    private FocusBackup() {}
}
