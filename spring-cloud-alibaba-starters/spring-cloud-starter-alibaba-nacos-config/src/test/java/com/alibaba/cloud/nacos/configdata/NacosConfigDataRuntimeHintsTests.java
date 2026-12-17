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

package com.alibaba.cloud.nacos.configdata;

import com.alibaba.cloud.nacos.NacosConfigProperties;
import com.alibaba.cloud.nacos.SpringCloudNacosPropertiesPrefixProvider;
import org.junit.jupiter.api.Test;

import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.beans.factory.aot.AotServices;

import static org.assertj.core.api.Assertions.assertThat;

class NacosConfigDataRuntimeHintsTests {

	@Test
	void registersConfigDataBindingAndPrefixProviderHints() throws NoSuchMethodException {
		ClassLoader classLoader = getClass().getClassLoader();
		RuntimeHints hints = new RuntimeHints();
		AotServices.factories(classLoader).load(RuntimeHintsRegistrar.class)
				.forEach(registrar -> registrar.registerHints(hints, classLoader));

		assertThat(RuntimeHintsPredicates.reflection()
				.onConstructorInvocation(NacosConfigDataLoadProperties.class.getDeclaredConstructor())).accepts(hints);
		assertThat(RuntimeHintsPredicates.reflection()
				.onMethodInvocation(NacosConfigProperties.class.getMethod("setServerAddr", String.class))).accepts(hints);
		assertThat(RuntimeHintsPredicates.reflection()
				.onMethodInvocation(NacosConfigProperties.class.getMethod("setGroup", String.class))).accepts(hints);
		assertThat(RuntimeHintsPredicates.reflection()
				.onConstructorInvocation(SpringCloudNacosPropertiesPrefixProvider.class.getConstructor())).accepts(hints);
		assertThat(RuntimeHintsPredicates.resource()
				.forResource("META-INF/services/com.alibaba.cloud.nacos.NacosPropertiesPrefixProvider")).accepts(hints);
	}

}
