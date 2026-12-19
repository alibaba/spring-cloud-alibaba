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

package com.alibaba.cloud.nacos.refresh;

import java.lang.reflect.Field;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import org.springframework.beans.BeansException;
import org.springframework.boot.context.properties.ConfigurationPropertiesBean;
import org.springframework.cloud.context.environment.EnvironmentChangeEvent;
import org.springframework.cloud.context.properties.ConfigurationPropertiesBeans;
import org.springframework.cloud.context.properties.ConfigurationPropertiesRebinder;
import org.springframework.context.ApplicationContext;
import org.springframework.util.ReflectionUtils;

/**
 * Extend {@link ConfigurationPropertiesRebinder}.
 * <p>
 * Spring team doesn't seem to support single {@link ConfigurationPropertiesBean} refresh.
 * <p>
 * SmartConfigurationPropertiesRebinder can refresh specific
 * {@link ConfigurationPropertiesBean} base on the change keys.
 * <p>
 * <strong> NOTE: We still use Spring's default behavior (full refresh) as default
 * behavior, This feature can be considered an advanced feature, it may not be as stable
 * as the default behavior. </strong>
 *
 * @author freeman
 * @since 2021.0.1.1
 */
public class SmartConfigurationPropertiesRebinder
		extends ConfigurationPropertiesRebinder {

	private final Map<String, ConfigurationPropertiesBean> beanMap;

	private @Nullable ApplicationContext applicationContext;

	private @Nullable RefreshBehavior refreshBehavior;

	public SmartConfigurationPropertiesRebinder(ConfigurationPropertiesBeans beans) {
		super(beans);
		this.beanMap = getBeanMap(beans);
	}

	@Override
	public void setApplicationContext(ApplicationContext applicationContext)
			throws BeansException {
		super.setApplicationContext(applicationContext);
		this.applicationContext = applicationContext;
		this.refreshBehavior = this.applicationContext.getEnvironment().getProperty(
				"spring.cloud.nacos.config.refresh-behavior", RefreshBehavior.class,
				RefreshBehavior.ALL_BEANS);
	}

	@Override
	public void onApplicationEvent(EnvironmentChangeEvent event) {
		if (this.applicationContext == null) {
			return;
		}
		if (this.applicationContext.equals(event.getSource())
				// Backwards compatible
				|| event.getKeys().equals(event.getSource())) {
			switch (refreshBehavior != null ? refreshBehavior : RefreshBehavior.ALL_BEANS) {
			case SPECIFIC_BEAN -> rebindSpecificBean(event);
			default -> rebind();
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, ConfigurationPropertiesBean> getBeanMap(
			ConfigurationPropertiesBeans beans) {
		Field field = ReflectionUtils.findField(beans.getClass(), "beans");
		if (field != null) {
			ReflectionUtils.makeAccessible(field);
			if (ReflectionUtils.getField(field, beans) instanceof Map<?, ?> registry) {
				return (Map<String, ConfigurationPropertiesBean>) registry;
			}
		}
		return Map.of();
	}

	private void rebindSpecificBean(EnvironmentChangeEvent event) {
		// Snapshot registered beans before rebinding can initialize other lazy beans.
		Map.copyOf(this.beanMap).forEach((name, bean) -> {
			String prefix = bean.getAnnotation().prefix();
			if (event.getKeys().stream().anyMatch(key -> matchesPrefix(key, prefix))) {
				rebind(name);
			}
		});
	}

	private static boolean matchesPrefix(String key, String prefix) {
		if (!key.startsWith(prefix)) {
			return false;
		}
		int length = prefix.length();
		return length == 0 || key.length() == length || key.charAt(length) == '.'
				|| key.charAt(length) == '[';
	}

}
