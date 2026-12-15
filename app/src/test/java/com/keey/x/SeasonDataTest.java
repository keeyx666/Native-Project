package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SeasonDataTest {
    @Test public void cleanClubNameStripsKitColorCodeButKeepsRomanNumeralAndShortNames() {
        assertEquals("Bilbao", SeasonData.cleanClubName("Bilbao BR"));
        assertEquals("Vigo II", SeasonData.cleanClubName("Vigo AB II"));
        assertEquals("Valladolid MB", SeasonData.cleanClubName("Valladolid MB"));
        assertEquals("AZ", SeasonData.cleanClubName("AZ"));
        assertEquals("", SeasonData.cleanClubName(null));
        assertEquals("Real Sociedad", SeasonData.cleanClubName("  Real Sociedad  "));
    }

    @Test public void leagueCatalogResolvesNameAndCountry() {
        assertEquals("Premier League", SeasonData.leagueName(113));
        assertEquals("La Liga", SeasonData.leagueName(119));
        assertEquals("Serie A", SeasonData.leagueName(116));
        assertEquals("Ligue 1", SeasonData.leagueName(122));
        assertTrue(SeasonData.leagueName(999999).startsWith("Liga"));
        assertEquals("", SeasonData.leagueCountry(999999));
    }

    @Test public void europeNamesAreOriginalLabels() {
        // Tidak boleh memakai nama resmi; cukup label internal yang konsisten.
        assertTrue(SeasonData.europeName("ucl").length() > 0);
        assertTrue(SeasonData.europeName("uel").length() > 0);
    }

    @Test public void clubNamesCatalogHasRealNames() {
        assertEquals("FC Barcelona", ClubNames.real(108));
        assertEquals("Real Madrid", ClubNames.real(109));
        assertEquals("Atlético Madrid", ClubNames.real(172));
        assertTrue("katalog klub minimal 140 nama", ClubNames.size() >= 140);
    }
}
