package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SaveGuardTest {
    static JSONObject root(int schema) throws Exception {
        JSONObject tables = new JSONObject()
                .put("gameplayers", new JSONObject().put("cols", new JSONArray().put("id").put("serial").put("json")).put("rows", new JSONArray()))
                .put("squads", new JSONObject().put("cols", new JSONArray().put("squad_id").put("json")).put("rows", new JSONArray()));
        return new JSONObject().put("format", "73ml-save").put("schema", schema).put("meta", new JSONObject()).put("tables", tables);
    }

    @Test public void knownSaveIsEditable() throws Exception {
        assertNull(SaveGuard.problem(root(6)));
    }

    @Test public void newerSchemaIsViewOnly() throws Exception {
        assertNotNull(SaveGuard.problem(root(7)));
    }

    @Test public void changedColumnsAreViewOnly() throws Exception {
        JSONObject r = root(6);
        r.getJSONObject("tables").getJSONObject("gameplayers").put("cols", new JSONArray().put("id").put("data"));
        assertTrue(SaveGuard.problem(r).contains("gameplayers"));
    }
    @Test public void exportAllowsOnlyKnownOrOlderSchema() throws Exception {
        assertNull(SaveGuard.exportProblem(root(6)));
        assertNotNull(SaveGuard.exportProblem(root(7)));
    }

    @Test public void unknownSchemaDoesNotGetMisreportedAsNewer() throws Exception {
        JSONObject r = root(6);
        r.remove("schema");
        assertNull(SaveGuard.exportProblem(r));
        assertNotNull(SaveGuard.problem(r));
    }

}
