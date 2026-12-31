#!/bin/bash
set -eu
B=${TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
A=${PLATFORM:-$ANDROID_HOME/platforms/android-35/android.jar}
mkdir -p build
T=$(mktemp -d build/temp.XXXXXX)
mkdir "$T/classes"
${JAVAC:-javac} -source 17 -target 17 -d "$T" src/Schedule.java src/Review.java tests/*.java
java -cp "$T" app.swipeup.ScheduleTest
java -cp "$T" app.swipeup.ReviewTest
"$B/aapt" package -M AndroidManifest.xml -S res -I "$A" -F "$T/app.apk" -m -J "$T"
${JAVAC:-javac} -source 8 -target 8 -classpath "$A" -d "$T/classes" src/*.java "$T/app/swipeup/R.java"
"$B/d8" --min-api 29 --lib "$A" --output "$T" "$T"/classes/app/swipeup/*.class
(cd "$T" && zip -q app.apk classes.dex)
"$B/zipalign" -p 4 "$T/app.apk" "$T/aligned.apk"
test -f build/debug.p12 || keytool -genkeypair -alias swipeup -keystore build/debug.p12 -storepass android -keypass android -keyalg RSA -validity 10000 -dname CN=Swipeup
"$B/apksigner" sign --ks build/debug.p12 --ks-pass pass:android --out build/Swipeup.apk "$T/aligned.apk"
"$B/apksigner" verify --verbose build/Swipeup.apk
