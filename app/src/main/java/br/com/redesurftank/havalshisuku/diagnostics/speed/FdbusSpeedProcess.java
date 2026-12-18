package br.com.redesurftank.havalshisuku.diagnostics.speed;

import android.os.SystemClock;
import dalvik.system.PathClassLoader;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;

/** Runs in a separate, time-limited app_process using the central's stock FDBus runtime. */
public final class FdbusSpeedProcess {
    private static final long MAX_LIFETIME_MS = 6 * 60 * 60 * 1_000L;
    private static final String SERVICE = "svc://ClusterMiddleware_HMI";

    private FdbusSpeedProcess() {}

    public static void main(String[] args) {
        int exitCode = 1;
        try {
            startup("PROCESS_ENTER");
            Thread watchdog = new Thread(() -> {
                SystemClock.sleep(MAX_LIFETIME_MS);
                System.exit(0);
            }, "ImpulseFdbusWatchdog");
            watchdog.setDaemon(true);
            watchdog.start();
            observe();
            exitCode = 0;
        } catch (Throwable ignored) {
            System.out.println("IMPULSE_FDBUS|RUNTIME_UNAVAILABLE");
        } finally {
            System.exit(exitCode);
        }
    }

    private static void startup(String stage) {
        System.out.println("IMPULSE_FDBUS|STARTUP|" + SystemClock.elapsedRealtimeNanos() + "|" + stage);
    }

    private static void observe() throws Exception {
        ClassLoader loader = new PathClassLoader("/system/app/ClusterService/ClusterService.apk",
                "/system/lib64", ClassLoader.getSystemClassLoader().getParent());
        startup("CLASS_LOADER_READY");
        loader.loadClass("ipc.fdbus.Fdbus").getConstructor().newInstance();
        startup("RUNTIME_READY");
        Class<?> clientType = loader.loadClass("ipc.fdbus.FdbusClient");
        Class<?> listenerType = loader.loadClass("ipc.fdbus.FdbusClientListener");
        Class<?> subscriptionType = loader.loadClass("ipc.fdbus.SubscribeItem");
        ArrayList<Object> events = new ArrayList<>();
        Method newEvent = subscriptionType.getMethod("newEvent", int.class);
        events.add(newEvent.invoke(null, 1));
        Object client = clientType.getConstructor(String.class).newInstance("ImpulseSpeedDiagnostics");
        Method subscribe = clientType.getMethod("subscribe", ArrayList.class);
        Method disconnect = clientType.getMethod("disconnect");
        Receiver receiver = new Receiver();
        Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{listenerType},
                (proxy, method, values) -> {
                    try {
                        switch (method.getName()) {
                            case "onOnline":
                                startup("ONLINE_CALLBACK");
                                System.out.println("IMPULSE_FDBUS|WAITING_PAYLOAD");
                                if (!Boolean.TRUE.equals(subscribe.invoke(client, events))) {
                                    System.out.println("IMPULSE_FDBUS|SUBSCRIBE_FAILED");
                                } else {
                                    startup("SUBSCRIBE_RETURNED");

                                }
                                return null;
                            case "onOffline":
                                receiver.offline();
                                return null;
                            case "onBroadcast":
                                receiver.accept(values[0]);
                                return null;
                            case "hashCode": return System.identityHashCode(proxy);
                            case "equals": return proxy == values[0];
                            case "toString": return "ImpulseSpeedDiagnosticsListener";
                            default: return null;
                        }
                    } catch (Exception ignored) {
                        return null;
                    }
                });
        try {
            clientType.getMethod("setListener", listenerType).invoke(client, listener);
            Method connect = clientType.getMethod("connect", String.class);
            startup("CONNECT_CALL");
            boolean accepted = Boolean.TRUE.equals(connect.invoke(client, SERVICE));
            startup("CONNECT_RETURNED");
            if (accepted) {
                // The owner keeps this pipe open only while its capture generation is active.
                System.in.read();
            } else {
                System.out.println("IMPULSE_FDBUS|CONNECT_FAILED");
            }
        } finally {
            disconnect.invoke(client);
        }
    }

    private static final class Receiver {
        private long lastPublishedNs;
        private long lastSpeed = -1;
        private long lastUnit = -1;
        private Class<?> messageType;
        private Method code;
        private Method byteArray;
        private long lastMissingNs;
        private int skippedSamples;
        private int skippedMissing;
        synchronized void offline() {
            lastPublishedNs = 0;
            lastMissingNs = 0;
            skippedSamples = 0;
            skippedMissing = 0;
            System.out.println("IMPULSE_FDBUS|OFFLINE");
        }

        synchronized void accept(Object message) throws Exception {
            if (message == null) return;
            long now = SystemClock.elapsedRealtimeNanos();
            Class<?> type = message.getClass();
            if (type != messageType) {
                code = type.getMethod("code");
                byteArray = type.getMethod("byteArray");
                messageType = type;
            }
            int event = (Integer) code.invoke(message);
            if (event != 1) return;
            byte[] payload = (byte[]) byteArray.invoke(message);
            long[] fields = decodeGauge(payload);
            if (fields == null) return;
            if (fields[0] < 0) {
                if (lastMissingNs != 0 && now - lastMissingNs < 1_000_000_000L) {
                    skippedMissing++;
                    return;
                }
                lastMissingNs = now;
                System.out.println("IMPULSE_FDBUS|MISSING|" + now + "|" + skippedMissing);
                skippedMissing = 0;
                return;
            }
            // Never discard a transition: the next gauge event may omit speed entirely.
            if (lastPublishedNs != 0 && fields[0] == lastSpeed && fields[1] == lastUnit
                    && now - lastPublishedNs < 100_000_000L) {
                skippedSamples++;
                return;
            }
            lastSpeed = fields[0];
            lastUnit = fields[1];
            lastPublishedNs = now;
            System.out.println("IMPULSE_FDBUS|SAMPLE|" + now + "|" + fields[0] + "|" + fields[1] + "|" + skippedSamples);
            skippedSamples = 0;
        }
    }

    /** Reads only protobuf fields 1 and 2. Absent values are distinct from explicit zero. */
    static long[] decodeGauge(byte[] data) {
        return decodeLeadingUInt32Fields(data, 2);
    }

    private static long[] decodeLeadingUInt32Fields(byte[] data, int count) {
        if (data == null || data.length == 0 || data.length > 2048) return null;
        int[] cursor = {0};
        long[] fields = new long[count];
        java.util.Arrays.fill(fields, -1);
        try {
            while (cursor[0] < data.length) {
                long tag = readVarint(data, cursor);
                long field = tag >>> 3;
                if (field == 0 || field >= (1L << 29)) return null;
                int wire = (int) (tag & 7);
                if (wire == 0) {
                    long value = readVarint(data, cursor);
                    if (field <= count) {
                        if (value < 0 || value > 0xffffffffL) return null;
                        fields[(int) field - 1] = value;
                    }
                } else {
                    long length;
                    switch (wire) {
                        case 1: length = 8; break;
                        case 2: length = readVarint(data, cursor); break;
                        case 5: length = 4; break;
                        default: return null;
                    }
                    if (length < 0 || length > data.length - cursor[0]) return null;
                    cursor[0] += (int) length;
                }
            }
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        return fields;
    }

    private static long readVarint(byte[] data, int[] cursor) {
        long value = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            if (cursor[0] == data.length) throw new IllegalArgumentException();
            int b = data[cursor[0]++] & 255;
            if (shift == 63 && b > 1) throw new IllegalArgumentException();
            value |= (long) (b & 127) << shift;
            if (b < 128) return value;
        }
        throw new IllegalArgumentException();
    }
}
