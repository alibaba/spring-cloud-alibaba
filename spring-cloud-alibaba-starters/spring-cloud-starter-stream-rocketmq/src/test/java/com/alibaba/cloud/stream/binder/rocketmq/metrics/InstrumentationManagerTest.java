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

package com.alibaba.cloud.stream.binder.rocketmq.metrics;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.alibaba.cloud.stream.binder.rocketmq.actuator.RocketMQBinderHealthIndicator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link InstrumentationManager} and {@link RocketMQBinderHealthIndicator}.
 */
class InstrumentationManagerTest {

	@BeforeEach
	@AfterEach
	@SuppressWarnings("unchecked")
	void clearRegistry() throws Exception {
		Field field = InstrumentationManager.class
				.getDeclaredField("HEALTH_INSTRUMENTATIONS");
		field.setAccessible(true);
		Map<?, ?> map = (Map<?, ?>) field.get(null);
		map.clear();
	}

	@Test
	void failedInstrumentationReportsHealthDown() {
		Instrumentation failed = new Instrumentation("failed-topic");
		failed.markStartFailed(new RuntimeException("broker unreachable"));

		InstrumentationManager.addHealthInstrumentation(failed);

		assertThat(InstrumentationManager.getHealthInstrumentations()).hasSize(1);
		Health health = new RocketMQBinderHealthIndicator().health();
		assertThat(health.getStatus()).isEqualTo(Status.DOWN);
	}

	@Test
	void healthyInstrumentationReportsHealthUp() {
		Instrumentation healthy = new Instrumentation("healthy-topic");
		healthy.markStartedSuccessfully();

		InstrumentationManager.addHealthInstrumentation(healthy);

		assertThat(InstrumentationManager.getHealthInstrumentations()).hasSize(1);
		Health health = new RocketMQBinderHealthIndicator().health();
		assertThat(health.getStatus()).isEqualTo(Status.UP);
	}

	@Test
	void duplicateInstrumentationThrows() {
		Instrumentation first = new Instrumentation("dup-topic");
		Instrumentation second = new Instrumentation("dup-topic");

		InstrumentationManager.addHealthInstrumentation(first);

		assertThatThrownBy(() -> InstrumentationManager.addHealthInstrumentation(second))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void concurrentRegistrationRetainsAllDistinctEntries() throws Exception {
		int threads = 16;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CyclicBarrier barrier = new CyclicBarrier(threads);
		CountDownLatch done = new CountDownLatch(threads);

		try {
			for (int i = 0; i < threads; i++) {
				String topic = "concurrent-topic-" + i;
				pool.submit(() -> {
					try {
						Instrumentation inst = new Instrumentation(topic);
						inst.markStartedSuccessfully();
						barrier.await();
						InstrumentationManager.addHealthInstrumentation(inst);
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

		assertThat(InstrumentationManager.getHealthInstrumentations()).hasSize(threads);
	}

}
