#!/bin/bash
set -eu
cd "$(dirname "$0")"
source ./env.sh
mkdir -p runtime
export LOG_DIR="$PWD/runtime/logs"
K=kafka_2.13-3.7.2/bin
mode=${1:-full}
pids=()
stop() {
  trap - EXIT INT TERM
  for ((i=${#pids[@]}-1;i>=0;i--)); do
    kill "${pids[i]}" 2>/dev/null || true
    wait "${pids[i]}" 2>/dev/null || true
  done
}
trap stop EXIT
trap 'exit 0' INT TERM
start() {
  local name=$1 port=$2
  shift 2
  if nc -z 127.0.0.1 "$port" 2>/dev/null; then echo "Порт $port занят"; exit 1; fi
  "$@" > "runtime/$name.log" 2>&1 &
  local pid=$!
  pids+=("$pid")
  for ((i=0;i<160;i++)); do
    if ! kill -0 "$pid" 2>/dev/null; then break; fi
    if nc -z 127.0.0.1 "$port" 2>/dev/null; then echo "$name • $port"; return; fi
    sleep .25
  done
  tail -30 "runtime/$name.log"; exit 1
}
start ZooKeeper 2181 "$K/zookeeper-server-start.sh" zoo.properties
start Kafka 9092 "$K/kafka-server-start.sh" broker.properties
"$K/kafka-topics.sh" --bootstrap-server 127.0.0.1:9092 --create --if-not-exists --topic calc-tasks --partitions 3 --replication-factor 1
"$K/kafka-topics.sh" --bootstrap-server 127.0.0.1:9092 --describe --topic calc-tasks
if [ "$mode" = broker ]; then
  echo 'Теперь запускайте проекты в NetBeans. Enter остановит брокер.'
  read -r ignored
  exit
fi
start RestProducer 8080 java -jar RestProducer/dist/RestProducer.jar
start GrpcConsumer 50051 java -jar GrpcConsumer/dist/GrpcConsumer.jar
client() { java -jar DemoClient/dist/DemoClient.jar "$@"; }
second() { start Second 50052 java -jar GrpcConsumer/dist/GrpcConsumer.jar 50052; }
state() {
  "$K/kafka-consumer-groups.sh" --bootstrap-server 127.0.0.1:9092 --group calc-group --describe
}
client
while true; do
  echo 'Введите выражение, + (второй консьюмер), - (остановить второй), ? (группа), q (выход)'
  read -r value || break
  case "$value" in
    q) break ;;
    +) if [ ${#pids[@]} -eq 4 ]; then second; sleep 4; state; fi ;;
    -) if [ ${#pids[@]} -eq 5 ]; then
         kill "${pids[4]}" || true
         wait "${pids[4]}" || true
         unset 'pids[4]'
         sleep 2; state
       fi ;;
    '?') state ;;
    '') client ;;
    *) client "$value" ;;
  esac
done
