#!/bin/bash
# Only the certificate digest is public. Never place key material in the source tree.
set -euo pipefail
apk="${1:?Specify an APK}"
B=${TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
code=$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' AndroidManifest.xml)
expected=72bb797261d95f70a052d7e98bb14a09550a671c5a334cedf012cb087119ed12
cert=$("$B/apksigner" verify --print-certs "$apk" | sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p')
[[ "$cert" == "$expected" ]] || { echo "Wrong signing identity"; exit 1; }
package=$("$B/aapt" dump badging "$apk" | sed -n '1p')
[[ "$package" == "package: name='app.swipeup' versionCode='$code' versionName='$version' "* ]]
"$B/zipalign" -c -p 4 "$apk"
echo "Verified Swipeup $version for in-place updates"
