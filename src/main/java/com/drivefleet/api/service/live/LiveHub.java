package com.drivefleet.api.service.live;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Server-sent events to the open dashboards of each company (the live map and alerts). Kept in memory, so it serves
 * one API instance; the system design moves this to Redis pub/sub when there are several.
 */
@Slf4j
@Component
public class LiveHub {

    /** A dashboard reconnects by itself (EventSource) when the stream times out. */
    static final long TIMEOUT_MS = 30 * 60 * 1000L;
    static final int MAX_STREAMS_PER_COMPANY = 50;

    private final Map<Long, List<SseEmitter>> streams = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long companyId) {
        List<SseEmitter> list = streams.computeIfAbsent(companyId, id -> new CopyOnWriteArrayList<>());
        while (list.size() >= MAX_STREAMS_PER_COMPANY) {
            SseEmitter oldest = list.remove(0);
            oldest.complete();
        }
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        list.add(emitter);
        Runnable remove = () -> list.remove(emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        try {
            emitter.send(SseEmitter.event().name("hello").data("{}"));
        } catch (IOException e) {
            remove.run();
        }
        return emitter;
    }

    /**
     * Sends to every open dashboard of the company, once the current transaction (if any) has committed. The data is
     * made at send time, so it can read what was just stored.
     */
    public void publish(Long companyId, String name, Supplier<?> data) {
        Runnable send = () -> {
            try {
                Object value = data.get();
                if (value != null) {
                    send(companyId, name, value);
                }
            } catch (RuntimeException e) {
                log.warn("Live update {} for company {} failed: {}", name, companyId, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    public boolean hasListeners(Long companyId) {
        List<SseEmitter> list = streams.get(companyId);
        return list != null && !list.isEmpty();
    }

    private void send(Long companyId, String name, Object data) {
        List<SseEmitter> list = streams.get(companyId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(name).data(data));
            } catch (Exception e) {
                list.remove(emitter);
                emitter.completeWithError(e);
            }
        }
    }

    /** A comment line now and then keeps proxies from closing a quiet stream. */
    @Scheduled(fixedDelay = 25_000)
    void keepAlive() {
        streams.forEach((companyId, list) -> {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (Exception e) {
                    list.remove(emitter);
                }
            }
        });
    }
}
