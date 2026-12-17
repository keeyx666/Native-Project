package com.keey.x;

/**
 * Resolves only verified individual player models.
 * Static FMDL component collections are exposed separately and must never be
 * presented as a complete or identity-matched footballer.
 */
public final class KxGlbPlayerRegistry {
 public enum Detail { LOW, MEDIUM, HIGH }
 public static final class Assignment {
  public final String playerId, assetPath, modelId, status;
  public final int variationSeed, kitTintIndex;
  public final Detail detail;
  public final boolean identityMatched;
  private Assignment(String p,String a,String m,String s,int seed,int tint,Detail d,boolean matched){
   playerId=p;assetPath=a;modelId=m;status=s;variationSeed=seed;kitTintIndex=tint;detail=d;identityMatched=matched;
  }
 }
 private KxGlbPlayerRegistry(){}

 /** No individual player GLBs have passed identity, rig and material validation yet. */
 public static Assignment resolve(String playerId, boolean goalkeeper, Detail detail){
  String id=playerId==null||playerId.trim().isEmpty()?"unknown":playerId.trim();
  int seed=hash(id);
  return new Assignment(id,"","","individual_player_glb_not_yet_verified",seed,
    (seed>>>1)&7,detail==null?Detail.MEDIUM:detail,false);
 }

 /** A real packaged static component reference, explicitly not a player model. */
 public static Assignment resolveStaticComponentReference(String playerId, Detail detail){
  String id=playerId==null||playerId.trim().isEmpty()?"unknown":playerId.trim();
  int seed=hash(id);
  return new Assignment(id,"players/fmdl_static_components/reference_component_assembly.glb",
    "fmdl_static_component_assembly","static_component_reference_not_a_player_model",seed,
    (seed>>>1)&7,detail==null?Detail.MEDIUM:detail,false);
 }
 private static int hash(String s){int h=0x811c9dc5;for(int i=0;i<s.length();i++){h^=s.charAt(i);h*=0x01000193;}return h;}
}
