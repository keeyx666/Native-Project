package com.keey.x;
import java.util.*;
public final class AudioPolicySmokeTest {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 public static void main(String[] a){
  check(!PlaybackModePolicy.shouldAdvanceAfterCompletion(0,2,3),"normal end");
  check(PlaybackModePolicy.shouldAdvanceAfterCompletion(1,2,3),"shuffle end");
  check(PlaybackModePolicy.shouldAdvanceAfterCompletion(2,2,3),"repeat end");
  check(!PlaybackModePolicy.shouldAdvanceManually(0,2,3),"manual normal end");
  check(PlaybackModePolicy.previousIndex(0,0,3)==0,"normal previous");
  check(PlaybackModePolicy.previousIndex(2,0,3)==2,"repeat previous");
  check(AudioVolumePolicy.left(150,false)==1f,"volume clamp high");
  check(AudioVolumePolicy.right(-5,false)==0f,"volume clamp low");
  check(Math.abs(AudioVolumePolicy.left(80,true)-.16f)<.0001,"duck level");
  check(AudioVolumePolicy.left(50,false)==AudioVolumePolicy.right(50,false),"stereo balance");
  ArrayList<Integer> bag=ShuffleQueuePolicy.createBag(5,2,new Random(7));
  check(bag.size()==4&&!bag.contains(2),"shuffle excludes current");
  Set<Integer> seen=new HashSet<>();
  for(int i=0;i<4;i++){int n=ShuffleQueuePolicy.takeNext(bag,5,2,new Random(7));check(n>=0&&n<5&&n!=2,"shuffle valid");check(seen.add(n),"shuffle no duplicates");}
  check(seen.size()==4,"one cycle coverage");
  ArrayList<Integer> broken=new ArrayList<>(Arrays.asList(1,1,-4,9,0));
  int next=ShuffleQueuePolicy.takeNext(broken,3,0,new Random(2));
  check(next==1||next==2,"repair stale shuffle bag");
  check(ShuffleQueuePolicy.takeNext(new ArrayList<>(),1,0,new Random())==0,"single track");
  System.out.println("PASS: 17 audio policy assertions");
 }
}
