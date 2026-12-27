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

import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { ref } from 'vue';
import chat, { type ChatMessage } from '../services/chat/index';
import graph from '../services/graph/index';
import { useChatStore } from './chat';

const session = (id: string) => ({ id, title: id, agentId: 1, status: 'active', isPinned: false });
const messages = (sessionId: string, content = sessionId): ChatMessage[] =>
	[{ sessionId, content, role: 'user', messageType: 'text' }];

function pendingHistory() {
	let resolve!: (rows: ChatMessage[]) => void;
	const response = new Promise<ChatMessage[]>((done) => { resolve = done; });
	vi.mocked(chat.getSessionMessages).mockReturnValueOnce(response);
	return resolve;
}

beforeEach(() => {
	setActivePinia(createPinia());
	vi.stubGlobal('ref', ref);
	vi.spyOn(chat, 'getSessionMessages').mockImplementation(async id => messages(id));
});

afterEach(() => {
	vi.restoreAllMocks();
	vi.unstubAllGlobals();
});

it('loads the selected history', async () => {
	const store = useChatStore();
	await store.selectSession(session('A'));
	expect(store.currentMessages).toEqual(messages('A'));
});

it.each(['B', 'A'])('ignores the first A response after switching through B to %s', async target => {
	const store = useChatStore();
	const finish = pendingHistory();
	const first = store.selectSession(session('A'));
	await store.selectSession(session('B'));
	if (target === 'A') await store.selectSession(session('A'));
	finish(messages('A', 'old'));
	await first;
	expect(store.currentMessages).toEqual(messages(target));
});

it.each(['remove', 'clear'])('discards pending history after %s', async action => {
	vi.spyOn(chat, 'deleteSession').mockResolvedValue({ success: true, message: 'ok' });
	vi.spyOn(chat, 'clearAgentSessions').mockResolvedValue({ success: true, message: 'ok' });
	const store = useChatStore();
	const finish = pendingHistory();
	const loading = store.selectSession(session('A'));
	if (action === 'remove') await store.removeSession(session('A'));
	else await store.clearSessions(1);
	finish(messages('A'));
	await loading;
	expect(store.currentSession).toBeNull();
	expect(store.currentMessages).toEqual([]);
});

it.each(['error', 'complete', 'stop'])('isolates history refreshed on %s', async action => {
	const store = useChatStore();
	await store.selectSession(session('A'));
	vi.spyOn(chat, 'saveMessage').mockImplementation(async (_, message) => message);
	const stream = vi.spyOn(graph, 'streamSearch').mockResolvedValue(async () => {});
	await store.sendMessage('hello');
	const [, , error, complete] = stream.mock.calls[0]!;
	const finish = pendingHistory();
	const refresh = action === 'stop' ? store.stopStreaming()
		: action === 'error' ? error!(new Error('failure')) : complete!();
	await vi.waitFor(() => expect(chat.getSessionMessages).toHaveBeenCalledTimes(2));
	await store.selectSession(session('B'));
	finish(messages('A'));
	await refresh;
	expect(store.currentMessages).toEqual(messages('B'));
});

it.each(['saving', 'streaming'])('ignores a previous completion refresh while %s the next turn', async phase => {
	const store = useChatStore();
	await store.selectSession(session('A'));
	const save = vi.spyOn(chat, 'saveMessage').mockImplementation(async (_, message) => message);
	const stream = vi.spyOn(graph, 'streamSearch').mockResolvedValue(async () => {});
	await store.sendMessage('first');
	const finish = pendingHistory();
	const refresh = stream.mock.calls[0]![3]!();
	await vi.waitFor(() => expect(chat.getSessionMessages).toHaveBeenCalledTimes(2));

	let release!: () => void;
	save.mockImplementationOnce((_, message) => new Promise(resolve => {
		release = () => resolve(message);
	}));
	const sending = store.sendMessage('second');
	if (phase === 'streaming') {
		release();
		await sending;
		store.nodeBlocks.push([]);
	}
	finish(messages('A', 'stale'));
	await refresh;
	expect(store.currentMessages.at(-1)?.content).toBe(phase === 'saving' ? 'first' : 'second');
	if (phase === 'saving') {
		release();
		await sending;
	} else {
		expect(store.nodeBlocks).toHaveLength(1);
	}
	expect(store.isStreaming).toBe(true);
});

it('does not dispatch a pending send into another session', async () => {
	const store = useChatStore();
	await store.selectSession(session('A'));
	vi.spyOn(chat, 'saveMessage').mockImplementation(async (_, message) => message);
	const stream = vi.spyOn(graph, 'streamSearch').mockResolvedValue(async () => {});
	const sending = store.sendMessage('from A');
	await store.selectSession(session('B'));
	await sending;
	expect(store.currentMessages).toEqual(messages('B'));
	expect(stream).not.toHaveBeenCalled();
});

it('keeps the current history request valid when a background session completes', async () => {
	const store = useChatStore();
	await store.selectSession(session('A'));
	vi.spyOn(chat, 'saveMessage').mockImplementation(async (_, message) => message);
	const stream = vi.spyOn(graph, 'streamSearch').mockResolvedValue(async () => {});
	await store.sendMessage('hello');
	const finish = pendingHistory();
	const loading = store.selectSession(session('B'));
	await stream.mock.calls[0]![3]!();
	finish(messages('B'));
	await loading;
	expect(store.currentMessages).toEqual(messages('B'));
});

it('ignores a previous stream closing during the next save', async () => {
	const store = useChatStore();
	await store.selectSession(session('A'));
	const save = vi.spyOn(chat, 'saveMessage').mockImplementation(async (_, message) => message);
	let close!: () => void;
	const closing = new Promise<void>(resolve => { close = resolve; });
	const stream = vi.spyOn(graph, 'streamSearch').mockResolvedValue(async () => closing);
	await store.sendMessage('first');
	const completion = stream.mock.calls[0]![3]!();
	expect(store.isStreaming).toBe(false);
	let release!: () => void;
	save.mockImplementationOnce((_, message) => new Promise(resolve => {
		release = () => resolve(message);
	}));
	const sending = store.sendMessage('second');
	close();
	await completion;
	release();
	await sending;
	expect(chat.getSessionMessages).toHaveBeenCalledTimes(1);
	expect(stream).toHaveBeenCalledTimes(2);
	expect(store.currentMessages.at(-1)?.content).toBe('second');
});
