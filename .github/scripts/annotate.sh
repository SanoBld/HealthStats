#!/usr/bin/env bash
# Turns text on stdin into up to 9 error annotations (GitHub cuts each one after about 4 kB).
title="$1"
split -C 3600 -d - "/tmp/annotate-part-"
n=0
for f in /tmp/annotate-part-*; do
  [ -s "$f" ] || continue
  msg=$(cat "$f")
  msg=${msg//'%'/%25}
  echo "::error title=$title $n::${msg//$'\n'/%0A}"
  n=$((n+1)); [ "$n" -ge 9 ] && break
done
rm -f /tmp/annotate-part-*
