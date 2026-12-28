#!/system/bin/sh
# Interleaved CPU/fps bench: qcarcam_probe (direct AIS client) vs qcarcam_test -dumpFrame.
# Run as root, detached:  setsid nohup sh /data/local/tmp/qcb/bench.sh PAIRS DUR &
# Results: /data/local/tmp/qcb/bench.log
PAIRS=${1:-3}; DUR=${2:-20}
B=/data/local/tmp/qcb; OUT=$B/bench.log; DUMP=/data/vendor/camera
PROBE=/data/local/tmp/qcarcam_probe
mkdir -p $B
echo '<qcarcam_inputs><input_device><properties input_id="4"/><display_setting display_id="0"/><output_setting nbufs="5"/></input_device></qcarcam_inputs>' > $B/input4.xml
SVC=$(pidof vendor.qti.automotive.qcarcam@1.0-service)
ticks() { awk '{print $14+$15}' /proc/$1/stat 2>/dev/null || echo 0; }
busy() { pidof qcarcam_test >/dev/null && { echo "ABORT: another qcarcam_test is running" >> $OUT; exit 1; }; }
MOUNTED=0
grep -q " $DUMP " /proc/mounts || { mount -t tmpfs -o size=48m,mode=0770,uid=1000,gid=1006 tmpfs $DUMP && MOUNTED=1; }

run_probe() { # label args...
  busy; l=$1; shift
  s0=$(ticks $SVC)
  $PROBE -f 07080300 -t $DUR "$@" > $B/probe.out 2>&1
  s1=$(ticks $SVC)
  echo "$l $(grep RESULT $B/probe.out) svc_ticks=$((s1-s0)) dur=$DUR" >> $OUT
}
maxn() { ls $DUMP 2>/dev/null | sed -n 's/^frame_0_\([0-9]*\)\.raw$/\1/p' | sort -n | tail -1; }
run_qt() { # label every
  busy; rm -f $DUMP/*
  /vendor/bin/qcarcam_test -config=$B/input4.xml -noDisplay -nonInteractive -nomenu -dumpFrame=$2 > $B/qt.log 2>&1 &
  pid=$!
  # cleaner: keep only the newest two dumps (what the root pump effectively does)
  ( while kill -0 $pid 2>/dev/null; do ls $DUMP | sort -t_ -k3 -n | head -n -2 | while read f; do rm -f $DUMP/$f; done; usleep 100000; done ) &
  cl=$!
  sleep 3
  n0=$(maxn); t0=$(ticks $pid); s0=$(ticks $SVC)
  sleep $DUR
  n1=$(maxn); t1=$(ticks $pid); s1=$(ticks $SVC)
  kill -9 $pid; wait $pid 2>/dev/null; sleep 1; kill $cl 2>/dev/null
  echo "$1 qcarcam_test every=$2 ticks=$((t1-t0)) cpu_pct=$(( (t1-t0) * 100 / DUR / 100 )).$(( (t1-t0) * 100 / DUR % 100 )) dump_n0=$n0 dump_n1=$n1 svc_ticks=$((s1-s0)) dur=$DUR" >> $OUT
  rm -f $DUMP/*
  sleep 2
}
echo "=== bench start $(date) pairs=$PAIRS dur=$DUR svc=$SVC" >> $OUT
i=1
while [ $i -le $PAIRS ]; do
  run_probe "P$i probe-recv-only"
  run_qt    "P$i qt-15" 2
  run_probe "P$i probe-conv-15" -c 2
  run_qt    "P$i qt-30" 1
  run_probe "P$i probe-conv-30" -c 1
  i=$((i+1))
done
[ $MOUNTED = 1 ] && umount $DUMP
echo "=== bench end $(date)" >> $OUT
