package com.keey.x;

/** Resolves packaged reference GLBs; does not claim identity-matched models. */
public final class KxGlbPlayerRegistry {
 public enum Detail { LOW, MEDIUM, HIGH }
 public static final class Assignment {
  public final String playerId, assetPath, modelId, status;
  public final int variationSeed, kitTintIndex; public final Detail detail; public final boolean identityMatched;
  private Assignment(String p,String a,String m,String s,int seed,int tint,Detail d,boolean matched){playerId=p;assetPath=a;modelId=m;status=s;variationSeed=seed;kitTintIndex=tint;detail=d;identityMatched=matched;}
 }
 private KxGlbPlayerRegistry(){}
 public static Assignment resolve(String playerId, boolean goalkeeper, Detail detail){
  String id=playerId==null||playerId.trim().isEmpty()?"unknown":playerId.trim(); int seed=hash(id);
  String model=goalkeeper?"thibaut_courtois":((seed&1)==0?"hernan_crespo":"kevin");
  String path=model.isEmpty()?"":"players/"+model+".glb";
  String status=goalkeeper?"goalkeeper_reference_model_not_identity_matched":"reference_model_not_identity_matched";
  return new Assignment(id,path,model,status,seed,(seed>>>1)&7,detail==null?Detail.MEDIUM:detail,false);
 }
 private static int hash(String s){int h=0x811c9dc5;for(int i=0;i<s.length();i++){h^=s.charAt(i);h*=0x01000193;}return h;}
}
