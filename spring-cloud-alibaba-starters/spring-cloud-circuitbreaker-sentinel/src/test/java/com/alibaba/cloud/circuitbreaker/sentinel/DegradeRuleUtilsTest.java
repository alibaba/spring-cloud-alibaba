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

package com.alibaba.cloud.circuitbreaker.sentinel;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author Yuqi Wu
 */
class DegradeRuleUtilsTest {

	@Test
	void copyForResourceCopiesAllFieldsIncludingRegex() {
		DegradeRule source = new DegradeRule("defaultResource");
		source.setId(42L);
		source.setLimitApp("appA");
		source.setGrade(RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);
		source.setCount(0.5);
		source.setTimeWindow(30);
		source.setMinRequestAmount(20);
		source.setSlowRatioThreshold(0.6);
		source.setStatIntervalMs(5000);
		source.setRegex(true);

		DegradeRule copy = DegradeRuleUtils.copyForResource(source, "targetResource");

		assertThat(copy).isNotSameAs(source);
		assertThat(copy.getResource()).isEqualTo("targetResource");
		assertThat(copy.getId()).isEqualTo(42L);
		assertThat(copy.getLimitApp()).isEqualTo("appA");
		assertThat(copy.getGrade()).isEqualTo(RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);
		assertThat(copy.getCount()).isEqualTo(0.5);
		assertThat(copy.getTimeWindow()).isEqualTo(30);
		assertThat(copy.getMinRequestAmount()).isEqualTo(20);
		assertThat(copy.getSlowRatioThreshold()).isEqualTo(0.6);
		assertThat(copy.getStatIntervalMs()).isEqualTo(5000);
		assertThat(copy.isRegex()).isTrue();

		// The source rule must stay untouched.
		assertThat(source.getResource()).isEqualTo("defaultResource");
		assertThat(source.isRegex()).isTrue();
	}

}
