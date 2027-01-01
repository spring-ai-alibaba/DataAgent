/*
 * Copyright 2024-2027 the original author or authors.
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
package com.alibaba.cloud.ai.dataagent.service.aimodelconfig;

import com.alibaba.cloud.ai.dataagent.dto.ModelConfigDTO;
import com.alibaba.cloud.ai.dataagent.enums.ModelType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiModelRegistryTest {

	@Mock
	private DynamicModelFactory modelFactory;

	@Mock
	private ModelConfigDataService modelConfigDataService;

	@Mock
	private ChatModel chatModel;

	@Mock
	private EmbeddingModel embeddingModel;

	private AiModelRegistry registry;

	@BeforeEach
	void setUp() {
		registry = new AiModelRegistry(modelFactory, modelConfigDataService);
	}

	@Test
	void getChatClient_noActiveConfig_throwsClearException() {
		when(modelConfigDataService.getActiveConfigByType(ModelType.CHAT)).thenReturn(null);

		IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.getChatClient());
		assertTrue(error.getMessage().contains("No active CHAT model"));
	}

	@Test
	void getChatClient_validConfig_returnsChatClient() {
		ModelConfigDTO config = ModelConfigDTO.builder()
			.provider("openai")
			.apiKey("sk-test")
			.baseUrl("http://localhost:8080")
			.modelName("gpt-4")
			.build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.CHAT)).thenReturn(config);
		when(modelFactory.createChatModel(config)).thenReturn(chatModel);

		assertNotNull(registry.getChatClient());
		verify(modelConfigDataService).getActiveConfigByType(ModelType.CHAT);
		verify(modelFactory).createChatModel(config);
	}

	@Test
	void getChatClient_cachesResult_secondCallReturnsSame() {
		ModelConfigDTO config = ModelConfigDTO.builder()
			.provider("openai")
			.apiKey("sk-test")
			.baseUrl("http://localhost:8080")
			.modelName("gpt-4")
			.build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.CHAT)).thenReturn(config);
		when(modelFactory.createChatModel(config)).thenReturn(chatModel);

		var first = registry.getChatClient();
		var second = registry.getChatClient();

		assertSame(first, second);
		verify(modelFactory, times(1)).createChatModel(any());
	}

	@Test
	void getChatClient_factoryThrows_preservesCause() {
		ModelConfigDTO config = ModelConfigDTO.builder()
			.provider("openai")
			.apiKey("sk-test")
			.baseUrl("http://localhost:8080")
			.modelName("gpt-4")
			.build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.CHAT)).thenReturn(config);
		when(modelFactory.createChatModel(config)).thenThrow(new RuntimeException("factory error"));

		IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.getChatClient());
		assertEquals("factory error", error.getCause().getMessage());
	}

	@Test
	void getEmbeddingModel_noActiveConfig_throwsClearException() {
		when(modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING)).thenReturn(null);

		IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.getEmbeddingModel());
		assertTrue(error.getMessage().contains("No active EMBEDDING model"));
	}

	@Test
	void getEmbeddingModel_validConfig_returnsModel() {
		ModelConfigDTO config = ModelConfigDTO.builder()
			.provider("openai")
			.apiKey("sk-test")
			.baseUrl("http://localhost:8080")
			.modelName("text-embedding")
			.build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING)).thenReturn(config);
		when(modelFactory.createEmbeddingModel(config)).thenReturn(embeddingModel);

		EmbeddingModel result = registry.getEmbeddingModel();

		assertSame(embeddingModel, result);
	}

	@Test
	void getEmbeddingModel_factoryThrows_preservesCause() {
		ModelConfigDTO config = ModelConfigDTO.builder()
			.provider("openai")
			.apiKey("sk-test")
			.baseUrl("http://localhost:8080")
			.modelName("text-embedding")
			.build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING)).thenReturn(config);
		when(modelFactory.createEmbeddingModel(config)).thenThrow(new RuntimeException("factory error"));

		IllegalStateException error = assertThrows(IllegalStateException.class, () -> registry.getEmbeddingModel());
		assertEquals("factory error", error.getCause().getMessage());
	}

	@Test
	void getEmbeddingModel_cachesResult() {
		ModelConfigDTO config = ModelConfigDTO.builder().modelName("embedding").build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING)).thenReturn(config);
		when(modelFactory.createEmbeddingModel(config)).thenReturn(embeddingModel);

		EmbeddingModel first = registry.getEmbeddingModel();
		EmbeddingModel second = registry.getEmbeddingModel();

		assertSame(first, second);
	}

	@Test
	void refreshChat_clearsCache() {
		ModelConfigDTO config = ModelConfigDTO.builder()
			.provider("openai")
			.apiKey("sk-test")
			.baseUrl("http://localhost:8080")
			.modelName("gpt-4")
			.build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.CHAT)).thenReturn(config);
		when(modelFactory.createChatModel(config)).thenReturn(chatModel);

		registry.getChatClient();
		registry.refreshChat();

		registry.getChatClient();
		verify(modelFactory, times(2)).createChatModel(any());
	}

	@Test
	void refreshEmbedding_clearsCache() {
		ModelConfigDTO config = ModelConfigDTO.builder().modelName("embedding").build();
		when(modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING)).thenReturn(config);
		when(modelFactory.createEmbeddingModel(config)).thenReturn(embeddingModel);

		registry.getEmbeddingModel();
		registry.refreshEmbedding();

		registry.getEmbeddingModel();
		verify(modelConfigDataService, times(2)).getActiveConfigByType(ModelType.EMBEDDING);
	}

	@Test
	void refreshChat_duringInFlightInitialization_doesNotCacheStaleClient() throws Exception {
		ModelConfigDTO staleConfig = ModelConfigDTO.builder().id(1).modelName("old-chat").build();
		ModelConfigDTO freshConfig = ModelConfigDTO.builder().id(2).modelName("new-chat").build();
		ChatModel freshChatModel = mock(ChatModel.class);
		AtomicReference<ModelConfigDTO> activeConfig = new AtomicReference<>(staleConfig);
		CountDownLatch initStarted = new CountDownLatch(1);
		CountDownLatch releaseStaleInit = new CountDownLatch(1);

		when(modelConfigDataService.getActiveConfigByType(ModelType.CHAT)).thenAnswer(inv -> activeConfig.get());
		when(modelFactory.createChatModel(staleConfig)).thenAnswer(inv -> {
			initStarted.countDown();
			assertTrue(releaseStaleInit.await(5, TimeUnit.SECONDS));
			return chatModel;
		});
		when(modelFactory.createChatModel(freshConfig)).thenReturn(freshChatModel);

		ExecutorService executor = Executors.newSingleThreadExecutor();
		try {
			Future<ChatClient> inFlight = executor.submit(() -> registry.getChatClient());
			assertTrue(initStarted.await(5, TimeUnit.SECONDS));

			activeConfig.set(freshConfig);
			registry.refreshChat();

			releaseStaleInit.countDown();
			assertNotNull(inFlight.get(5, TimeUnit.SECONDS));

			ChatClient current = registry.getChatClient();
			assertNotNull(current);
			verify(modelFactory, times(1)).createChatModel(staleConfig);
			verify(modelFactory, times(1)).createChatModel(freshConfig);
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void refreshEmbedding_duringInFlightInitialization_doesNotCacheStaleModel() throws Exception {
		ModelConfigDTO staleConfig = ModelConfigDTO.builder().id(1).modelName("old-embedding").build();
		ModelConfigDTO freshConfig = ModelConfigDTO.builder().id(2).modelName("new-embedding").build();
		EmbeddingModel freshEmbeddingModel = mock(EmbeddingModel.class);
		AtomicReference<ModelConfigDTO> activeConfig = new AtomicReference<>(staleConfig);
		CountDownLatch initStarted = new CountDownLatch(1);
		CountDownLatch releaseStaleInit = new CountDownLatch(1);

		when(modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING)).thenAnswer(inv -> activeConfig.get());
		when(modelFactory.createEmbeddingModel(staleConfig)).thenAnswer(inv -> {
			initStarted.countDown();
			assertTrue(releaseStaleInit.await(5, TimeUnit.SECONDS));
			return embeddingModel;
		});
		when(modelFactory.createEmbeddingModel(freshConfig)).thenReturn(freshEmbeddingModel);

		ExecutorService executor = Executors.newSingleThreadExecutor();
		try {
			Future<EmbeddingModel> inFlight = executor.submit(() -> registry.getEmbeddingModel());
			assertTrue(initStarted.await(5, TimeUnit.SECONDS));

			activeConfig.set(freshConfig);
			registry.refreshEmbedding();

			releaseStaleInit.countDown();
			assertSame(embeddingModel, inFlight.get(5, TimeUnit.SECONDS));

			EmbeddingModel current = registry.getEmbeddingModel();
			assertSame(freshEmbeddingModel, current);
		}
		finally {
			executor.shutdownNow();
		}
	}

}
