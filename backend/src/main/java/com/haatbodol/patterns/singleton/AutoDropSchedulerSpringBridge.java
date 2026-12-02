package com.haatbodol.patterns.singleton;

import com.haatbodol.patterns.observer.MarketplaceEventSubject;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Spring bridge that connects Spring Boot's {@code @Scheduled} lifecycle and
 * {@link MarketplaceEventSubject} bean to the pure GoF Singleton {@link AutoDropScheduler},
 * ensuring Spring never instantiates a second scheduler instance via reflection.
 */
@Component
public class AutoDropSchedulerSpringBridge {

    public AutoDropSchedulerSpringBridge(MarketplaceEventSubject eventSubject) {
        AutoDropScheduler.getInstance().setEventSubject(eventSubject);
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void scheduledAutoDropCycle() {
        AutoDropScheduler.getInstance().runDueDrops();
    }
}
