package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchAiTacticsTest {
    @Test public void earlyGameKeepsTheBalancedDefaultEvenWhenBehind() {
        MatchAiTactics.Plan plan = MatchAiTactics.forState(45, 0, 2);
        assertEquals(7.0f, plan.attackPush, 0f);
        assertEquals(-3.0f, plan.defencePush, 0f);
        assertEquals(0.22f, plan.passProbability, 0f);
        assertEquals(24.0f, plan.shotRange, 0f);
        assertEquals(1.0f, plan.chaseMultiplier, 0f);
    }

    @Test public void trailingCpuRaisesItsLineAndPressingAfterSixtyMinutes() {
        MatchAiTactics.Plan balanced = MatchAiTactics.forState(59, 0, 0);
        MatchAiTactics.Plan trailing = MatchAiTactics.forState(70, 0, 1);

        assertTrue(trailing.attackPush > balanced.attackPush);
        assertTrue(trailing.defencePush > balanced.defencePush);
        assertTrue(trailing.passProbability > balanced.passProbability);
        assertTrue(trailing.shotRange > balanced.shotRange);
        assertTrue(trailing.chaseMultiplier > balanced.chaseMultiplier);
    }

    @Test public void twoGoalDeficitCreatesMoreUrgencyThanOneGoalDeficit() {
        MatchAiTactics.Plan oneDown = MatchAiTactics.forState(78, 0, 1);
        MatchAiTactics.Plan twoDown = MatchAiTactics.forState(78, 0, 2);

        assertTrue(twoDown.attackPush > oneDown.attackPush);
        assertTrue(twoDown.defencePush > oneDown.defencePush);
        assertTrue(twoDown.chaseMultiplier > oneDown.chaseMultiplier);
    }

    @Test public void lateLeaderDropsItsLineAndReducesChaseRisk() {
        MatchAiTactics.Plan balanced = MatchAiTactics.forState(75, 0, 0);
        MatchAiTactics.Plan leading = MatchAiTactics.forState(82, 2, 1);

        assertTrue(leading.attackPush < balanced.attackPush);
        assertTrue(leading.defencePush < balanced.defencePush);
        assertTrue(leading.chaseMultiplier < balanced.chaseMultiplier);
        assertTrue(leading.passProbability > balanced.passProbability);
    }

    @Test public void lateDrawUsesAControlledWinningPush() {
        MatchAiTactics.Plan balanced = MatchAiTactics.forState(79, 0, 0);
        MatchAiTactics.Plan draw = MatchAiTactics.forState(80, 1, 1);

        assertTrue(draw.attackPush > balanced.attackPush);
        assertTrue(draw.defencePush > balanced.defencePush);
        assertTrue(draw.chaseMultiplier > balanced.chaseMultiplier);
    }

    @Test public void scoreResponsePreservesSelectedTacticalBaseline() {
        MatchAiTactics.Plan selected = new MatchAiTactics.Plan(12.0f, -6.0f, 0.35f, 30.0f, 1.2f);
        MatchAiTactics.Plan unchanged = MatchAiTactics.combine(
                selected, MatchAiTactics.forState(45, 0, 0));
        assertEquals(selected.attackPush, unchanged.attackPush, 0.0001f);
        assertEquals(selected.defencePush, unchanged.defencePush, 0.0001f);
        assertEquals(selected.passProbability, unchanged.passProbability, 0.0001f);
        assertEquals(selected.shotRange, unchanged.shotRange, 0.0001f);
        assertEquals(selected.chaseMultiplier, unchanged.chaseMultiplier, 0.0001f);

        MatchAiTactics.Plan trailing = MatchAiTactics.combine(
                selected, MatchAiTactics.forState(70, 0, 1));
        assertTrue(trailing.attackPush > selected.attackPush);
        assertTrue(trailing.shotRange > selected.shotRange);
        assertTrue(trailing.chaseMultiplier > selected.chaseMultiplier);
    }

    @Test public void homeAndAwayPlansUseTheirOwnScorePerspective() {
        MatchAiTactics.Pair homeTrailing = MatchAiTactics.forTeams(82, 0, 1);
        MatchAiTactics.Pair awayTrailing = MatchAiTactics.forTeams(82, 1, 0);

        assertTrue(homeTrailing.home.attackPush > homeTrailing.away.attackPush);
        assertTrue(homeTrailing.home.chaseMultiplier > homeTrailing.away.chaseMultiplier);
        assertTrue(awayTrailing.away.attackPush > awayTrailing.home.attackPush);
        assertTrue(awayTrailing.away.chaseMultiplier > awayTrailing.home.chaseMultiplier);
    }

    @Test public void bothTeamsProtectLateLeadsFromTheirOwnPerspective() {
        MatchAiTactics.Pair homeLeading = MatchAiTactics.forTeams(85, 2, 1);
        MatchAiTactics.Pair awayLeading = MatchAiTactics.forTeams(85, 1, 2);

        assertTrue(homeLeading.home.attackPush < homeLeading.away.attackPush);
        assertTrue(awayLeading.away.attackPush < awayLeading.home.attackPush);
    }

    @Test public void minuteInputIsClampedAndPolicyIsDeterministic() {
        MatchAiTactics.Plan beforeKickoff = MatchAiTactics.forState(-50, 0, 1);
        MatchAiTactics.Plan firstMinute = MatchAiTactics.forState(1, 0, 1);
        MatchAiTactics.Plan afterFullTime = MatchAiTactics.forState(120, 1, 0);
        MatchAiTactics.Plan fullTime = MatchAiTactics.forState(90, 1, 0);

        assertEquals(firstMinute.attackPush, beforeKickoff.attackPush, 0f);
        assertEquals(fullTime.attackPush, afterFullTime.attackPush, 0f);
        assertEquals(fullTime.defencePush, afterFullTime.defencePush, 0f);
    }
}
