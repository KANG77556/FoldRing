#!/bin/bash
# 우분투에서 Gradle 없이 빌드: apt install aapt apksigner zipalign libandroid-23-java, R8/D8 jar 필요
# 사용: KEYSTORE=파일 KEYPASS=암호 R8=r8.jar ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar; M=app/src/main; B=build; CODE=$(sed -n 's/^versionCode=//p' version.properties); NAME=$(sed -n 's/^versionName=//p' version.properties)
rm -rf $B; mkdir -p $B/classes $B/dex $B/test
cp -r $M/res $B/res
sed -i "s/canPerformGestures/canRequestTouchExplorationMode/; s/canTakeScreenshot/canRequestFilterKeyEvents/" $B/res/xml/overlay_service.xml
aapt2 compile --dir $B/res -o $B/res.zip
aapt2 link -I $SDK --manifest $M/AndroidManifest.xml --java $B/gen --min-sdk-version 30 --target-sdk-version 34 \
  --version-code $CODE --version-name $NAME -o $B/raw.apk $B/res.zip
# stubs: android-23.jar에 없는 새 공개 클래스의 껍데기. 컴파일에만 쓰고 APK에는 넣지 않는다.
mkdir -p $B/stubs; javac -encoding UTF-8 -nowarn -Xlint:-options -source 8 -target 8 -cp $SDK -d $B/stubs $(find stubs -name '*.java')
(cd $B/stubs && zip -qr ../stubs.jar .)
javac -encoding UTF-8 -nowarn -Xlint:-options -source 8 -target 8 -cp $SDK:$B/stubs -d $B/classes $(find $M/java $B/gen -name '*.java')
javac -encoding UTF-8 -cp $B/classes -d $B/test test/LogicTest.java test/FeedTest.java
java -Dstdout.encoding=UTF-8 -cp $B/classes:$B/test LogicTest
java -cp "$R8" com.android.tools.r8.D8 --release --min-api 30 --lib $SDK --classpath $B/stubs.jar --output $B/dex $(find $B/classes -name '*.class')
python3 tools-patch-gesture.py $B/raw.apk
(cd $B/dex && zip -q ../raw.apk classes.dex)
zipalign -f 4 $B/raw.apk $B/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass env:KEYPASS --out $B/FoldRing-$NAME.apk $B/aligned.apk
apksigner verify --verbose $B/FoldRing-$NAME.apk | head -5
# release 폴더에 그대로 올릴 파일
mkdir -p $B/release; cp $B/FoldRing-$NAME.apk $B/release/
{ cat version.properties; echo "sha256=$(sha256sum $B/FoldRing-$NAME.apk | cut -d' ' -f1)"; } > $B/release/latest.txt
java -Dstdout.encoding=UTF-8 -cp $B/classes:$B/test FeedTest $B/release
