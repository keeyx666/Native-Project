package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.*;

public class MatchPlayerProfileTest {
    private static JSONObject playerData(int finishing, int lowPass, int speed,
            String[] skills, int attackStyle, int defenceStyle) throws Exception {
        JSONArray parameters = new JSONArray();
        for (int i = 0; i <= 62; i++) parameters.put(0);
        parameters.put(14, 82);
        parameters.put(20, finishing);
        parameters.put(21, lowPass);
        parameters.put(22, 88);
        parameters.put(23, 91);
        parameters.put(24, 89);
        parameters.put(34, speed);
        parameters.put(38, 87);
        parameters.put(39, 92);
        parameters.put(40, 90);
        parameters.put(61, attackStyle);
        parameters.put(62, defenceStyle);
        JSONArray skillArray = new JSONArray();
        for (String skill : skills) skillArray.put(skill);
        return new JSONObject().put("parameters", parameters)
                .put("_skills", skillArray)
                .put("play_style", new JSONArray().put(attackStyle).put(defenceStyle));
    }

    @Test public void profileReadsKeeyXAttributesSkillsAndBothPlayStyles() throws Exception {
        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(playerData(
                96, 84, 93,
                new String[]{"soleControl", "oneTouchPass", "slidingTackle"},
                1, 31));

        assertEquals(96, profile.attribute(20, 50));
        assertEquals(93, profile.attribute(34, 50));
        assertTrue(profile.hasSkill("stepOnSkillControl"));
        assertTrue(profile.hasSkill("soleControl"));
        assertTrue(profile.hasSkill("oneTouchPass"));
        assertTrue(profile.hasSkill("slidingTackle"));
        assertEquals(1, profile.attackStyle);
        assertEquals(31, profile.defenceStyle);
        assertEquals(3, profile.skillCount());
        assertEquals("Goal Poacher", GameData.PLAY_STYLE_ATTACK.get(profile.attackStyle));
        assertEquals("Tough Marker", GameData.PLAY_STYLE_DEFENCE.get(profile.defenceStyle));
    }

    @Test public void wireProfileRoundTripsWithoutRenamingSkillsOrStyles() throws Exception {
        MatchPlayerProfile source = MatchPlayerProfile.fromPlayerData(playerData(
                93, 89, 90,
                new String[]{"throughPassing", "manMarking", "aerialSuperiority"},
                14, 29));
        JSONObject wire = source.toWire();

        assertTrue(MatchPlayerProfile.EMPTY.isValidWire(wire));
        MatchPlayerProfile copy = MatchPlayerProfile.fromWire(wire);
        assertEquals(93, copy.attribute(20, 0));
        assertEquals(89, copy.attribute(21, 0));
        assertTrue(copy.hasSkill("throughPassing"));
        assertTrue(copy.hasSkill("manMarking"));
        assertTrue(copy.hasSkill("aerialSuperiority"));
        assertEquals(14, copy.attackStyle);
        assertEquals(29, copy.defenceStyle);
        assertTrue(copy.isValidWire(wire));
    }

    @Test public void invalidOrUnknownSkillAndStyleCannotEnterLocalMatchWire() throws Exception {
        JSONObject wire = MatchPlayerProfile.fromPlayerData(playerData(
                80, 70, 75, new String[]{"oneTouchPass"}, 5, 28)).toWire();
        wire.put("attack_style", 999);
        assertFalse(MatchPlayerProfile.EMPTY.isValidWire(wire));

        wire.put("attack_style", 5);
        wire.getJSONArray("skills").put("pesUnknownSkill");
        assertFalse(MatchPlayerProfile.EMPTY.isValidWire(wire));
    }

