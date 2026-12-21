package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class ClubSlugPolicyTest {
    @Test public void reserveTeamsDoNotReuseFirstTeamSlug() {
        assertTrue(ClubSlugPolicy.isReserveTeam(4249L)); // Celta Vigo B
        assertTrue(ClubSlugPolicy.isReserveTeam(4276L)); // Real Sociedad B
    }

    @Test public void firstTeamsRemainEligibleForCuratedSlugs() {
        assertFalse(ClubSlugPolicy.isReserveTeam(195L)); // Celta Vigo
        assertFalse(ClubSlugPolicy.isReserveTeam(196L)); // Real Sociedad
        assertFalse(ClubSlugPolicy.isReserveTeam(108L)); // FC Barcelona
    }

    @Test public void unknownIdsAreNotAssumedToBeReserveTeams() {
        assertFalse(ClubSlugPolicy.isReserveTeam(999999L));
    }
}
