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

package com.alibaba.cloud.seata.webflux;

import java.util.concurrent.atomic.AtomicReference;

import org.apache.seata.core.context.RootContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link SeataWebFilter}.
 */
class SeataWebFilterTest {

	@AfterEach
	void cleanup() {
		RootContext.unbind();
	}

	@Test
	void doesNotLeakThreadLocalXidAcrossSchedulerHop() {
		String expectedXid = "127.0.0.1:8091:999999";
		MockServerWebExchange exchange = MockServerWebExchange.from(
				MockServerHttpRequest.get("/test")
						.header(RootContext.KEY_XID, expectedXid)
						.build());

		AtomicReference<String> downstreamThread = new AtomicReference<>();
		AtomicReference<String> contextXid = new AtomicReference<>();
		WebFilterChain chain = ex -> Mono.<Void>deferContextual(ctx -> {
			downstreamThread.set(Thread.currentThread().getName());
			contextXid.set(ctx.getOrDefault(RootContext.KEY_XID, null));
			return Mono.empty();
		}).subscribeOn(Schedulers.parallel());

		String callerThread = Thread.currentThread().getName();
		new SeataWebFilter().filter(exchange, chain).block();

		assertThat(downstreamThread.get()).isNotEqualTo(callerThread);
		assertThat(contextXid.get()).isEqualTo(expectedXid);
		assertThat(RootContext.getXID()).isNull();
	}

	@Test
	void preservesPreExistingXidOnCallerThread() {
		String existingXid = "127.0.0.1:8091:111111";
		String incomingXid = "127.0.0.1:8091:222222";
		RootContext.bind(existingXid);

		MockServerWebExchange exchange = MockServerWebExchange.from(
				MockServerHttpRequest.get("/test")
						.header(RootContext.KEY_XID, incomingXid)
						.build());
		WebFilterChain chain = ex -> Mono.empty();

		new SeataWebFilter().filter(exchange, chain).block();

		assertThat(RootContext.getXID()).isEqualTo(existingXid);
	}

	@Test
	void ignoresBlankHeader() {
		MockServerWebExchange exchange = MockServerWebExchange.from(
				MockServerHttpRequest.get("/test")
						.header(RootContext.KEY_XID, "   ")
						.build());
		WebFilterChain chain = ex -> Mono.empty();

		new SeataWebFilter().filter(exchange, chain).block();

		assertThat(RootContext.getXID()).isNull();
	}

}
