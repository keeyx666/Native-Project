package com.keey.x;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class KxMasterLeagueNavigationTest {
    @Test public void everyMenuTabBelongsToExactlyOneNavigationSection() {
        Set<String> menu = new HashSet<>();
        for (String[] item : KxMasterLeague.MENU) {
            assertTrue("Duplicate Master League menu tab: " + item[0], menu.add(item[0]));
            int section = KxMasterLeague.sectionOf(item[0]);
            assertTrue("Unmapped Master League tab: " + item[0], section >= 0 && section < KxMasterLeague.SECTIONS.length);
            boolean found = false;
            for (int i = 2; i < KxMasterLeague.SECTIONS[section].length; i++) {
                if (item[0].equals(KxMasterLeague.SECTIONS[section][i])) {
                    found = true;
                    break;
                }
            }
            assertTrue("Tab mapped to wrong section: " + item[0], found);
        }
    }

    @Test public void everySectionTabIsReachableFromTheMasterLeagueMenu() {
        Set<String> menu = new HashSet<>();
        for (String[] item : KxMasterLeague.MENU) menu.add(item[0]);
        for (String[] section : KxMasterLeague.SECTIONS) {
            assertTrue("Section must have a label and icon", section.length >= 3);
            for (int i = 2; i < section.length; i++) {
                assertTrue("Section tab missing from menu: " + section[i], menu.contains(section[i]));
            }
        }
    }

    @Test public void secondaryTabsResolveToTheirExpectedGroups() {
        assertEquals(0, KxMasterLeague.sectionOf("Berita"));
        assertEquals(0, KxMasterLeague.sectionOf("Kotak masuk"));
        assertEquals(3, KxMasterLeague.sectionOf("Riwayat lama"));
        assertFalse(java.util.Arrays.asList(KxMasterLeague.tabs()).contains("Taruhan"));
        assertEquals(4, KxMasterLeague.sectionOf("Dewan direksi"));
    }
}
