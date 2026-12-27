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
import {
	createLatestRequestGuard,
	parseRouteAgentId,
} from './agentRouteSync';

describe('parseRouteAgentId', () => {
	it('parses positive integer values from strings, numbers, and query arrays', () => {
		expect(parseRouteAgentId('1')).toBe(1);
		expect(parseRouteAgentId(' 42 ')).toBe(42);
		expect(parseRouteAgentId(7)).toBe(7);
		expect(parseRouteAgentId(['15', '99'])).toBe(15);
	});

	it('returns undefined for empty, non-positive, non-integer, or invalid values', () => {
		expect(parseRouteAgentId(undefined)).toBeUndefined();
		expect(parseRouteAgentId(null)).toBeUndefined();
		expect(parseRouteAgentId('')).toBeUndefined();
		expect(parseRouteAgentId('   ')).toBeUndefined();
		expect(parseRouteAgentId('0')).toBeUndefined();
		expect(parseRouteAgentId('-3')).toBeUndefined();
		expect(parseRouteAgentId('1.5')).toBeUndefined();
		expect(parseRouteAgentId('abc')).toBeUndefined();
	});
});

describe('createLatestRequestGuard', () => {
	it('marks only the newest issued token as latest', () => {
		const guard = createLatestRequestGuard();
		const first = guard.next();
		expect(guard.isLatest(first)).toBe(true);

		const second = guard.next();
		expect(guard.isLatest(first)).toBe(false);
		expect(guard.isLatest(second)).toBe(true);
	});

	it('invalidates in-flight tokens when invalidated explicitly', () => {
		const guard = createLatestRequestGuard();
		const token = guard.next();
		guard.invalidate();
		expect(guard.isLatest(token)).toBe(false);
	});
});
