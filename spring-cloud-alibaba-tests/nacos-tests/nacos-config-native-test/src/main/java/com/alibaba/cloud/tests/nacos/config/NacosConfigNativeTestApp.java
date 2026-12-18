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

package com.alibaba.cloud.tests.nacos.config;

import java.util.LinkedHashMap;
import java.util.Map;

import com.alibaba.cloud.nacos.NacosConfigProperties;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Verification app for issue #4431: Nacos config-data binding in native image.
 * <p>
 * The {@code /debug} endpoint binds {@link NacosConfigProperties} via
 * {@link Binder#get(Environment)} and reports whether the bound value matches the
 * configured {@code spring.cloud.nacos.config.group}.
 */
@SpringBootApplication
public class NacosConfigNativeTestApp {

	public static void main(String[] args) {
		SpringApplication.run(NacosConfigNativeTestApp.class, args);
	}

	@RestController
	static class DebugController {

		private final Environment env;

		DebugController(Environment env) {
			this.env = env;
		}

		@GetMapping("/debug")
		public Map<String, Object> debug() {
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("env.spring.cloud.nacos.config.group",
					env.getProperty("spring.cloud.nacos.config.group"));
			NacosConfigProperties p = Binder.get(env)
					.bind("spring.cloud.nacos.config", Bindable.of(NacosConfigProperties.class)).orElse(null);
			out.put("Binder.bind(NacosConfigProperties).group",
					p == null ? "UNBOUND" : p.getGroup());
			return out;
		}

	}

}
