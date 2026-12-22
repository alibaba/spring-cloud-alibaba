/*
 * Copyright 2024-present the original author or authors.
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

package com.alibaba.cloud.scheduling.schedulerx.service;

import java.time.Duration;
import java.util.Map;

import com.alibaba.cloud.scheduling.schedulerx.JobProperty;
import com.alibaba.cloud.scheduling.schedulerx.SchedulerxProperties;
import com.alibaba.cloud.scheduling.schedulerx.util.CronExpression;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.IntervalTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.ScheduledMethodRunnable;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ScheduledJobSyncConfigurerTest {

	@Test
	void scheduledTasksAreSyncedWithSchedulerxCronExpressions() throws Exception {
		Map<String, JobProperty> jobs = syncTasks("0 0 8 * * *", "0 0 8 * * MON-FRI",
				"0 0 8 1 * *", "0 */5 * * * ?");

		assertThat(cronOf(jobs, "job0")).isEqualTo("0 0 8 * * ?");
		assertThat(cronOf(jobs, "job1")).isEqualTo("0 0 8 ? * MON-FRI");
		assertThat(cronOf(jobs, "job2")).isEqualTo("0 0 8 1 * ?");
		assertThat(cronOf(jobs, "job3")).isEqualTo("0 */5 * * * ?");
		assertThat(jobs.get("SampleJobs_fixedRate").getTimeExpression()).isEqualTo("30");
		for (String job : new String[] {"job0", "job1", "job2", "job3"}) {
			assertThat(CronExpression.isValidExpression(cronOf(jobs, job))).as(job).isTrue();
		}
	}

	@Test
	void dayFieldsAreLeftAloneWhenTheMeaningWouldChange() throws Exception {
		// numeric days of week are numbered differently in Spring and Quartz,
		// and Quartz cannot require both day fields to match
		Map<String, JobProperty> jobs = syncTasks("0 0 8 * * 1-5", "0 0 8 1 * MON");

		assertThat(cronOf(jobs, "job0")).isEqualTo("0 0 8 * * 1-5");
		assertThat(cronOf(jobs, "job1")).isEqualTo("0 0 8 1 * MON");
	}

	@SuppressWarnings("unchecked")
	private static Map<String, JobProperty> syncTasks(String... crons) throws Exception {
		JobSyncService jobSyncService = mock(JobSyncService.class);
		ScheduledJobSyncConfigurer configurer = new ScheduledJobSyncConfigurer();
		ReflectionTestUtils.setField(configurer, "jobSyncService", jobSyncService);
		ReflectionTestUtils.setField(configurer, "properties", new SchedulerxProperties());

		ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();
		for (int i = 0; i < crons.length; i++) {
			ScheduledMethodRunnable runnable = new ScheduledMethodRunnable(new SampleJobs(),
					SampleJobs.class.getMethod("job" + i));
			registrar.addCronTask(new CronTask(runnable, crons[i]));
		}
		ScheduledMethodRunnable fixedRate = new ScheduledMethodRunnable(new SampleJobs(),
				SampleJobs.class.getMethod("fixedRate"));
		registrar.addFixedRateTask(new IntervalTask(fixedRate, Duration.ofSeconds(30)));
		configurer.configureTasks(registrar);

		ArgumentCaptor<Map<String, JobProperty>> jobs = ArgumentCaptor.forClass(Map.class);
		verify(jobSyncService).syncJobs(jobs.capture(), anyString());
		return jobs.getValue();
	}

	private static String cronOf(Map<String, JobProperty> jobs, String methodName) {
		assertThat(jobs).containsKey(SampleJobs.class.getSimpleName() + "_" + methodName);
		return jobs.get(SampleJobs.class.getSimpleName() + "_" + methodName).getCron();
	}

	public static class SampleJobs {

		public void job0() {
		}

		public void job1() {
		}

		public void job2() {
		}

		public void job3() {
		}

		public void fixedRate() {
		}

	}

}
