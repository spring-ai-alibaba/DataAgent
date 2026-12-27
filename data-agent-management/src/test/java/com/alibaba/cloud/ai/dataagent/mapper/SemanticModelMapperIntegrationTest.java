/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.cloud.ai.dataagent.mapper;

import com.alibaba.cloud.ai.dataagent.entity.SemanticModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@MybatisTest
class SemanticModelMapperIntegrationTest {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private SemanticModelMapper mapper;

	@BeforeEach
	void setUp() {
		jdbcTemplate.execute("DROP TABLE IF EXISTS semantic_model");
		jdbcTemplate.execute("""
				CREATE TABLE semantic_model (
				  id BIGINT PRIMARY KEY,
				  agent_id BIGINT NOT NULL,
				  datasource_id INT NOT NULL,
				  table_name VARCHAR(255) NOT NULL,
				  column_name VARCHAR(255) NOT NULL,
				  business_name VARCHAR(255) NOT NULL,
				  synonyms TEXT,
				  business_description TEXT,
				  column_comment VARCHAR(255),
				  data_type VARCHAR(255) NOT NULL,
				  status INT NOT NULL,
				  created_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
				  updated_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
				)
				""");
		jdbcTemplate
			.update("""
					INSERT INTO semantic_model
					  (id, agent_id, datasource_id, table_name, column_name, business_name, synonyms, business_description, column_comment, data_type, status, created_time, updated_time)
					VALUES
					  (1, 1, 10, 'orders', 'total_amount', '订单金额', '销售额,成交价', '订单总金额', '订单总金额', 'decimal(10,2)', 1, TIMESTAMP '2026-01-01 10:00:00', TIMESTAMP '2026-01-01 10:00:00'),
					  (2, 1, 10, 'users', 'username', '用户名', '会员名', '用户显示名称', '用户名', 'varchar(50)', 1, TIMESTAMP '2026-01-02 10:00:00', TIMESTAMP '2026-01-02 10:00:00'),
					  (3, 2, 10, 'orders', 'total_amount', '订单金额', '销售额', '其他智能体的订单金额', '订单总金额', 'decimal(10,2)', 1, TIMESTAMP '2026-01-03 10:00:00', TIMESTAMP '2026-01-03 10:00:00')
					""");
	}

	@Test
	void searchByAgentIdAndKeyword_matchesTableNameAndScopesToAgent() {
		List<SemanticModel> result = mapper.searchByAgentIdAndKeyword(1L, "orders");

		assertThat(result).extracting(SemanticModel::getId).containsExactly(1L);
	}

	@Test
	void searchByAgentIdAndKeyword_scopesColumnAndBusinessFieldsToAgent() {
		List<SemanticModel> result = mapper.searchByAgentIdAndKeyword(1L, "销售额");

		assertThat(result).extracting(SemanticModel::getId).containsExactly(1L);
	}

	@Test
	void searchByKeyword_matchesTableNameAcrossAgents() {
		List<SemanticModel> result = mapper.searchByKeyword("orders");

		assertThat(result).extracting(SemanticModel::getId).containsExactly(3L, 1L);
	}

}
