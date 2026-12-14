package com.x.keeyx2;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Read-only finance model for the observed 73ml save structure.
 * Currency values are returned exactly as stored; this class does not infer
 * conversion factors or mutate budget/ledger data.
 */
public final class NativeFinanceRepository {
    private final JSONObject finance;

    public NativeFinanceRepository(SaveFileCodec.SaveDocument document)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        JSONObject meta = document.getData().optJSONObject("meta");
        if (meta == null || !meta.has("iml_finance_v1"))
            throw new JSONException("Data keuangan tidak ditemukan");
        this.finance = new JSONObject(meta.getString("iml_finance_v1"));
    }

    public JSONObject getOverview() throws JSONException {
        JSONObject out = new JSONObject();
        out.put("budget", finance.optDouble("budget", 0));
        out.put("start", finance.optDouble("start", 0));
        out.put("start_value", finance.optDouble("start_value", 0));
        out.put("operations", finance.optDouble("ops", 0));
        out.put("weekly_revenue", finance.optDouble("rev_week", 0));
        out.put("wage_allocation", finance.optDouble("wage_alloc", 0));
        out.put("ledger_entries", finance.optJSONArray("ledger") == null
                ? 0 : finance.optJSONArray("ledger").length());
        out.put("settled_to", finance.optString("fin_settled_to", ""));
        out.put("read_only", true);
        return out;
    }

    /** Returns the most recent ledger entries without changing the save. */
    public JSONArray getRecentLedger(int limit) throws JSONException {
        JSONArray source = finance.optJSONArray("ledger");
        JSONArray out = new JSONArray();
        if (source == null || limit <= 0) return out;
        int start = Math.max(0, source.length() - Math.min(limit, 500));
        for (int i = source.length() - 1; i >= start; i--) {
            JSONObject entry = source.optJSONObject(i);
            if (entry != null) out.put(new JSONObject(entry.toString()));
        }
        return out;
    }

    /** Groups recorded ledger amounts by their exact kind field. */
    public JSONObject summarizeLedgerByKind() throws JSONException {
        JSONObject totals = new JSONObject();
        JSONArray ledger = finance.optJSONArray("ledger");
        if (ledger == null) return totals;
        for (int i = 0; i < ledger.length(); i++) {
            JSONObject row = ledger.optJSONObject(i);
            if (row == null) continue;
            String kind = row.optString("kind", "unknown");
            JSONObject bucket = totals.optJSONObject(kind);
            if (bucket == null) bucket = new JSONObject();
            bucket.put("entries", bucket.optInt("entries", 0) + 1);
            bucket.put("amount", bucket.optDouble("amount", 0)
                    + row.optDouble("amount", 0));
            if (row.has("amount_eur")) {
                bucket.put("amount_eur", bucket.optDouble("amount_eur", 0)
                        + row.optDouble("amount_eur", 0));
            }
            totals.put(kind, bucket);
        }
        return totals;
    }

    public JSONObject getFinanceSnapshot() throws JSONException {
        return new JSONObject(finance.toString());
    }
}
