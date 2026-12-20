#!/bin/bash
set -eu
cd "$(dirname "$0")"
source ./env.sh
for name in RestProducer GrpcConsumer DemoClient; do
  java -cp 'tools/*' org.apache.tools.ant.Main -f "$name/build.xml" clean jar
done
