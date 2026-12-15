Uji JVM (tidak ikut APK). Dari root proyek:
  J=app/src/main/java/com/keey/x
  javac -encoding UTF-8 -d /tmp/cls $J/Pesdb*.java $J/PlayerPhotoFetcher.java tools/pesdb_tests/*.java
  java -cp /tmp/cls PesdbTest; java -cp /tmp/cls com.keey.x.PhotoTest; java -cp /tmp/cls com.keey.x.PlanTest
