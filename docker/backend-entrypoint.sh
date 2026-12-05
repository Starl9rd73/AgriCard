#!/bin/sh
set -eu
sim=/opt/smartcard/tools/oracle-javacard-26.0
if [ -f "$sim/client/AMService/amservice.jar" ]; then
  javac -cp "$sim/client/AMService/amservice.jar:$sim/client/COMService/socketprovider.jar" -d /app/bridge/build /app/bridge/CardWorker.java
fi
exec java -Dfile.encoding=UTF-8 -jar /app/app.jar --debug=false --logging.level.org.springframework.web=INFO --logging.level.org.springframework.jdbc=INFO
