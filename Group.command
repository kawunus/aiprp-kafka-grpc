#!/bin/bash
set -eu
cd "$(dirname "$0")"
source ./env.sh
kafka_2.13-3.7.2/bin/kafka-consumer-groups.sh --bootstrap-server "${KAFKA_HOST:-172.20.10.6}:9092" --describe --group calc-group
echo 'Enter — закрыть'
read -r ignored
