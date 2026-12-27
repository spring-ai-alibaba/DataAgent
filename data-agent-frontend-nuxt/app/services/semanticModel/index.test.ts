/*
 * Copyright 2026 the original author or authors.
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

import axios from 'axios';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import semanticModelService from './index';

vi.mock('axios', () => ({
	default: {
		get: vi.fn(),
	},
}));

describe('SemanticModelService.list', () => {
	beforeEach(() => {
		vi.clearAllMocks();
	});

	it('sends both agentId and trimmed keyword when searching within an agent', async () => {
		vi.mocked(axios.get).mockResolvedValue({
			data: { success: true, data: [] },
		});

		await semanticModelService.list(1, '  orders  ');

		expect(axios.get).toHaveBeenCalledWith('/api/semantic-model', {
			params: { agentId: '1', keyword: 'orders' },
		});
	});

	it('omits keyword param when keyword is blank', async () => {
		vi.mocked(axios.get).mockResolvedValue({
			data: { success: true, data: [] },
		});

		await semanticModelService.list(1, '   ');

		expect(axios.get).toHaveBeenCalledWith('/api/semantic-model', {
			params: { agentId: '1' },
		});
	});
});
