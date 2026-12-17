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

import java.util.List;

import com.alibaba.cloud.nacos.NacosConfigManager;
import com.alibaba.cloud.nacos.NacosConfigProperties;
import com.alibaba.cloud.nacos.client.NacosPropertySource;
import com.alibaba.cloud.nacos.client.NacosPropertySourceBuilder;
import com.alibaba.cloud.nacos.configdata.NacosConfigDataLoader;
import com.alibaba.cloud.nacos.configdata.NacosConfigDataResource;
import com.alibaba.cloud.nacos.configdata.NacosConfigDataResource.NacosItemConfig;
import com.alibaba.nacos.api.config.ConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.boot.BootstrapRegistry;
import org.springframework.boot.DefaultBootstrapContext;
import org.springframework.boot.context.config.ConfigData;
import org.springframework.boot.context.config.ConfigDataLoaderContext;
import org.springframework.boot.context.config.Profiles;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.logging.DeferredLogs;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Refresh keeps the file extension of sources created by the real loaders (#4337, #4331).
 *
 * <p>
 * Unlike tests that set the suffix by hand, the initial {@link NacosPropertySource} here
 * is produced by the real loaders, so the test fails if a loader forgets to record the
 * suffix.
 */
class NacosConfigDataLoaderRefreshSuffixTest {

	private static final String GROUP = "DEFAULT_GROUP";

	private ConfigService configService;

	private NacosConfigManager configManager;

	private NacosPropertySourceRefreshListener listener;

	private MutablePropertySources propertySources;

	@BeforeEach
	void setup() {
		configManager = mock(NacosConfigManager.class);
		configService = mock(ConfigService.class);
		ConfigurableApplicationContext ctx = mock(ConfigurableApplicationContext.class);
		ConfigurableEnvironment env = mock(ConfigurableEnvironment.class);
		propertySources = new MutablePropertySources();
		NacosConfigProperties props = new NacosConfigProperties();
		when(configManager.getConfigService()).thenReturn(configService);
		when(configManager.getNacosConfigProperties()).thenReturn(props);
		when(ctx.getEnvironment()).thenReturn(env);
		when(env.getPropertySources()).thenReturn(propertySources);
		when(ctx.containsBean("nacosConfigSpringCloudRefreshEventListener")).thenReturn(false);
		listener = new NacosPropertySourceRefreshListener(configManager);
		listener.setApplicationContext(ctx);
		listener.handle(mock(ApplicationReadyEvent.class));
	}

	@AfterEach
	void cleanup() {
		for (String s : new String[] { "yml", "json", "xml", "properties" }) {
			NacosSnapshotConfigManager.removeConfigSnapshot("repro." + s, GROUP);
		}
	}

	@Test
	void configDataYmlRefresh() throws Exception {
		checkConfigData("yml", "app.name", "app.port", "app:\n  name: old\n  port: 8080",
				"app:\n  name: new\n  port: 9090");
	}

	@Test
	void configDataJsonRefresh() throws Exception {
		checkConfigData("json", "app.name", "app.port", "{\"app\":{\"name\":\"old\",\"port\":8080}}",
				"{\"app\":{\"name\":\"new\",\"port\":9090}}");
	}

	@Test
	void configDataXmlRefresh() throws Exception {
		checkConfigData("xml", "config.app.name", "config.app.port",
				"<config><app><name>old</name><port>8080</port></app></config>",
				"<config><app><name>new</name><port>9090</port></app></config>");
	}

	@Test
	void configDataYmlTwoConsecutiveRefreshes() throws Exception {
		String dataId = "repro.yml";
		propertySources.addLast(loadViaConfigData(dataId, "yml", "app:\n  name: v0\n  port: 1"));
		refresh(dataId, "app:\n  name: v1\n  port: 2");
		assertThat(get(dataId).getProperty("app.name")).as("after 1st refresh").isEqualTo("v1");
		refresh(dataId, "app:\n  name: v2\n  port: 3");
		assertThat(get(dataId).getProperty("app.name")).as("after 2nd refresh").isEqualTo("v2");
		assertThat(String.valueOf(get(dataId).getProperty("app.port"))).isEqualTo("3");
	}

	@Test
	void bootstrapBuilderYmlRefresh() throws Exception {
		String dataId = "repro.yml";
		when(configService.getConfig(dataId, GROUP, 3000L)).thenReturn("app:\n  name: old\n  port: 8080");
		NacosPropertySource loaded = new NacosPropertySourceBuilder(configService, 3000L).build(dataId, GROUP, "yml",
				true);
		propertySources.addLast(loaded);
		assertThat(loaded.getProperty("app.name")).isEqualTo("old");
		refresh(dataId, "app:\n  name: new\n  port: 9090");
		assertThat(get(dataId).getProperty("app.name")).as("bootstrap yml app.name after refresh").isEqualTo("new");
	}

	@Test
	void configDataPropertiesRefreshStillWorks() throws Exception {
		checkConfigData("properties", "app.name", "app.port", "app.name=old\napp.port=8080\n",
				"app.name=new\napp.port=9090\n");
	}

	private void checkConfigData(String suffix, String nameKey, String portKey, String initial, String updated)
			throws Exception {
		String dataId = "repro." + suffix;
		NacosPropertySource loaded = loadViaConfigData(dataId, suffix, initial);
		propertySources.addLast(loaded);
		assertThat(loaded.getProperty(nameKey)).isEqualTo("old");

		refresh(dataId, updated);
		assertThat(get(dataId).getProperty(nameKey)).as(suffix + " " + nameKey + " after refresh").isEqualTo("new");
		assertThat(String.valueOf(get(dataId).getProperty(portKey))).as(suffix + " " + portKey + " after refresh")
			.isEqualTo("9090");
	}

	private NacosPropertySource loadViaConfigData(String dataId, String suffix, String content) throws Exception {
		when(configService.getConfig(dataId, GROUP, 3000L)).thenReturn(content);
		NacosConfigProperties properties = new NacosConfigProperties();
		properties.setTimeout(3000);
		DefaultBootstrapContext bc = new DefaultBootstrapContext();
		bc.register(Binder.class, BootstrapRegistry.InstanceSupplier.of(Binder.get(new MockEnvironment())));
		bc.register(NacosConfigManager.class, BootstrapRegistry.InstanceSupplier.of(configManager));
		bc.register(NacosConfigProperties.class, BootstrapRegistry.InstanceSupplier.of(properties));
		ConfigDataLoaderContext context = () -> bc;
		NacosConfigDataResource resource = new NacosConfigDataResource(properties, false, mock(Profiles.class),
				new DeferredLogs().getLog(getClass()), new NacosItemConfig(GROUP, dataId, suffix, true, ""));
		ConfigData data = new NacosConfigDataLoader(new DeferredLogs()).load(context, resource);
		List<PropertySource<?>> list = data.getPropertySources();
		assertThat(list).hasSize(1);
		assertThat(list.get(0)).isInstanceOf(NacosPropertySource.class);
		NacosSnapshotConfigManager.removeConfigSnapshot(dataId, GROUP);
		return (NacosPropertySource) list.get(0);
	}

	private void refresh(String dataId, String content) throws Exception {
		NacosSnapshotConfigManager.removeConfigSnapshot(dataId, GROUP);
		when(configService.getConfig(dataId, GROUP, 3000L)).thenReturn(content);
		NacosConfigRefreshEvent event = new NacosConfigRefreshEvent(this, null,
				String.join(NacosConfigProperties.COMMAS, dataId, GROUP));
		event.setDataId(dataId);
		event.setGroup(GROUP);
		listener.handle(event);
	}

	private NacosPropertySource get(String dataId) {
		return (NacosPropertySource) propertySources.get(String.join(NacosConfigProperties.COMMAS, dataId, GROUP));
	}

}
