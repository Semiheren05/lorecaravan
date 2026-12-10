package com.semiheren.lorecaravan;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

/** Runs {@code @Async} methods (mail sending) on the caller thread so that tests are deterministic. */
@TestConfiguration(proxyBeanMethods = false)
class SyncAsyncTestConfiguration {

    @Bean(name = "taskExecutor")
    TaskExecutor taskExecutor() {
        return new SyncTaskExecutor();
    }
}
