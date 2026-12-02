package com.smartkrishi.pricefeed;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs the data.gov.in import on the schedule in application.yml (app.data-gov-in.cron,
 * Indian time). Without an API key in .env it does nothing.
 * The backend must be running at that time: if the laptop is off, use "Import now" later.
 */
@Configuration
@EnableScheduling
public class PriceFeedScheduler {

    private final PriceFeedService feed;

    public PriceFeedScheduler(PriceFeedService feed) {
        this.feed = feed;
    }

    @Scheduled(cron = "${app.data-gov-in.cron:-}", zone = "${app.data-gov-in.zone:Asia/Kolkata}")
    public void daily() {
        feed.runAutomatic();
    }
}
