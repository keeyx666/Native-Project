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
            assertNotNull("Missing jersey hem", indices.get(prefix + "_jersey_hem"));
            assertNotNull("Missing left sleeve", indices.get(prefix + "_sleeve_l"));
            assertNotNull("Missing right sleeve", indices.get(prefix + "_sleeve_r"));
            for (int style = 0; style < 3; style++)
                assertNotNull("Missing hairstyle " + style, indices.get(prefix + "_hair_style_" + style));
            assertNotNull("Missing left kit sock", indices.get(prefix + "_sock_l"));
            assertNotNull("Missing right kit sock", indices.get(prefix + "_sock_r"));
            assertHasChild(nodes, indices, prefix + "_head", prefix + "_hair_style_0");
            assertHasChild(nodes, indices, prefix + "_head", prefix + "_hair_style_1");
            assertHasChild(nodes, indices, prefix + "_head", prefix + "_hair_style_2");
            assertHasChild(nodes, indices, prefix + "_torso", prefix + "_jersey_hem");
            assertHasChild(nodes, indices, prefix + "_arm_l", prefix + "_sleeve_l");
            assertHasChild(nodes, indices, prefix + "_arm_r", prefix + "_sleeve_r");
            assertHasChild(nodes, indices, prefix + "_shin_l", prefix + "_sock_l");
            assertHasChild(nodes, indices, prefix + "_shin_r", prefix + "_sock_r");
            assertHasChild(nodes, indices, prefix + "_arm_r", prefix + "_forearm_r");
            assertHasChild(nodes, indices, prefix + "_forearm_r", prefix + "_hand_r");
            assertHasChild(nodes, indices, prefix + "_thigh_r", prefix + "_shin_r");
            assertHasChild(nodes, indices, prefix + "_shin_r", prefix + "_foot_r");
        }
        assertNotNull("Ball node must exist", indices.get("match_ball"));
    }

    @Test public void allThreeOfficialsHaveArticulatedModelsAndAssistantFlags() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLength = data.getInt(12);
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        JSONArray nodes = gltf.getJSONArray("nodes");
        Map<String, Integer> indices = new HashMap<>();
        for (int i = 0; i < nodes.length(); i++) indices.put(nodes.getJSONObject(i).getString("name"), i);
        JSONArray roots = gltf.getJSONArray("scenes").getJSONObject(gltf.getInt("scene")).getJSONArray("nodes");
        for (int i = 0; i < MatchOfficials.COUNT; i++) {
            String prefix = String.format(java.util.Locale.US, "official_%02d", i);
            Integer root = indices.get(prefix);
            assertNotNull("Missing 3D match official " + prefix, root);
            assertTrue("Official must be a scene root", contains(roots, root));
            for (String joint : JOINTS)
                assertNotNull("Missing official pivot " + prefix + "_" + joint, indices.get(prefix + "_" + joint));
        }
        for (int i = 1; i < MatchOfficials.COUNT; i++) {
            String prefix = String.format(java.util.Locale.US, "official_%02d", i);
            assertNotNull(indices.get(prefix + "_flag"));
            assertNotNull(indices.get(prefix + "_flag_pole"));
            assertHasChild(nodes, indices, prefix + "_hand_r", prefix + "_flag");
            assertHasChild(nodes, indices, prefix + "_hand_r", prefix + "_flag_pole");
        }
    }

    @Test public void currentBlockoutDoesNotPretendToContainPES18SkinWeights() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLength = data.getInt(12);
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        assertFalse("PES18 skinning stays gated until its rig is validated", gltf.has("skins"));
    }


    @Test public void glbBufferViewsStayInsideTheDeclaredBinaryBuffer() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLength = data.getInt(12);
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        int binaryLength = gltf.getJSONArray("buffers").getJSONObject(0).getInt("byteLength");
        JSONArray views = gltf.getJSONArray("bufferViews");
        for (int i = 0; i < views.length(); i++) {
            JSONObject view = views.getJSONObject(i);
            int offset = view.optInt("byteOffset", 0);
            int length = view.getInt("byteLength");
            assertTrue("bufferView " + i + " exceeds declared binary buffer",
                    offset >= 0 && length >= 0 && offset + length <= binaryLength);
        }
    }

    @Test public void stadiumPitchAndGoalsAreAttachedToTheScene() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/assets/match/keeyx_native_match.glb"));
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLength = data.getInt(12);
        JSONObject gltf = new JSONObject(new String(bytes, 20, jsonLength, StandardCharsets.UTF_8).trim());
        JSONArray nodes = gltf.getJSONArray("nodes");
        JSONArray sceneRoots = gltf.getJSONArray("scenes").getJSONObject(gltf.getInt("scene")).getJSONArray("nodes");
        Map<String, Integer> indices = new HashMap<>();
        for (int i = 0; i < nodes.length(); i++) indices.put(nodes.getJSONObject(i).getString("name"), i);
        String[] environment = {
                "environment_pitch_turf", "environment_mowing_stripes", "environment_pitch_markings",
                "environment_center_circle", "environment_stadium_base", "environment_north_stand",
                "environment_south_stand", "environment_west_stand", "environment_east_stand",
                "environment_north_roof", "environment_south_roof", "environment_west_goal_post_a",
                "environment_west_goal_post_b", "environment_west_goal_crossbar", "environment_east_goal_post_a",
                "environment_east_goal_post_b", "environment_east_goal_crossbar"
        };
        for (String name : environment) {
            Integer index = indices.get(name);
            assertNotNull("Missing environment node " + name, index);
            assertTrue("Environment node must be a scene root: " + name, contains(sceneRoots, index));
            assertTrue("Environment node must reference a mesh: " + name, nodes.getJSONObject(index).has("mesh"));
        }
        JSONObject baseMesh = gltf.getJSONArray("meshes").getJSONObject(
                nodes.getJSONObject(indices.get("environment_stadium_base")).getInt("mesh"));
        int positionAccessor = baseMesh.getJSONArray("primitives").getJSONObject(0)
                .getJSONObject("attributes").getInt("POSITION");
        JSONArray min = gltf.getJSONArray("accessors").getJSONObject(positionAccessor).getJSONArray("min");
        JSONArray max = gltf.getJSONArray("accessors").getJSONObject(positionAccessor).getJSONArray("max");
        assertTrue("Stadium foundation must sit below the grass plane", max.getDouble(1) < 0.0);
        assertTrue(min.getDouble(1) < max.getDouble(1));
    }

    private static boolean contains(JSONArray array, int value) throws Exception {
        for (int i = 0; i < array.length(); i++) if (array.getInt(i) == value) return true;
        return false;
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
