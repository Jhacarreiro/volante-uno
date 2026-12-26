#!/bin/sh
# Android SDK tools and JDK 17. Pass a keystore and a protected password file
# through WHEEL_KEYSTORE and WHEEL_PASSWORD_FILE to reuse a signing identity.
set -eu
umask 077
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
jar=${ANDROID_JAR:-$sdk/platforms/android-36/android.jar}
tools=${BUILD_TOOLS:-$sdk/build-tools/36.0.0}
test -f "$jar" && test -x "$tools/aapt2" || { echo "Install Android SDK Platform 36 and Build Tools 36.0.0." >&2; exit 1; }
mkdir -p out
tmp=$(mktemp -d out/tmp.XXXXXXXX)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex"
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$jar" -d "$tmp/classes" ./*.java
"$tools/d8" --lib "$jar" --min-api 26 --output "$tmp/dex" "$tmp"/classes/pt/volante/uno/*.class
"$tools/aapt2" compile --dir res -o "$tmp/res.zip"
"$tools/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$tmp/base.apk" "$tmp/res.zip"
python3 - "$tmp" <<'PY'
from pathlib import Path
from zipfile import ZipFile
import sys
tmp=Path(sys.argv[1])
with ZipFile(tmp/'base.apk','a') as z:
    z.write(tmp/'dex/classes.dex','classes.dex')
PY
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
if [ -z "${WHEEL_KEYSTORE:-}" ]; then
    WHEEL_KEYSTORE=out/local.p12
    WHEEL_PASSWORD_FILE=out/local.pass
    if [ ! -f "$WHEEL_KEYSTORE" ]; then
        python3 -c 'import secrets; print(secrets.token_urlsafe(36))' > "$WHEEL_PASSWORD_FILE"
        keytool -genkeypair -keystore "$WHEEL_KEYSTORE" -storepass:file "$WHEEL_PASSWORD_FILE" \
            -alias wheel -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Volante UNO'
    fi
fi
"$tools/apksigner" sign --ks "$WHEEL_KEYSTORE" --ks-pass "file:${WHEEL_PASSWORD_FILE:?Supply the signing password file}" \
    --out out/Volante-UNO.apk "$tmp/aligned.apk"
"$tools/apksigner" verify --print-certs out/Volante-UNO.apk
"$tools/aapt2" dump badging out/Volante-UNO.apk | head -n 8
python3 - <<'PY'
import hashlib, pathlib
p=pathlib.Path('out/Volante-UNO.apk')
digest=hashlib.sha256(p.read_bytes()).hexdigest()
p.with_suffix('.apk.sha256').write_text(digest+'  '+p.name+'\n', encoding='ascii')
print(digest,p.name)
PY
