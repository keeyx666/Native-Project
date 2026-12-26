package com.keey.x;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;

public class ReleaseAssetManagerTest {
 @Test public void releaseCatalogHasAllAssetsAndUniqueIds() {
  assertEquals(40, ReleaseAssetManager.assets().size());
  Set<Integer> ids=new HashSet<>();
  Set<String> names=new HashSet<>();
  long total=0;
  for(ReleaseAssetManager.Asset a:ReleaseAssetManager.assets()) {
   assertTrue(ids.add(a.id));
   assertTrue(names.add(a.name));
   assertTrue(a.size>0);
   assertTrue(a.sha256.matches("[0-9a-f]{64}"));
   assertTrue(a.downloadUrl().startsWith("https://github.com/keeyx666/Native-Project/releases/download/leeyx-body-v11/"));
   total+=a.size;
  }
  assertEquals(ReleaseAssetManager.TOTAL_BYTES,total);
 }
 @Test public void knownReleaseAssetsCanBeLookedUp() {
  assertNotNull(ReleaseAssetManager.findByName("dt36_x36.cpk"));
  ReleaseAssetManager.Asset face = ReleaseAssetManager.findByName("dt13_x36.cpk");
  assertNotNull(face);
  assertEquals(25397832L, face.size);
  assertEquals("83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766", face.sha256);
  ReleaseAssetManager.Asset facePack = ReleaseAssetManager.findByName("pes18-x360-face-animation-source-v1.zip");
  assertNotNull(facePack);
  assertEquals(24, facePack.id);
  assertEquals(1958880L, facePack.size);
  assertEquals("77eca42058cb76c151ff6721c45d5e442938b6f9c4c6ff5c2228870ec70af303", facePack.sha256);
  assertEquals(943953373L, facePack.githubAssetId);
  assertNotNull(ReleaseAssetManager.find(16));
  assertNotNull(ReleaseAssetManager.findByName("GRAFICOS.cpk"));
  assertNotNull(ReleaseAssetManager.findByName("GRAMADOS.zip"));
  assertNotNull(ReleaseAssetManager.findByName("SCOREBOARD.PES2018.PORT.zip"));
  assertNotNull(ReleaseAssetManager.findByName("KeeyX-NonVIP-Soundtrack-Pack.zip"));
  assertNotNull(ReleaseAssetManager.findByName("pes18_elitevippatch_upd2627_callname.1.zip"));
  assertNull(ReleaseAssetManager.findByName("New.Body.Global.Model.v11.zip"));
  assertNotNull(ReleaseAssetManager.find(41));
  assertNull(ReleaseAssetManager.find(999));
  assertNull(ReleaseAssetManager.findByName("not-a-release-file"));
 }
}
