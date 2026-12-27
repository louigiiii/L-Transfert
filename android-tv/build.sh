set -e
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf obj; mkdir obj
aapt package -f -m -J gen -M AndroidManifest.xml -S res -I $J
javac -nowarn -encoding utf8 -source 8 -target 8 -bootclasspath $J -d obj src/fr/louis/tr/Main.java src/fr/louis/tr/Keep.java gen/fr/louis/tr/R.java
(command -v dalvik-exchange >/dev/null && dalvik-exchange --dex --output=classes.dex obj) || dx --dex --output=classes.dex obj
aapt package -f --rename-manifest-package fr.louis.tr.tv -M AndroidManifest.xml -S res -I $J -F u.apk
aapt add u.apk classes.dex >/dev/null
zipalign -f 4 u.apk a.apk
[ -f cle.jks ] || keytool -genkeypair -keystore cle.jks -storepass android -keypass android -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Calc
apksigner sign --ks cle.jks --ks-pass pass:android --out Transfert.apk a.apk
apksigner verify Transfert.apk
