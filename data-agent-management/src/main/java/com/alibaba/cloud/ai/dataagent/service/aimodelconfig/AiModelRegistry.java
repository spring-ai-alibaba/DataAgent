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

import com.alibaba.cloud.ai.dataagent.enums.ModelType;
import com.alibaba.cloud.ai.dataagent.dto.ModelConfigDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiModelRegistry {

	private final DynamicModelFactory modelFactory;

	private final ModelConfigDataService modelConfigDataService;

	private final Object chatInitLock = new Object();

	private final Object chatStateLock = new Object();

	private final Object embeddingInitLock = new Object();

	private final Object embeddingStateLock = new Object();

	private long chatVersion;

	private long embeddingVersion;

	// 缓存对象 (volatile 保证可见性)
	private volatile ChatClient currentChatClient;

	private volatile EmbeddingModel currentEmbeddingModel;

	// =========================================================
	// 1. 获取 ChatClient (懒加载 + 缓存)
	// =========================================================
	public ChatClient getChatClient() {
		ChatClient cached = this.currentChatClient;
		if (cached != null) {
			return cached;
		}
		synchronized (chatInitLock) {
			long version;
			synchronized (chatStateLock) {
				if (this.currentChatClient != null) {
					return this.currentChatClient;
				}
				version = this.chatVersion;
			}

			log.info("Initializing global ChatClient...");
			ChatClient created = null;
			try {
				ModelConfigDTO config = modelConfigDataService.getActiveConfigByType(ModelType.CHAT);
				if (config != null) {
					ChatModel chatModel = modelFactory.createChatModel(config);
					// 核心：基于新 Model 创建新 Client，彻底消除旧参数缓存
					created = ChatClient.builder(chatModel).build();
				}
			}
			catch (Exception e) {
				throw new IllegalStateException("Failed to initialize the active CHAT model", e);
			}

			if (created == null) {
				throw new IllegalStateException(
						"No active CHAT model configured. Please configure it in the dashboard.");
			}

			synchronized (chatStateLock) {
				if (this.chatVersion == version) {
					this.currentChatClient = created;
				}
			}
			return created;
		}
	}

	// =========================================================
	// 2. 获取 EmbeddingModel (懒加载 + 缓存)
	// =========================================================
	public EmbeddingModel getEmbeddingModel() {
		EmbeddingModel cached = this.currentEmbeddingModel;
		if (cached != null) {
			return cached;
		}
		synchronized (embeddingInitLock) {
			long version;
			synchronized (embeddingStateLock) {
				if (this.currentEmbeddingModel != null) {
					return this.currentEmbeddingModel;
				}
				version = this.embeddingVersion;
			}

			log.info("Initializing global EmbeddingModel...");
			EmbeddingModel created = null;
			try {
				ModelConfigDTO config = modelConfigDataService.getActiveConfigByType(ModelType.EMBEDDING);
				if (config != null) {
					created = modelFactory.createEmbeddingModel(config);
				}
			}
			catch (Exception e) {
				throw new IllegalStateException("Failed to initialize the active EMBEDDING model", e);
			}

			if (created == null) {
				throw new IllegalStateException(
						"No active EMBEDDING model configured. Please configure it in the dashboard.");
			}

			synchronized (embeddingStateLock) {
				if (this.embeddingVersion == version) {
					this.currentEmbeddingModel = created;
				}
			}
			return created;
		}
	}

	// =========================================================
	// 3. 刷新/重置缓存 (用于热切换)
	// =========================================================

	public void refreshChat() {
		synchronized (chatStateLock) {
			this.chatVersion++;
			this.currentChatClient = null;
		}
		log.info("Chat cache cleared.");
	}

	public void refreshEmbedding() {
		synchronized (embeddingStateLock) {
			this.embeddingVersion++;
			this.currentEmbeddingModel = null;
		}
		log.info("Embedding cache cleared.");
	}

}
