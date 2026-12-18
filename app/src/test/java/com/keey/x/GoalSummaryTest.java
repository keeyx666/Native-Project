package com.keey.x;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class GoalSummaryTest {
    private static List<String[]> g(String[]... x) { return new ArrayList<>(Arrays.asList(x)); }

    @Test
    public void groupsRepeatedScorersAndAssists() {
        List<String> l = GoalSummary.lines(g(
                new String[]{"Neymar Jr", "Messi"}, new String[]{"Pedri", ""},
                new String[]{"Neymar Jr", "Pedri"}, new String[]{"Neymar Jr", "Messi"}));
        assertEquals(2, l.size());
        assertEquals("Neymar Jr \u00d73 \u00b7 assist: Messi, Pedri", l.get(0));
        assertEquals("Pedri", l.get(1));
    }

    @Test
    public void keepsFirstAppearanceOrder() {
        List<String> l = GoalSummary.lines(g(new String[]{"B", ""}, new String[]{"A", ""}));
        assertEquals(Arrays.asList("B", "A"), l);
    }

    @Test
    public void skipsUnnamedAndHandlesShortEntries() {
        List<String[]> goals = g(new String[]{"", "X"}, new String[]{"Z"}, null);
        assertEquals(Arrays.asList("Z"), GoalSummary.lines(goals));
        assertEquals(1, GoalSummary.namedGoals(goals));
    }

    @Test
    public void emptyGivesNoLines() {
        assertTrue(GoalSummary.lines(new ArrayList<>()).isEmpty());
    }
}
