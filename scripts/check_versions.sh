#!/bin/bash
# Latest stable versions from Google Maven + Maven Central.
fetch() { curl -s -m 20 -A "Mozilla/5.0" "$1"; }

gidx() { # group-dir artifact
  local xml; xml=$(fetch "https://dl.google.com/android/maven2/$1/group-index.xml")
  echo "$xml" | python -c "
import sys, re
xml = sys.stdin.read()
m = re.search(r'<$2 versions=\"([^\"]+)\"', xml)
if not m: print('MISSING')
else:
    vs = m.group(1).split(',')
    stable = [v for v in vs if not re.search(r'(alpha|beta|rc|dev)', v, re.I)]
    print((stable[-1] if stable else vs[-1]), '| raw latest:', vs[-1])
"
}

meta() { # central path
  fetch "https://repo.maven.apache.org/maven2/$1/maven-metadata.xml" | python -c "
import sys, re
from xml.etree import ElementTree as ET
try:
    root = ET.fromstring(sys.stdin.read())
except Exception as e:
    print('PARSE ERR', e); raise SystemExit
vs = [v.text or '' for v in root.iter('version')]
stable = [v for v in vs if not re.search(r'(alpha|beta|rc|RC|dev|eap|M[0-9])', v, re.I)]
latest = root.findtext('versioning/latest') or (vs[-1] if vs else 'none')
print((stable[-1] if stable else (vs[-1] if vs else 'none')), '| raw latest:', latest)
"
}

echo "== Google Maven =="
echo -n "AGP                        "; gidx "com/android/tools/build" gradle
echo -n "core-ktx                   "; gidx "androidx/core" core-ktx
echo -n "activity-compose           "; gidx "androidx/activity" activity-compose
echo -n "lifecycle-viewmodel-compose"; gidx "androidx/lifecycle" lifecycle-viewmodel-compose
echo -n "compose-bom                "; gidx "androidx/compose" compose-bom
echo -n "navigation-compose         "; gidx "androidx/navigation" navigation-compose
echo -n "room-runtime               "; gidx "androidx/room" room-runtime
echo -n "datastore-preferences      "; gidx "androidx/datastore" datastore-preferences
echo -n "work-runtime-ktx           "; gidx "androidx/work" work-runtime-ktx
echo -n "androidx.test.ext:junit    "; gidx "androidx/test/ext" junit

echo
echo "== Maven Central =="
echo -n "kotlin-gradle-plugin       "; meta "org/jetbrains/kotlin/kotlin-gradle-plugin"
echo -n "ksp plugin                 "; meta "com/google/devtools/ksp/com.google.devtools.ksp.gradle.plugin"
echo -n "retrofit                   "; meta "com/squareup/retrofit2/retrofit"
echo -n "retrofit converter-kotlinx "; meta "com/squareup/retrofit2/converter-kotlinx-serialization"
echo -n "okhttp                     "; meta "com/squareup/okhttp3/okhttp"
echo -n "kotlinx-serialization-json "; meta "org/jetbrains/kotlinx/kotlinx-serialization-json"
echo -n "kotlinx-coroutines-core    "; meta "org/jetbrains/kotlinx/kotlinx-coroutines-core"
echo -n "coil3 coil-compose         "; meta "io/coil-kt/coil3/coil-compose"
echo -n "coil3 coil-network-okhttp  "; meta "io/coil-kt/coil3/coil-network-okhttp"
echo -n "coil2 coil-compose         "; meta "io/coil-kt/coil-compose"
