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

export interface LatestRequestGuard {
	/** Issue a monotonically increasing token for a new async request. */
	next: () => number;
	/** Return true only if the given token matches the latest issued request. */
	isLatest: (token: number) => boolean;
	/** Invalidate any in-flight request without starting a new one. */
	invalidate: () => void;
}

/**
 * Parse a positive integer agentId from a Vue Router query or param value.
 */
export function parseRouteAgentId(raw: unknown): number | undefined {
	const candidate = Array.isArray(raw) ? raw[0] : raw;
	if (typeof candidate === 'number') {
		return Number.isInteger(candidate) && candidate > 0 ? candidate : undefined;
	}
	if (typeof candidate !== 'string') {
		return undefined;
	}
	const trimmed = candidate.trim();
	if (!trimmed) {
		return undefined;
	}
	const parsed = Number(trimmed);
	return Number.isInteger(parsed) && parsed > 0 ? parsed : undefined;
}

/**
 * Guard against out-of-order async responses overwriting newer view state
 * when the user switches agents rapidly.
 */
export function createLatestRequestGuard(): LatestRequestGuard {
	let currentToken = 0;

	return {
		next() {
			currentToken += 1;
			return currentToken;
		},
		isLatest(token: number) {
			return token === currentToken;
		},
		invalidate() {
			currentToken += 1;
		},
	};
}
