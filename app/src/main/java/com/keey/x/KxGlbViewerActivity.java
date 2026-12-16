package com.keey.x;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.view.Gravity;
import android.graphics.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Interactive GLB viewer. Three.js is loaded from its public CDN; the GLB itself is bundled locally. */
public final class KxGlbViewerActivity extends Activity {
 @Override public void onCreate(Bundle state){super.onCreate(state);
  String asset=getIntent().getStringExtra("asset");
  String playerName=getIntent().getStringExtra("player_name");
  String playerId=getIntent().getStringExtra("player_id");
  String modelStatus=getIntent().getStringExtra("model_status");
  int heightCm=getIntent().getIntExtra("height_cm",180);
  int weightKg=getIntent().getIntExtra("weight_kg",75);
  if(asset==null || !(asset.equals("players/hernan_crespo.glb")||asset.equals("players/kevin.glb"))) asset="players/hernan_crespo.glb";
  if(playerName==null || playerName.trim().isEmpty()) playerName="Pemain";
  if(playerId==null || playerId.trim().isEmpty()) playerId="unknown";
  if(modelStatus==null) modelStatus="MODEL REFERENSI";
  try {
   File target=new File(getCacheDir(),asset.substring(asset.lastIndexOf('/')+1));
   try(InputStream in=getAssets().open(asset);FileOutputStream out=new FileOutputStream(target)){byte[] b=new byte[32768];int n;while((n=in.read(b))>0)out.write(b,0,n);}
   WebView web=new WebView(this); WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(true);s.setAllowContentAccess(true);s.setAllowFileAccessFromFileURLs(true);s.setAllowUniversalAccessFromFileURLs(true);
   web.setBackgroundColor(Color.rgb(13,17,27)); setContentView(web);
   String url="file:///android_asset/kx_glb_viewer.html?model="+android.net.Uri.encode(target.toURI().toString())
       +"&name="+android.net.Uri.encode(playerName)+"&playerId="+android.net.Uri.encode(playerId)
       +"&status="+android.net.Uri.encode(modelStatus)
       +"&heightCm="+heightCm+"&weightKg="+weightKg;
   web.loadUrl(url);
  } catch(Exception e){TextView error=new TextView(this);error.setText("Model GLB tidak dapat dibuka: "+e.getMessage());error.setTextColor(Color.WHITE);error.setGravity(Gravity.CENTER);error.setPadding(24,24,24,24);setContentView(error);}
 }
}
