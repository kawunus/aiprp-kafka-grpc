#!/bin/bash
set -eu
cd "$(dirname "$0")"
source ./env.sh
kafka_2.13-3.7.2/bin/kafka-consumer-groups.sh --bootstrap-server 127.0.0.1:9092 --describe --group calc-group
echo 'Enter — закрыть'
read -r ignored
