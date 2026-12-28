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

package com.alibaba.cloud.stream.binder.rocketmq;

import java.util.Collections;

import com.alibaba.cloud.stream.binder.rocketmq.integration.inbound.RocketMQConsumerFactory;
import com.alibaba.cloud.stream.binder.rocketmq.integration.inbound.pull.RocketMQMessageSource;
import com.alibaba.cloud.stream.binder.rocketmq.properties.RocketMQConsumerProperties;
import org.apache.rocketmq.client.consumer.DefaultLitePullConsumer;
import org.apache.rocketmq.client.consumer.MessageSelector;
import org.apache.rocketmq.client.exception.MQClientException;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import org.springframework.cloud.stream.binder.ExtendedConsumerProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link RocketMQMessageSource} startup failure handling.
 */
public class RocketMQMessageSourceTests {

	@Test
	public void failedStartDoesNotMarkRunningAndAllowsRetry() throws Exception {
		DefaultLitePullConsumer failingConsumer = mock(DefaultLitePullConsumer.class);
		doThrow(new MQClientException("subscribe failed", null))
			.when(failingConsumer)
			.subscribe(anyString(), any(MessageSelector.class));

		DefaultLitePullConsumer succeedingConsumer = mock(DefaultLitePullConsumer.class);
		when(succeedingConsumer.fetchMessageQueues(anyString()))
			.thenReturn(Collections.emptySet());

		ExtendedConsumerProperties<RocketMQConsumerProperties> props =
				new ExtendedConsumerProperties<>(new RocketMQConsumerProperties());
		RocketMQMessageSource source = new RocketMQMessageSource("topic", props);

		try (MockedStatic<RocketMQConsumerFactory> factory =
				mockStatic(RocketMQConsumerFactory.class)) {
			factory.when(() -> RocketMQConsumerFactory.initPullConsumer(anyString(), any()))
				.thenReturn(failingConsumer, succeedingConsumer);

			source.start();
			assertThat(source.isRunning()).isFalse();
			verify(failingConsumer).shutdown();

			// A failed start must not block a later retry.
			source.start();
			assertThat(source.isRunning()).isTrue();
			factory.verify(
					() -> RocketMQConsumerFactory.initPullConsumer(anyString(), any()),
					times(2));
		}
	}

}
