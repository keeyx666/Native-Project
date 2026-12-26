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
  assertNotNull(ReleaseAssetManager.findByName("dt10_x36.cpk"));
  assertNotNull(ReleaseAssetManager.findByName("dt13_x36.cpk"));
  assertNotNull(ReleaseAssetManager.findByName("dt36_x36.cpk"));
  assertNotNull(ReleaseAssetManager.findByName("GRAFICOS.cpk"));
  assertNotNull(ReleaseAssetManager.findByName("GRAMADOS.zip"));
  assertNotNull(ReleaseAssetManager.findByName("pes18_elitevippatch_upd2627_callname.1.zip"));
  assertNotNull(ReleaseAssetManager.findByName("pes18-x360-face-animation-source-v1.zip"));
  assertNotNull(ReleaseAssetManager.findByName("KeeyX-NonVIP-Soundtrack-Pack.zip"));
  assertNotNull(ReleaseAssetManager.findByName("bahasa_indo.zip"));
  assertNotNull(ReleaseAssetManager.find(16));
  assertNull(ReleaseAssetManager.find(999));
  assertNull(ReleaseAssetManager.findByName("not-a-release-file"));
  assertNull(ReleaseAssetManager.findByName("New.Body.Global.Model.v11.zip"));
 }
}
