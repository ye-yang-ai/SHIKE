package cn.shike.focus;

import org.json.JSONObject;

/** Task names are unique. Records keep the name used when the timer started. */
final class FocusTasks {
    static final String FREE = "自由专注";

    static JSONObject list(JSONObject data) {
        JSONObject tasks = data.optJSONObject("tasks");
        if (tasks == null) {
            tasks = new JSONObject();
            String previous = data.optString("task", FREE);
            if (!FREE.equals(previous)) FocusAlarm.put(tasks, previous, false);
            FocusAlarm.put(data, "tasks", tasks);
        }
        return tasks;
    }

    private FocusTasks() {}
}
