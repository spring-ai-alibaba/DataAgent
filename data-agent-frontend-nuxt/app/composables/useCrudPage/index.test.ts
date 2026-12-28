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

import { describe, expect, it } from 'vitest';
import { useCrudPage } from './index';

interface TestRow {
	id?: number;
	name: string;
}

describe('useCrudPage', () => {
	it('ignores stale loadItems responses that resolve after a newer request', async () => {
		let resolveFirst!: (value: TestRow[]) => void;
		let resolveSecond!: (value: TestRow[]) => void;
		let callCount = 0;

		const crud = useCrudPage<TestRow>({
			loadFn: () => {
				callCount += 1;
				if (callCount === 1) {
					return new Promise<TestRow[]>((resolve) => {
						resolveFirst = resolve;
					});
				}
				return new Promise<TestRow[]>((resolve) => {
					resolveSecond = resolve;
				});
			},
			defaultFormFactory: () => ({ name: '' }),
		});

		const firstLoad = crud.loadItems();
		const secondLoad = crud.loadItems();

		resolveSecond([{ id: 2, name: 'agent-2-item' }]);
		await secondLoad;
		expect(crud.items.value).toEqual([{ id: 2, name: 'agent-2-item' }]);
		expect(crud.loading.value).toBe(false);

		resolveFirst([{ id: 1, name: 'stale-agent-1-item' }]);
		await firstLoad;
		expect(crud.items.value).toEqual([{ id: 2, name: 'agent-2-item' }]);
		expect(crud.loading.value).toBe(false);
	});
});
