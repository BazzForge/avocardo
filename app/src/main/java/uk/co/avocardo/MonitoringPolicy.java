package uk.co.avocardo;

/** Pure timing and lifecycle policy. No Android or network side effects. */
final class MonitoringPolicy {
    static final long CAPTURE_MAX_AGE_MS=45000L, IDLE_HEARTBEAT_MS=60000L, EMPTY_IDLE_HEARTBEAT_MS=90000L, WATCHDOG_MS=15000L, REBIND_MIN_MS=60000L;
    static final long ACTIVE_CAPTURE_MS=3000L, EMPTY_CAPTURE_MS=10000L;
    // Android may defer timer execution while the display is off. Allow
    // ordinary scheduling jitter without requesting a wake lock or exemption.
    // Keep the application heartbeat and capture freshness bounds unchanged.
    static final int MQTT_KEEPALIVE_SECONDS=120;
    static final long CAPTURE_RECOVERY_AWAKE_GRACE_MS=15000L;
    static long captureDelay(boolean successful,boolean enabled,int matchingSessions,boolean readerEnabled,boolean eventsRegistered){
        // Keep the original cadence for uncertain captures, existing sessions,
        // TiviMate accessibility observations, and devices without callbacks.
        return successful&&eventsRegistered&&(!enabled||matchingSessions==0&&!readerEnabled)?EMPTY_CAPTURE_MS:ACTIVE_CAPTURE_MS;
    }
    // A saved preference is not evidence that Android has bound the reader.
    static boolean readerActive(boolean connected,boolean optedIn,boolean monitor,boolean sourceEnabled){
        return connected&&optedIn&&monitor&&sourceEnabled;
    }
    static long plexPollDelay(boolean foreground){return foreground?2000L:10000L;}
    // Only expedite a scheduled idle fallback when a Plex event actually arrives.
    static boolean expediteReader(boolean enabled,boolean idleFallback,boolean alreadyQueued){
        return enabled&&idleFallback&&!alreadyQueued;
    }
    static final String AUTHORIZED="persistent_monitor_authorized";
    static boolean serviceAllowed(boolean authorized,boolean monitor,boolean secureReady){return authorized&&monitor&&secureReady;}
    static boolean freshCapture(boolean populated,long captured,long now){return populated&&captured>=0&&now>=captured&&now-captured<=CAPTURE_MAX_AGE_MS;}
    // Diagnostic classification only: suspend can exhaust elapsed freshness
    // while the listener has had less than a freshness window of awake time.
    static boolean staleAfterSuspend(boolean populated,long capturedElapsed,long capturedUptime,long elapsed,long uptime){
        return populated&&capturedElapsed>=0&&elapsed>=capturedElapsed&&elapsed-capturedElapsed>CAPTURE_MAX_AGE_MS
            &&capturedUptime>=0&&uptime>=capturedUptime&&uptime-capturedUptime<=CAPTURE_MAX_AGE_MS;
    }
    // Only a known empty idle handset may defer an offline announcement once
    // after suspension. Stale media is never republished.
    static final long IDLE_RESUME_GRACE_MS=2000L;
    static boolean idleResumeEligible(boolean standby,boolean suspended,boolean knownEmptyBlank,boolean online,boolean listenerReady){
        return standby&&suspended&&knownEmptyBlank&&online&&listenerReady;
    }
    static boolean idleResumePending(long now,long deadline){return deadline>=0&&now<deadline;}
    static boolean needsPlaceholder(boolean allArtworkKnown,byte[] last){return !allArtworkKnown||last!=null;}
    static boolean due(long now,long previous,long interval){return previous<0||now<previous||now-previous>=interval;}
    static boolean recoveryAllowed(boolean granted,boolean monitor,boolean secureReady){
        return granted&&monitor&&secureReady;
    }
    static boolean ownsCapture(Object active,Object candidate){return candidate!=null&&active==candidate;}
    static boolean watchdogRebind(boolean ready,boolean stale,boolean attempted,long now,long lastRebind){
        return (!ready||stale&&attempted)&&due(now,lastRebind,REBIND_MIN_MS);
    }
    // Elapsed realtime includes suspended time; uptime does not. Give an
    // already-bound listener actual awake execution time before unbinding it.
    static boolean captureRecoveryGracePassed(long uptime,long requestedUptime){
        return requestedUptime>=0&&uptime>=requestedUptime&&uptime-requestedUptime>=CAPTURE_RECOVERY_AWAKE_GRACE_MS;
    }
    // Paused journals never record or publish; keep queue diagnostics bounded.
    static boolean pausedJournalCheckDue(long now,long last){return due(now,last,15000L);}
    static boolean heartbeatDue(long now,long last){return due(now,last,IDLE_HEARTBEAT_MS);}
    // A local network may be usable without Internet or a default route.
    // Negative count means unavailable information, never permission to suppress.
    static boolean definitelyOffline(boolean defaultNetwork,int networkCount){
        return !defaultNetwork&&networkCount==0;
    }
    // Preserve a working transport across route notifications. A disconnected
    // client may retry early on a usable route, with the existing cooldown.
    static boolean retryForRoute(boolean connected){return !connected;}
    static final long DISCOVERY_REFRESH_MS=1800000L, DISCOVERY_SUBSCRIBED_REFRESH_MS=3600000L, DISCOVERY_VERIFIED_BIRTH_REFRESH_MS=7200000L, DISCOVERY_BIRTH_MIN_MS=30000L;
    static boolean discoveryDue(long now,long completed){return discoveryDue(now,completed,false,false);}
    static boolean discoveryDue(long now,long completed,boolean subscribed,boolean observedBirth){
        return due(now,completed,!subscribed?DISCOVERY_REFRESH_MS:observedBirth?DISCOVERY_VERIFIED_BIRTH_REFRESH_MS:DISCOVERY_SUBSCRIBED_REFRESH_MS);
    }
    static boolean discoveryBirthDue(boolean pending,long now,long completed){return pending&&due(now,completed,DISCOVERY_BIRTH_MIN_MS);}
    static boolean haBirth(String topic,byte[] payload,boolean retained){return !retained&&"homeassistant/status".equals(topic)&&java.util.Arrays.equals(payload,new byte[]{'o','n','l','i','n','e'});}
    // Retry only on the existing bridge worker, with a bounded backoff.
    static long retiredClientRetryDelay(int failures){return Math.min(30000L,3000L*(1L<<Math.min(Math.max(0,failures-1),4)));}
    static long mqttRetryDelay(int consecutiveFailures){
        return Math.min(300000L,3000L*(1L<<Math.min(Math.max(0,consecutiveFailures-1),7)));
    }
    static boolean publishState(boolean freshConnection,boolean available,boolean semanticChanged,
                                boolean progressChanged,long now,long lastPublish){
        return publishState(freshConnection,available,semanticChanged,progressChanged,now,lastPublish,false);
    }
    // Only explicitly empty, artwork-free idle uses the longer heartbeat. The
    // Player's 180-second freshness bound leaves room for capture age/jitter.
    static long heartbeatInterval(boolean blankIdle){return blankIdle?EMPTY_IDLE_HEARTBEAT_MS:IDLE_HEARTBEAT_MS;}
    static boolean publishState(boolean freshConnection,boolean available,boolean semanticChanged,
                                boolean progressChanged,long now,long lastPublish,boolean blankIdle){
        return freshConnection||!available||semanticChanged
            ||progressChanged&&due(now,lastPublish,10000L)||due(now,lastPublish,heartbeatInterval(blankIdle));
    }
    static final long ROUTE_RECOVERY_MIN_MS=5000L;
    // Bound refresh requests when notification access is missing or the device
    // is asleep. The normal listener/service watchdog remains authoritative.
    static boolean captureRefreshDue(long now,long last){return due(now,last,5000L);}
    static boolean wakeAfterCapture(java.util.concurrent.atomic.AtomicBoolean waiting,boolean enabled,boolean populated){
        return enabled&&populated&&waiting.getAndSet(false);
    }
    static boolean routeRecoveryDue(boolean routeChanged,long now,long last){return routeChanged&&due(now,last,ROUTE_RECOVERY_MIN_MS);}
    // Consume only a due signal. An event inside the cooldown remains pending.
    static boolean consumeRouteRecovery(java.util.concurrent.atomic.AtomicBoolean pending,long now,long last){
        return routeRecoveryDue(pending.get(),now,last)&&pending.getAndSet(false);
    }
}
