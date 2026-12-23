package com.keey.x;
import org.junit.Test;
import static org.junit.Assert.*;
public class ClubSlugPolicyTest {
    @Test public void reserveTeamsDoNotReuseFirstTeamSlug() {
        assertTrue(ClubSlugPolicy.isReserveTeam(4249L));
        assertTrue(ClubSlugPolicy.isReserveTeam(4276L));
    }
    @Test public void firstTeamsRemainEligibleForCuratedSlugs() {
        assertFalse(ClubSlugPolicy.isReserveTeam(195L));
        assertFalse(ClubSlugPolicy.isReserveTeam(196L));
        assertFalse(ClubSlugPolicy.isReserveTeam(108L));
    }
    @Test public void unknownIdsAreNotAssumedToBeReserveTeams() {
        assertFalse(ClubSlugPolicy.isReserveTeam(999999L));
    }
}
