package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

public class MatchSceneAssetTest {
    private static final String[] JOINTS = {
            "torso","shorts","neck","head","arm_l","forearm_l","hand_l",
            "arm_r","forearm_r","hand_r","thigh_l","shin_l","foot_l","thigh_r","shin_r","foot_r"
    };

    @Test public void glbContainerHasValidHeaderAndJsonChunk() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        assertTrue(bytes.length > 28);
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0x46546c67, data.getInt(0));
        assertEquals(2, data.getInt(4));
        assertEquals(bytes.length, data.getInt(8));
        int jsonLength = data.getInt(12);
        assertTrue(jsonLength > 0 && jsonLength < bytes.length - 20);
        assertEquals(0x4e4f534a, data.getInt(16));
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        assertEquals("2.0", gltf.getJSONObject("asset").getString("version"));
        assertTrue(gltf.getJSONArray("meshes").length() >= 20);
    }

    @Test public void allTwentyTwoPlayersHaveSixteenNamedArticulationNodes() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLength = data.getInt(12);
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        JSONArray nodes = gltf.getJSONArray("nodes");
        Map<String, Integer> indices = new HashMap<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            String name = node.getString("name");
            assertTrue("Duplicate node: " + name, unique.add(name));
            indices.put(name, i);
        }
        for (int player = 0; player < PlayMatch.N; player++) {
            String prefix = String.format(java.util.Locale.US, "player_%02d", player);
            Integer rootIndex = indices.get(prefix);
            assertNotNull("Missing player root " + prefix, rootIndex);
            JSONObject root = nodes.getJSONObject(rootIndex);
            JSONArray children = root.getJSONArray("children");
            assertEquals("Root has eight direct torso/head/limb pivots", 8, children.length());
            for (String joint : JOINTS) {
                Integer jointIndex = indices.get(prefix + "_" + joint);
                assertNotNull("Missing articulation node " + prefix + "_" + joint, jointIndex);
                assertTrue("Articulation node must render geometry", nodes.getJSONObject(jointIndex).has("mesh"));
            }
            assertHasChild(nodes, indices, prefix + "_arm_l", prefix + "_forearm_l");
            assertHasChild(nodes, indices, prefix + "_forearm_l", prefix + "_hand_l");
            assertHasChild(nodes, indices, prefix + "_thigh_l", prefix + "_shin_l");
            assertHasChild(nodes, indices, prefix + "_shin_l", prefix + "_foot_l");
            assertHasChild(nodes, indices, prefix + "_arm_r", prefix + "_forearm_r");
            assertHasChild(nodes, indices, prefix + "_forearm_r", prefix + "_hand_r");
            assertHasChild(nodes, indices, prefix + "_thigh_r", prefix + "_shin_r");
            assertHasChild(nodes, indices, prefix + "_shin_r", prefix + "_foot_r");
        }
        assertNotNull("Ball node must exist", indices.get("match_ball"));
    }

    @Test public void currentBlockoutDoesNotPretendToContainPES18SkinWeights() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLength = data.getInt(12);
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        assertFalse("PES18 skinning stays gated until its rig is validated", gltf.has("skins"));
    }

    private static void assertHasChild(JSONArray nodes, Map<String, Integer> indices,
                                       String parent, String child) throws Exception {
        JSONObject node = nodes.getJSONObject(indices.get(parent));
        JSONArray children = node.getJSONArray("children");
        int childIndex = indices.get(child);
        boolean found = false;
        for (int i = 0; i < children.length(); i++) if (children.getInt(i) == childIndex) found = true;
        assertTrue(parent + " must parent " + child, found);
    }
}
