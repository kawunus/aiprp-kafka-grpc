if [ -d "$PWD/../work/amazon-corretto-17.jdk" ]; then
  export JAVA_HOME="$PWD/../work/amazon-corretto-17.jdk/Contents/Home"
elif [ -d "$PWD/jdk/Contents/Home" ]; then
  export JAVA_HOME="$PWD/jdk/Contents/Home"
elif [ -z "${JAVA_HOME:-}" ] && [ -x /usr/libexec/java_home ]; then
  export JAVA_HOME=$(/usr/libexec/java_home -v 17)
fi
if [ -n "${JAVA_HOME:-}" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
export KAFKA_HEAP_OPTS="-Xms128m -Xmx384m"
