/*
 * Copyright 2024-2025 the original author or authors.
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

import { afterEach, describe, expect, it, vi } from "vitest";
import graphService from "./index";

let stream: MockEventSource;

class MockEventSource extends EventTarget {
  static readonly CLOSED = 2;
  readyState = 0;

  constructor() {
    super();
    stream = this;
  }

  set onerror(handler: (event: Event) => void) {
    this.addEventListener("error", handler);
  }

  close() {
    this.readyState = MockEventSource.CLOSED;
  }
}

async function startSearch() {
  vi.stubGlobal("EventSource", MockEventSource);
  vi.spyOn(console, "error").mockImplementation(() => {});
  const onError = vi.fn(async (_error: Error) => {});
  const onComplete = vi.fn(async () => {});
  const close = await graphService.streamSearch(
    {
      agentId: "1",
      conversationId: "chat",
      query: "test",
      humanFeedback: false,
      rejectedPlan: false,
      nl2sqlOnly: false,
    },
    async () => {},
    onError,
    onComplete,
  );
  return { close, onError, onComplete };
}

describe("graphService.streamSearch", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("reports native failures even if the browser has already closed the stream", async () => {
    const { onError, onComplete } = await startSearch();
    stream.readyState = MockEventSource.CLOSED;
    stream.dispatchEvent(new Event("error"));
    expect(onError).toHaveBeenCalledTimes(1);
    expect(onError).toHaveBeenCalledWith(new Error("Stream connection failed"));
    expect(onComplete).not.toHaveBeenCalled();
  });

  it("closes before awaiting the error callback and ignores later terminal events", async () => {
    const { onError, onComplete } = await startSearch();
    stream.dispatchEvent(new Event("error"));
    expect(stream.readyState).toBe(MockEventSource.CLOSED);
    stream.dispatchEvent(new Event("error"));
    stream.dispatchEvent(new Event("complete"));
    expect(onError).toHaveBeenCalledTimes(1);
    expect(onComplete).not.toHaveBeenCalled();
  });

  it("keeps the server error message without an extra transport error", async () => {
    const { onError } = await startSearch();
    stream.dispatchEvent(
      new MessageEvent("error", { data: JSON.stringify({ text: "Query failed" }) }),
    );
    expect(onError).toHaveBeenCalledTimes(1);
    expect(onError).toHaveBeenCalledWith(new Error("Query failed"));
  });

  it("ignores errors after completion", async () => {
    const { onError, onComplete } = await startSearch();
    stream.dispatchEvent(new Event("complete"));
    stream.dispatchEvent(new Event("error"));
    expect(onComplete).toHaveBeenCalledTimes(1);
    expect(onError).not.toHaveBeenCalled();
  });

  it("ignores errors after an explicit close", async () => {
    const { close, onError } = await startSearch();
    await close();
    stream.dispatchEvent(new Event("error"));
    expect(onError).not.toHaveBeenCalled();
  });
});
