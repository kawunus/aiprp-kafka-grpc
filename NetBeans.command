#!/bin/bash
set -eu
cd "$(dirname "$0")"
source ./env.sh
NB="${NETBEANS_HOME:-$PWD/../work/netbeans}"
if [ ! -x "$NB/bin/netbeans" ]; then
  echo "Откройте RestProducer, GrpcConsumer и DemoClient через File → Open Project в NetBeans."
  exit 1
fi
mkdir -p "$PWD/runtime"
exec "$NB/bin/netbeans" --jdkhome "$JAVA_HOME" --userdir "$PWD/runtime/nb-user" --cachedir "$PWD/runtime/nb-cache" --open "$PWD/RestProducer" "$PWD/GrpcConsumer" "$PWD/DemoClient"
