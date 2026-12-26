#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
CACHE="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1"
jar(){ find "$CACHE/$1/$2/$3" -name '*.jar' -print -quit; }
COMPILER=$(jar org.jetbrains.kotlin kotlin-compiler-embeddable 2.4.21)
STDLIB=$(jar org.jetbrains.kotlin kotlin-stdlib 2.4.21)
DAEMON=$(jar org.jetbrains.kotlin kotlin-daemon-embeddable 2.4.21)
COROUTINES=$(find "$CACHE/org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm" -name '*.jar' | sort | tail -1)
JSON=$(jar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.13.0)
CORE=$(jar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.13.0)
ANNOT=$(jar org.jetbrains annotations 23.0.0)
CP="$STDLIB:$COROUTINES:$JSON:$CORE:$ANNOT"
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
COMMON=shared/src/commonMain/kotlin/com/github/jvsena42/loopky
java -Xmx768m -cp "$COMPILER:$DAEMON:$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$CP" -d "$OUT" "$COMMON/data/pubky/PubkyClient.kt" "$COMMON/domain/model/Identity.kt" shared/src/jvmSharedMain/kotlin/com/github/jvsena42/loopky/data/pubky/PrivateRecordStore.kt shared/src/jvmSharedMain/kotlin/com/github/jvsena42/loopky/data/pubky/LanSyncTransport.kt private-tests/PrivateStoreSmoke.kt
java -cp "$OUT:$CP" com.github.jvsena42.loopky.data.pubky.PrivateStoreSmokeKt
