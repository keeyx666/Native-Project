package com.keey.x;

import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

/** URI-based history for Previous in shuffle mode; resilient to queue index changes. */
public final class ShuffleHistoryPolicy {
    private static final int MAX_HISTORY = 500;

    private ShuffleHistoryPolicy() {}

    public static void record(List<String> history, String uri) {
        if (history == null || uri == null || uri.isEmpty()) return;
        int size = history.size();
        if (size > 0 && uri.equals(history.get(size - 1))) return;
        history.add(uri);
        while (history.size() > MAX_HISTORY) history.remove(0);
    }

    /** Pops the most recently played URI that still exists and is not already current. */
    public static int takePrevious(List<String> history, List<String> queue, String currentUri) {
        if (history == null || queue == null) return -1;
        while (!history.isEmpty()) {
            String candidate = history.remove(history.size() - 1);
            if (candidate == null || candidate.isEmpty() || candidate.equals(currentUri)) continue;
            int index = queue.indexOf(candidate);
            if (index >= 0) return index;
        }
        return -1;
    }

    public static void remove(List<String> history, String uri) {
        if (history == null || uri == null) return;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (uri.equals(history.get(i))) history.remove(i);
        }
    }

    public static JSONArray toJson(List<String> history) {
        JSONArray result = new JSONArray();
        if (history != null) for (String uri : history) if (uri != null && !uri.isEmpty()) result.put(uri);
        return result;
    }

    public static ArrayList<String> restore(JSONArray saved, List<String> queue, String currentUri) {
        ArrayList<String> result = new ArrayList<>();
        if (saved == null || queue == null) return result;
        for (int i = 0; i < saved.length(); i++) {
            String uri = saved.optString(i, "");
            if (!uri.isEmpty() && !uri.equals(currentUri) && queue.contains(uri)) record(result, uri);
        }
        return result;
    }
}
