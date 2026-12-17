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

package com.alibaba.cloud.nacos.parser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ByteArrayResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for JSON root paths and recursive property flattening.
 *
 * @author Zhiqi Zhang
 */
class NacosJsonPropertySourceLoaderTests {

	@Test
	void loadsRootProperties() throws IOException {
		PropertySource<?> source = load("""
				{"port": 8080, "enabled": true, "name": "inventory"}
				""");
		assertThat(source.getProperty("port")).isEqualTo(8080);
		assertThat(source.getProperty("enabled")).isEqualTo(true);
		assertThat(source.getProperty("name")).isEqualTo("inventory");
	}

	@Test
	void flattensNestedObjectsAndIndexedArrays() throws IOException {
		PropertySource<?> source = load("""
				{"service": {"nodes": [{"host": "first"}, {"host": "second"}]},
				"ports": [8080, 9090]}
				""");
		assertThat(source.getProperty("service.nodes[0].host")).isEqualTo("first");
		assertThat(source.getProperty("service.nodes[1].host")).isEqualTo("second");
		assertThat(source.getProperty("ports[0]")).isEqualTo(8080);
		assertThat(source.getProperty("ports[1]")).isEqualTo(9090);
	}

	@Test
	void loadsAnEmptyObject() throws IOException {
		assertThat(load("{}").getSource()).isEqualTo(Collections.emptyMap());
	}

	@Test
	void keepsCommentSupport() throws IOException {
		PropertySource<?> source = load("""
				{ /* deployment settings */ "service": {"name": "inventory"} }
				""");
		assertThat(source.getProperty("service.name")).isEqualTo("inventory");
	}

	@Test
	void keepsValueAliases() throws IOException {
		PropertySource<?> source = load("""
				{"service": {"port": {"value": 8080}}}
				""");
		assertThat(source.getProperty("service.port.value")).isEqualTo(8080);
		assertThat(source.getProperty("service.port")).isEqualTo(8080);
	}

	@Test
	void leavesOtherResourceTypesToOtherLoaders() throws IOException {
		ByteArrayResource resource = new ByteArrayResource("{}".getBytes(StandardCharsets.UTF_8));
		assertThat(new NacosJsonPropertySourceLoader().load("application.json", resource)).isEmpty();
	}

	private PropertySource<?> load(String json) throws IOException {
		NacosByteArrayResource resource = new NacosByteArrayResource(json.getBytes(StandardCharsets.UTF_8));
		resource.setFilename("application.json");
		List<PropertySource<?>> sources = new NacosJsonPropertySourceLoader().load("application.json", resource);
		assertThat(sources).hasSize(1);
		return sources.get(0);
	}

}
