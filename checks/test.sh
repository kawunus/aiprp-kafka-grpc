#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
source ./env.sh
endpoint=http://127.0.0.1:8080/api/tasks
test "$(curl -s -o /dev/null -w '%{http_code}' "$endpoint")" = 405
test "$(curl -s -o /dev/null -w '%{http_code}' -d '{}' "$endpoint")" = 400
test "$(curl -s -o /dev/null -w '%{http_code}' -d '{"expression":12}' "$endpoint")" = 400
out=$(java -jar DemoClient/dist/DemoClient.jar '2+4*7' '20/4+3*2-1' '10/0' '3+' '7*-3+0,5' '0.1+0.2')
echo "$out"
for line in '2+4*7 => 30.0' '20/4+3*2-1 => 10.0' '10/0 => Division by zero' '3+ => Expected number' '7*-3+0,5 => -20.5' '0.1+0.2 => 0.3'; do
  grep -Fq -- "$line" <<< "$out"
done
echo 'PASS'
