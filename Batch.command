#!/bin/bash
set -eu
cd "$(dirname "$0")"
source ./env.sh
java -jar DemoClient/dist/DemoClient.jar {1..20}
echo 'Enter — закрыть'
read -r ignored
