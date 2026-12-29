/*
 * Copyright 2013-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.alibaba.cloud.circuitbreaker.sentinel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency regression test ensuring parallel circuit breaker creation does not drop
 * {@link DegradeRule} entries.
 */
class SentinelCircuitBreakerConcurrencyTest {

	@BeforeEach
	void setup() {
		DegradeRuleManager.loadRules(new ArrayList<>());
	}

	@Test
	void concurrentCreationPreservesAllDegradeRules() throws Exception {
		int rounds = 5;
		int threads = 16;

		for (int round = 0; round < rounds; round++) {
			DegradeRuleManager.loadRules(new ArrayList<>());
			ExecutorService pool = Executors.newFixedThreadPool(threads);
			CyclicBarrier barrier = new CyclicBarrier(threads);
			CountDownLatch done = new CountDownLatch(threads);
			List<String> resources = new ArrayList<>();

			try {
				for (int i = 0; i < threads; i++) {
					String resource = "concurrent-svc-" + round + "-" + i;
					resources.add(resource);
					boolean reactive = (i % 2 == 1);
					pool.submit(() -> {
						try {
							DegradeRule rule = new DegradeRule(resource)
									.setGrade(RuleConstant.DEGRADE_GRADE_EXCEPTION_COUNT)
									.setCount(5)
									.setTimeWindow(10);
							barrier.await();
							if (reactive) {
								new ReactiveSentinelCircuitBreaker(resource,
										Collections.singletonList(rule));
							}
							else {
								new SentinelCircuitBreaker(resource,
										Collections.singletonList(rule));
							}
						}
						catch (Exception e) {
							throw new RuntimeException(e);
						}
						finally {
							done.countDown();
						}
					});
				}
				assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
			}
			finally {
				pool.shutdownNow();
			}

			for (String resource : resources) {
				assertThat(DegradeRuleManager.hasConfig(resource))
						.as("Expected degrade rule to be retained for %s", resource)
						.isTrue();
			}
		}
	}

}
