package com.expensetracker.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Switches on @Scheduled jobs (used by SessionCleanupJob). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
