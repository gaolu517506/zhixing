// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import TracePage from "./pages/TracePage";
import { getTraceRun, listTraceRuns } from "./lib/api";

vi.mock("./lib/api", () => ({
  listTraceRuns: vi.fn(),
  getTraceRun: vi.fn(),
}));

const run = {
  id: "5",
  bizType: "QA",
  bizId: "77",
  status: "COMPLETED",
  totalCostMs: "12",
  errorMsg: null,
  createdAt: "2026-11-27T10:00:00",
};

describe("TracePage 用户/运维 scope", () => {
  beforeEach(() => {
    vi.mocked(listTraceRuns).mockResolvedValue({ items: [run], total: 1, page: 1, size: 50 });
    vi.mocked(getTraceRun).mockResolvedValue({
      run,
      nodes: [{ name: "llm_chat", seq: 1, costMs: "12", status: "SUCCESS", error: null, input: null, output: null }],
    });
  });

  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("用户入口固定使用 user scope", async () => {
    render(<TracePage />);

    expect(await screen.findByText("QA")).toBeTruthy();
    expect(listTraceRuns).toHaveBeenCalledWith(50, "user");

    fireEvent.click(screen.getByRole("button", { name: "节点详情" }));
    await waitFor(() => expect(getTraceRun).toHaveBeenCalledWith("5", "user"));
  });

  it("运维入口固定使用 operations scope", async () => {
    render(<TracePage scope="operations" />);

    expect(await screen.findByText("QA")).toBeTruthy();
    expect(screen.getByText("运维链路追踪")).toBeTruthy();
    expect(listTraceRuns).toHaveBeenCalledWith(50, "operations");

    fireEvent.click(screen.getByRole("button", { name: "节点详情" }));
    await waitFor(() => expect(getTraceRun).toHaveBeenCalledWith("5", "operations"));
  });
});