    @Test public void localMatchPayloadCarriesCanonicalPlayerProfilesIntoEngine() throws Exception {
        JSONObject profile = MatchPlayerProfile.fromPlayerData(playerData(
                98, 95, 92, new String[]{"firstTimeShot", "phenomenalPassing"}, 5, 28)).toWire();
        JSONArray xi = new JSONArray();
        for (int i = 0; i < 7; i++) {
            JSONObject p = new JSONObject().put("k", "p" + i)
                    .put("g", i == 0 ? "GK" : i < 3 ? "DF" : i < 5 ? "MF" : "FW")
                    .put("ca", 150).put("n", "Pemain " + i);
            if (i == 4) p.put("profile", profile);
            xi.put(p);
        }
        JSONObject team = new JSONObject().put("v", LocalMatch.VERSION)
                .put("model", MatchEngine.MODEL).put("club", "KeeyX")
                .put("xi", xi).put("bench", new JSONArray());

        LocalMatch.validateTeamPayload(team);
        List<MatchEngine.Player> players = LocalMatch.players(team, "h:", new HashMap<String, String>());
        MatchPlayerProfile received = players.get(4).profile;
        assertEquals(98, received.attribute(20, 0));
        assertTrue(received.hasSkill("firstTimeShot"));
        assertTrue(received.hasSkill("phenomenalPassing"));
        assertEquals(5, received.attackStyle);
        assertEquals(28, received.defenceStyle);
    }

