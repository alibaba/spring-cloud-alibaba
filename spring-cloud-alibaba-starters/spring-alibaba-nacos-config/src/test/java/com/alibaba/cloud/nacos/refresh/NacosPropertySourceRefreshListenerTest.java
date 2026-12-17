/*
 * Copyright 2013-2025 the original author or authors.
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

package com.alibaba.cloud.nacos.refresh;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import com.alibaba.cloud.nacos.NacosConfigManager;
import com.alibaba.cloud.nacos.NacosConfigProperties;
import com.alibaba.cloud.nacos.client.NacosPropertySource;
import com.alibaba.cloud.nacos.parser.NacosDataParserHandler;
import com.alibaba.nacos.api.config.ConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Tests for suffix-aware refresh in {@link NacosPropertySourceRefreshListener}.
 *
 * <p>
 * The initial sources here are created directly with the suffix set by hand; refresh of
 * sources produced by the real ConfigData loader and builder is covered by
 * {@link NacosConfigDataLoaderRefreshSuffixTest}.
 *
 * @see <a href="https://github.com/alibaba/spring-cloud-alibaba/issues/4337">#4337</a>
 */
class NacosPropertySourceRefreshListenerTest {

	private static final String GROUP = "DEFAULT_GROUP";

	private NacosConfigManager nacosConfigManager;

	private ConfigService configService;

	private NacosPropertySourceRefreshListener listener;

	private MutablePropertySources propertySources;

	@BeforeEach
	void setup() {
		nacosConfigManager = Mockito.mock(NacosConfigManager.class);
		configService = Mockito.mock(ConfigService.class);
		ConfigurableApplicationContext applicationContext = Mockito.mock(ConfigurableApplicationContext.class);
		ConfigurableEnvironment environment = Mockito.mock(ConfigurableEnvironment.class);
		propertySources = new MutablePropertySources();
		NacosConfigProperties props = new NacosConfigProperties();
		when(nacosConfigManager.getConfigService()).thenReturn(configService);
		when(nacosConfigManager.getNacosConfigProperties()).thenReturn(props);
		when(applicationContext.getEnvironment()).thenReturn(environment);
		when(environment.getPropertySources()).thenReturn(propertySources);
		when(applicationContext.containsBean("nacosConfigSpringCloudRefreshEventListener")).thenReturn(false);
		listener = new NacosPropertySourceRefreshListener(nacosConfigManager);
		listener.setApplicationContext(applicationContext);
		listener.handle(Mockito.mock(ApplicationReadyEvent.class));
	}

	@AfterEach
	void cleanup() {
		for (String suffix : new String[] { "yml", "yaml", "json", "xml" }) {
			NacosSnapshotConfigManager.removeConfigSnapshot("app." + suffix, GROUP);
		}
		NacosSnapshotConfigManager.removeConfigSnapshot("app", GROUP);
	}

	@Test
	void refreshUsesYmlAndYamlSuffix() throws Exception {
		checkRefresh("yml", "app:\n  name: new\n  port: 9090", "app.name", "app.port");
		checkRefresh("yaml", "app:\n  name: new\n  port: 9090", "app.name", "app.port");
	}

	@Test
	void refreshUsesJsonSuffix() throws Exception {
		checkRefresh("json", "{\"app\":{\"name\":\"new\",\"port\":9090}}", "app.name", "app.port");
	}

	@Test
	void refreshUsesXmlSuffix() throws Exception {
		checkRefresh("xml", "<config><app><name>new</name><port>9090</port></app></config>", "config.app.name",
				"config.app.port");
	}

	@Test
	void refreshFallsBackToPropertiesWhenSuffixIsNull() throws Exception {
		NacosPropertySource ps = new NacosPropertySource(Collections.emptyList(), GROUP, "app", new Date(), true);
		propertySources.addFirst(ps);
		when(configService.getConfig("app", GROUP, 3000L)).thenReturn("key=value");

		refresh("app");

		NacosPropertySource refreshed = getSource("app");
		assertThat(refreshed.getSuffix()).isEqualTo("properties");
		assertThat(refreshed.getProperty("key")).isEqualTo("value");
	}

	@Test
	void consecutiveRefreshesPreserveSuffix() throws Exception {
		checkConsecutiveRefreshes("yml", "key: first", "key: second", "key");
		checkConsecutiveRefreshes("json", "{\"app\":{\"name\":\"first\"}}", "{\"app\":{\"name\":\"second\"}}",
				"app.name");
		checkConsecutiveRefreshes("xml", "<config><app><name>first</name></app></config>",
				"<config><app><name>second</name></app></config>", "config.app.name");
	}

	private void checkRefresh(String suffix, String updated, String nameKey, String portKey) throws Exception {
		String dataId = "app." + suffix;
		addSource(dataId, suffix);
		when(configService.getConfig(dataId, GROUP, 3000L)).thenReturn(updated);

		refresh(dataId);

		NacosPropertySource refreshed = getSource(dataId);
		assertThat(refreshed.getSuffix()).as(suffix + " suffix").isEqualTo(suffix);
		assertThat(refreshed.getProperty(nameKey)).as(suffix + " " + nameKey).isEqualTo("new");
		assertThat(String.valueOf(refreshed.getProperty(portKey))).as(suffix + " " + portKey).isEqualTo("9090");
	}

	private void checkConsecutiveRefreshes(String suffix, String first, String second, String key) throws Exception {
		String dataId = "app." + suffix;
		addSource(dataId, suffix);
		when(configService.getConfig(dataId, GROUP, 3000L)).thenReturn(first, second);

		refresh(dataId);
		NacosPropertySource firstReplacement = getSource(dataId);
		assertThat(firstReplacement.getSuffix()).as(suffix + " suffix after 1st refresh").isEqualTo(suffix);
		assertThat(firstReplacement.getProperty(key)).as(suffix + " " + key + " after 1st refresh").isEqualTo("first");

		refresh(dataId);
		NacosPropertySource secondReplacement = getSource(dataId);
		assertThat(secondReplacement.getSuffix()).as(suffix + " suffix after 2nd refresh").isEqualTo(suffix);
		assertThat(secondReplacement.getProperty(key)).as(suffix + " " + key + " after 2nd refresh")
			.isEqualTo("second");
	}

	private void addSource(String dataId, String suffix) throws Exception {
		// parse the initial content with the real suffix, like the loaders do
		List<PropertySource<?>> parsed = NacosDataParserHandler.getInstance()
			.parseNacosData(GROUP + "@" + dataId, "", suffix);
		NacosPropertySource ps = new NacosPropertySource(parsed, GROUP, dataId, new Date(), true);
		ps.setSuffix(suffix);
		propertySources.addFirst(ps);
	}

	private void refresh(String dataId) {
		NacosSnapshotConfigManager.removeConfigSnapshot(dataId, GROUP);
		NacosConfigRefreshEvent event = new NacosConfigRefreshEvent(this, null,
				String.join(NacosConfigProperties.COMMAS, dataId, GROUP));
		event.setDataId(dataId);
		event.setGroup(GROUP);
		listener.handle(event);
	}

	private NacosPropertySource getSource(String dataId) {
		return (NacosPropertySource) propertySources.get(String.join(NacosConfigProperties.COMMAS, dataId, GROUP));
	}

}
