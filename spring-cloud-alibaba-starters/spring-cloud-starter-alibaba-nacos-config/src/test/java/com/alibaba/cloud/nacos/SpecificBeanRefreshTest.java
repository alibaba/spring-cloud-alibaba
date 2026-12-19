/*
 * Copyright 2013-2023 the original author or authors.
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

package com.alibaba.cloud.nacos;

import java.util.Set;

import com.alibaba.cloud.nacos.refresh.SmartConfigurationPropertiesRebinder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.cloud.autoconfigure.ConfigurationPropertiesRebinderAutoConfiguration;
import org.springframework.cloud.context.environment.EnvironmentChangeEvent;
import org.springframework.cloud.context.properties.ConfigurationPropertiesRebinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import static org.assertj.core.api.Assertions.assertThat;

class SpecificBeanRefreshTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withUserConfiguration(SampleConfiguration.class)
		.withBean(NacosConfigManager.class, () -> new NacosConfigManager(new NacosConfigProperties()))
		.withConfiguration(AutoConfigurations.of(NacosConfigSpringCloudAutoConfiguration.class,
				ConfigurationPropertiesRebinderAutoConfiguration.class))
		.withPropertyValues("spring.cloud.nacos.config.refresh-behavior=SPECIFIC_BEAN",
				"demo.db.url=primary", "demo.late.url=before");

	@ParameterizedTest
	@ValueSource(strings = { "demo.db-replica.url", "demo.db2.url", "demo.dbReplica.url" })
	void refresh_ignoresSiblingWithSimilarName(String changedKey) {
		runner.run(context -> {
			assertThat(context.getBean(ConfigurationPropertiesRebinder.class))
				.isInstanceOf(SmartConfigurationPropertiesRebinder.class);
			Settings db = context.getBean("db", Settings.class);
			assertThat(db.url).isEqualTo("primary");
			int initial = db.initializations;
			TestPropertyValues.of(changedKey + "=secondary").applyTo(context);
			publishChanges(context, changedKey);
			assertThat(db.initializations).isEqualTo(initial);
		});
	}

	@ParameterizedTest
	@ValueSource(strings = { "demo.db", "demo.db[0].url", "demo.db.url" })
	void refresh_matchesExactAndNestedKeysUsingFactoryMethodPrefix(String changedKey) {
		runner.run(context -> {
			Settings db = context.getBean("db", Settings.class);
			int initial = db.initializations;
			publishChanges(context, changedKey);
			assertThat(db.initializations).isEqualTo(initial + 1);
		});
	}

	@Test
	void refresh_rebindsPreviouslyInitializedLazyBean() {
		runner.run(context -> {
			assertThat(context.getBeanFactory().containsSingleton("late")).isFalse();
			Settings late = context.getBean("late", Settings.class);
			assertThat(late.url).isEqualTo("before");
			assertThat(context.getBean(ConfigurationPropertiesRebinder.class).getBeanNames())
				.contains("late");
			TestPropertyValues.of("demo.late.url=after").applyTo(context);
			publishChanges(context, "demo.late.url");
			assertThat(late.url).isEqualTo("after");
		});
	}

	@Test
	void refresh_rebindsOnlyOnceAndLeavesUnusedLazyBeanAlone() {
		runner.run(context -> {
			Settings db = context.getBean("db", Settings.class);
			int initial = db.initializations;
			TestPropertyValues.of("demo.db.url=new").applyTo(context);
			publishChanges(context, "demo.db.url", "demo.db.options[0]", "demo.late.url");
			assertThat(db.url).isEqualTo("new");
			assertThat(db.initializations).isEqualTo(initial + 1);
			assertThat(context.getBeanFactory().containsSingleton("late")).isFalse();
		});
	}

	@Test
	void refresh_rebindsUnrelatedBeansInAllBeansMode() {
		runner.withPropertyValues("spring.cloud.nacos.config.refresh-behavior=ALL_BEANS").run(context -> {
			assertThat(context.getBean(ConfigurationPropertiesRebinder.class))
				.isExactlyInstanceOf(ConfigurationPropertiesRebinder.class);
			Settings db = context.getBean("db", Settings.class);
			int initial = db.initializations;
			publishChanges(context, "other.url");
			assertThat(db.initializations).isEqualTo(initial + 1);
		});
	}

	@Test
	void refresh_matchesEmptyPrefixOnlyWhenKeysChange() {
		runner.run(context -> {
			Settings root = context.getBean("root", Settings.class);
			int initial = root.initializations;
			publishChanges(context);
			assertThat(root.initializations).isEqualTo(initial);
			publishChanges(context, "other.value");
			assertThat(root.initializations).isEqualTo(initial + 1);
		});
	}

	private void publishChanges(AssertableApplicationContext context, String... keys) {
		context.publishEvent(new EnvironmentChangeEvent(context.getSourceApplicationContext(), Set.of(keys)));
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties
	static class SampleConfiguration {

		@Bean
		@ConfigurationProperties
		Settings root() {
			return new Settings();
		}

		@Bean
		@ConfigurationProperties("demo.db")
		Settings db() {
			return new Settings();
		}

		@Bean
		@Lazy
		@ConfigurationProperties("demo.late")
		Settings late() {
			return new Settings();
		}

	}

	@ConfigurationProperties("demo.class-level")
	static class Settings implements InitializingBean {

		private String url;

		private int initializations;

		public void setUrl(String url) {
			this.url = url;
		}

		@Override
		public void afterPropertiesSet() {
			initializations++;
		}

	}

}