    @Test public void playerQualityWeightsUseFinishingSkillAndCreativePassingStyle() throws Exception {
        MatchEngine.Player plainForward = new MatchEngine.Player("plain", "FW", 150);
        MatchEngine.Player finisher = new MatchEngine.Player("finisher", "FW", 150,
                MatchPlayerProfile.fromPlayerData(playerData(99, 65, 70,
                        new String[]{"firstTimeShot", "phenomenalFinishing"}, 1, 0)));
        assertTrue(MatchEngine.playerWeight(finisher, false)
                > MatchEngine.playerWeight(plainForward, false));

        MatchEngine.Player plainMidfielder = new MatchEngine.Player("plain-mf", "MF", 150);
        MatchEngine.Player creator = new MatchEngine.Player("creator", "MF", 150,
                MatchPlayerProfile.fromPlayerData(playerData(65, 99, 70,
                        new String[]{"throughPassing", "visionaryPass"}, 14, 0)));
        assertTrue(MatchEngine.playerWeight(creator, true)
                > MatchEngine.playerWeight(plainMidfielder, true));
    }
    @Test public void actualRoleAttributesSkillsAndStylesAlsoAffectSkippedMatchStrength() throws Exception {
        List<MatchEngine.Player> plain = new ArrayList<>();
        List<MatchEngine.Player> enhanced = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            String group = i == 0 ? "GK" : i < 5 ? "DF" : i < 8 ? "MF" : "FW";
            plain.add(new MatchEngine.Player("p" + i, group, 150));
            JSONObject data = playerData(96, 96, 94,
                    new String[]{"firstTimeShot", "throughPassing", "manMarking",
                            "interception", "aerialSuperiority", "gkDirectDefending"},
                    i >= 8 ? 1 : i < 5 ? 0 : 14, i < 5 ? 31 : 0);
            enhanced.add(new MatchEngine.Player("e" + i, group, 150,
                    MatchPlayerProfile.fromPlayerData(data)));
        }
        assertEquals(1.0, MatchEngine.profileStrengthFactor(plain), 0.000001);
        assertTrue(MatchEngine.profileStrengthFactor(enhanced) > 1.0);
        MatchEngine.Result baseline = MatchEngine.play(plain, plain, 81721L);
        MatchEngine.Result skilled = MatchEngine.play(enhanced, plain, 81721L);
        assertTrue(skilled.homeXg > baseline.homeXg);
    }

    @Test public void allFiveAdditionalSkillSlotsSurviveSnapshotAndLocalMatchSync() throws Exception {
        String[] five = {"oneTouchPass", "throughPassing", "interception",
                "manMarking", "aerialSuperiority"};
        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(
                playerData(90, 92, 88, five, 14, 29));

        assertEquals(5, profile.skillCount());
        JSONObject wire = profile.toWire();
        assertEquals(5, wire.getJSONArray("skills").length());
        assertTrue(MatchPlayerProfile.EMPTY.isValidWire(wire));

        MatchPlayerProfile restored = MatchPlayerProfile.fromWire(wire);
        assertEquals(5, restored.skillCount());
        for (String skill : five) assertTrue("Skill slot tidak ikut tersinkron: " + skill,
                restored.hasSkill(skill));
    }

    @Test public void numericAdditionalSkillIdsJoinNativeSkillsAndSurviveLocalWire() throws Exception {
        JSONObject data = playerData(91, 90, 87, new String[]{"firstTimeShot"}, 14, 29);
        data.put("additional_skill_id", new JSONArray().put(32).put(33).put(56).put(60).put(71));
        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(data);

        assertTrue(profile.hasSkill("oneTouchPass"));
        assertTrue(profile.hasSkill("throughPassing"));
        assertTrue(profile.hasSkill("manMarking"));
        assertTrue(profile.hasSkill("aerialSuperiority"));
        assertTrue(profile.hasSkill("superSub"));
        assertTrue(profile.hasSkill("firstTimeShot"));
        assertEquals(6, profile.skillCount());

        JSONObject wire = profile.toWire();
        assertTrue(MatchPlayerProfile.EMPTY.isValidWire(wire));
        MatchPlayerProfile restored = MatchPlayerProfile.fromWire(wire);
        for (String key : new String[]{"oneTouchPass", "throughPassing", "manMarking",
                "aerialSuperiority", "superSub", "firstTimeShot"}) {
            assertTrue("Additional skill tidak ikut tersinkron: " + key, restored.hasSkill(key));
        }
    }

    @Test public void unsupportedAdditionalSkillIdsDoNotInventGameplayMappings() throws Exception {
        JSONObject data = playerData(80, 70, 75, new String[0], 0, 0);
        data.put("additional_skill_id", new JSONArray().put(14).put(25).put(43).put(51).put(52));
        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(data);
        assertEquals(0, profile.skillCount());
        assertTrue(AdditionalSkillIds.read(data).size() == 5);
        assertEquals("Skill cadangan (ID 14)", AdditionalSkillIds.displayName(14));
    }

    @Test public void savedAppearanceOptionsAreCarriedIntoMatchProfileAndWire() throws Exception {
        JSONObject appearance = new JSONObject()
                .put("kit", "home_red")
                .put("boots", "gold")
                .put("hair", "curly")
                .put("sleeve", "long")
                .put("socks", "long")
                .put("movement_style", "power");
        JSONObject player = playerData(90, 88, 92, new String[]{"oneTouchPass"}, 1, 31)
                .put("_kx_appearance", appearance);

        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(player);
        assertEquals(1, profile.movementStyle);
        assertEquals(2, profile.hairStyle);
        assertEquals(1, profile.sleeveStyle);
        assertEquals(1, profile.socksStyle);
        assertEquals(0xFFC9273B, profile.kitPrimaryColor);
        assertEquals(0xFFF6F6F6, profile.kitSecondaryColor);
        assertEquals(0xFFB58A2D, profile.bootColor);

        JSONObject wire = profile.toWire();
        assertTrue(MatchPlayerProfile.EMPTY.isValidWire(wire));
        MatchPlayerProfile restored = MatchPlayerProfile.fromWire(wire);
        assertEquals(profile.movementStyle, restored.movementStyle);
        assertEquals(profile.hairStyle, restored.hairStyle);
        assertEquals(profile.sleeveStyle, restored.sleeveStyle);
        assertEquals(profile.socksStyle, restored.socksStyle);
        assertEquals(profile.kitPrimaryColor, restored.kitPrimaryColor);
        assertEquals(profile.kitSecondaryColor, restored.kitSecondaryColor);
        assertEquals(profile.bootColor, restored.bootColor);
    }

}
