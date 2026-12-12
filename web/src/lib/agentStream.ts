import type { AgentEvent, AgentRunDetail, AgentStepRecord } from '@/lib/api';

export interface AgentTimelineNode {
  id: string;
  kind: 'agent' | 'tool';
  agent: string;
  agentName: string;
  provider?: string;
  providerDisplayName?: string;
  model?: string;
  fallbackUsed?: boolean;
  status: 'running' | 'completed' | 'rejected' | 'failed';
  summary: string;
  latencyMs?: number;
  promptTokens?: number;
  completionTokens?: number;
  totalTokens?: number;
  round?: number;
  intent?: string;
  codeMode?: string;
  needsReview?: boolean;
  llmRouted?: boolean;
  passed?: boolean;
  score?: number;
  issues?: string[];
  toolName?: string;
  toolArgs?: Record<string, unknown>;
}

export interface AgentRunLiveState {
  runId: string;
  conversationId?: number;
  workflow: string;
  status: 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
  nodes: AgentTimelineNode[];
  totalLatencyMs: number;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  isReplay?: boolean;
}

const AGENT_DISPLAY_MAP: Record<string, string> = {
  router: '总控路由 Agent',
  tutor: 'Java 导师 Agent',
  coder: '代码专家 Agent',
  reviewer: '代码审查 Agent',
  planner: '学习规划 Agent',
  examiner: '出题批改 Agent',
  profiler: '学习画像 Agent',
};

export function getAgentDisplayName(agent?: string, fallback?: string | null) {
  if (fallback && fallback.trim()) {
    return fallback.trim();
  }
  if (!agent) {
    return '智能体';
  }
  return AGENT_DISPLAY_MAP[agent] || agent;
}

export function createInitialRunState(): AgentRunLiveState {
  return {
    runId: '',
    workflow: 'CHAT',
    status: 'RUNNING',
    nodes: [],
    totalLatencyMs: 0,
    promptTokens: 0,
    completionTokens: 0,
    totalTokens: 0,
  };
}

function asNumber(value: unknown): number | undefined {
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined;
}

function asBoolean(value: unknown): boolean | undefined {
  return typeof value === 'boolean' ? value : undefined;
}

function asString(value: unknown): string | undefined {
  return typeof value === 'string' && value.trim() ? value : undefined;
}

function asStringArray(value: unknown): string[] | undefined {
  if (!Array.isArray(value)) {
    return undefined;
  }
  return value.filter((item): item is string => typeof item === 'string' && item.trim().length > 0);
}

/**
 * 将后端推送的单条 SSE AgentEvent 归约到协作时间线状态中。
 */
export function applyAgentEvent(state: AgentRunLiveState, event: AgentEvent): AgentRunLiveState {
  const data = event.data ?? {};

  switch (event.type) {
    case 'run_start':
      return {
        ...state,
        runId: event.runId || state.runId,
        conversationId: event.conversationId ?? state.conversationId,
        workflow: asString(data.workflow) || state.workflow,
        status: 'RUNNING',
        isReplay: false,
      };

    case 'agent_start': {
      const node: AgentTimelineNode = {
        id: `agent-${state.nodes.length + 1}-${event.timestamp ?? Date.now()}`,
        kind: 'agent',
        agent: event.agent || 'agent',
        agentName: getAgentDisplayName(event.agent, event.agentName),
        provider: event.provider,
        providerDisplayName: asString(data.providerDisplayName) || event.provider,
        model: event.model,
        fallbackUsed: asBoolean(data.fallbackUsed),
        status: 'running',
        summary: event.content || '正在执行...',
        round: asNumber(data.round),
        codeMode: asString(data.codeMode),
      };
      return {
        ...state,
        runId: event.runId || state.runId,
        conversationId: event.conversationId ?? state.conversationId,
        nodes: [...state.nodes, node],
      };
    }

    case 'tool_call': {
      const toolName = asString(data.tool) || 'tool';
      const node: AgentTimelineNode = {
        id: `tool-${state.nodes.length + 1}-${event.timestamp ?? Date.now()}`,
        kind: 'tool',
        agent: event.agent || 'agent',
        agentName: getAgentDisplayName(event.agent, event.agentName),
        status: 'running',
        summary: event.content || `调用工具 ${toolName}`,
        toolName,
        toolArgs: (data.args && typeof data.args === 'object' ? (data.args as Record<string, unknown>) : undefined),
      };
      return {
        ...state,
        nodes: [...state.nodes, node],
      };
    }

    case 'tool_result': {
      const toolName = asString(data.tool);
      const nextNodes = [...state.nodes];
      for (let i = nextNodes.length - 1; i >= 0; i -= 1) {
        if (nextNodes[i].kind === 'tool' && nextNodes[i].status === 'running' && (!toolName || nextNodes[i].toolName === toolName)) {
          nextNodes[i] = {
            ...nextNodes[i],
            status: 'completed',
            summary: event.content || nextNodes[i].summary,
            latencyMs: event.latencyMs,
          };
          break;
        }
      }
      return { ...state, nodes: nextNodes };
    }

    case 'agent_end': {
      const passed = asBoolean(data.passed);
      const nodeStatus: AgentTimelineNode['status'] = passed === false ? 'rejected' : 'completed';
      const nextNodes = [...state.nodes];
      let matchedIndex = -1;
      for (let i = nextNodes.length - 1; i >= 0; i -= 1) {
        if (nextNodes[i].kind === 'agent' && nextNodes[i].agent === event.agent && nextNodes[i].status === 'running') {
          matchedIndex = i;
          break;
        }
      }

      const patch: Partial<AgentTimelineNode> = {
        status: nodeStatus,
        provider: event.provider ?? (matchedIndex >= 0 ? nextNodes[matchedIndex].provider : undefined),
        providerDisplayName: asString(data.providerDisplayName) ?? event.provider,
        model: event.model ?? (matchedIndex >= 0 ? nextNodes[matchedIndex].model : undefined),
        fallbackUsed: asBoolean(data.fallbackUsed),
        summary: event.content || (matchedIndex >= 0 ? nextNodes[matchedIndex].summary : '已完成'),
        latencyMs: event.latencyMs,
        promptTokens: asNumber(data.promptTokens),
        completionTokens: asNumber(data.completionTokens),
        totalTokens: asNumber(data.totalTokens),
        round: asNumber(data.round),
        intent: asString(data.intent),
        codeMode: asString(data.codeMode),
        needsReview: asBoolean(data.needsReview),
        llmRouted: asBoolean(data.llmRouted),
        passed,
        score: asNumber(data.score),
        issues: asStringArray(data.issues),
      };

      if (matchedIndex >= 0) {
        nextNodes[matchedIndex] = { ...nextNodes[matchedIndex], ...patch };
      } else {
        nextNodes.push({
          id: `agent-end-${nextNodes.length + 1}`,
          kind: 'agent',
          agent: event.agent || 'agent',
          agentName: getAgentDisplayName(event.agent, event.agentName),
          status: nodeStatus,
          summary: patch.summary || '已完成',
          ...patch,
        });
      }

      return { ...state, nodes: nextNodes };
    }

    case 'error': {
      const nextNodes = state.nodes.map((node) =>
        node.status === 'running' ? { ...node, status: 'failed' as const } : node,
      );
      return {
        ...state,
        status: 'FAILED',
        nodes: nextNodes,
      };
    }

    case 'run_end': {
      const rawStatus = asString(data.status) || 'COMPLETED';
      const normalizedStatus = (['COMPLETED', 'FAILED', 'CANCELLED'].includes(rawStatus)
        ? rawStatus
        : 'COMPLETED') as AgentRunLiveState['status'];
      return {
        ...state,
        status: normalizedStatus,
        totalLatencyMs: event.latencyMs ?? state.totalLatencyMs,
        promptTokens: asNumber(data.promptTokens) ?? state.promptTokens,
        completionTokens: asNumber(data.completionTokens) ?? state.completionTokens,
        totalTokens: asNumber(data.totalTokens) ?? state.totalTokens,
      };
    }

    default:
      return state;
  }
}

/**
 * 将后端历史运行追踪详情转换为统一的协作时间线视图模型，实现“历史回放”。
 */
export function runDetailToLiveState(detail: AgentRunDetail): AgentRunLiveState {
  const nodes: AgentTimelineNode[] = detail.steps.map((step: AgentStepRecord) => {
    let parsed: Record<string, unknown> = {};
    if (step.detailJson) {
      try {
        parsed = JSON.parse(step.detailJson) as Record<string, unknown>;
      } catch {
        parsed = {};
      }
    }

    const isTool = step.stepType === 'TOOL';
    const passed = asBoolean(parsed.passed);
    let status: AgentTimelineNode['status'] = 'completed';
    if (step.status === 'FAILED') {
      status = 'failed';
    } else if (passed === false) {
      status = 'rejected';
    }

    return {
      id: `replay-${step.id}-${step.seqNo}`,
      kind: isTool ? 'tool' : 'agent',
      agent: step.agent,
      agentName: getAgentDisplayName(step.agent, step.agentName),
      provider: step.provider || undefined,
      providerDisplayName: step.provider || undefined,
      model: step.model || undefined,
      fallbackUsed: Boolean(step.fallbackUsed),
      status,
      summary: step.outputSummary || step.inputSummary || '已完成',
      latencyMs: step.latencyMs,
      promptTokens: step.promptTokens,
      completionTokens: step.completionTokens,
      totalTokens: step.totalTokens,
      round: asNumber(parsed.round),
      intent: asString(parsed.intent),
      codeMode: asString(parsed.codeMode),
      needsReview: asBoolean(parsed.needsReview),
      llmRouted: asBoolean(parsed.llmRouted),
      passed,
      score: asNumber(parsed.score),
      issues: asStringArray(parsed.issues),
      toolName: asString(parsed.tool),
      toolArgs: (parsed.args && typeof parsed.args === 'object' ? (parsed.args as Record<string, unknown>) : undefined),
    };
  });

  const rawStatus = detail.run.status;
  const status = (['RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED'].includes(rawStatus)
    ? rawStatus
    : 'COMPLETED') as AgentRunLiveState['status'];

  return {
    runId: detail.run.runId,
    conversationId: detail.run.conversationId ?? undefined,
    workflow: detail.run.workflow,
    status,
    nodes,
    totalLatencyMs: detail.run.latencyMs || 0,
    promptTokens: detail.run.promptTokens || 0,
    completionTokens: detail.run.completionTokens || 0,
    totalTokens: detail.run.totalTokens || 0,
    isReplay: true,
  };
}

/**
 * 标准 SSE 流解析器：逐帧解析 `event:` 与 `data:` 并回调结构化 {@link AgentEvent}。
 */
export async function parseAgentSseStream(
  response: Response,
  onEvent: (event: AgentEvent) => void,
) {
  if (!response.body) {
    throw new Error('后端未返回可读取的事件流');
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';

  const flushFrames = (isFinal: boolean) => {
    const normalized = buffer.replace(/\r\n/g, '\n');
    const parts = normalized.split('\n\n');
    buffer = isFinal ? '' : (parts.pop() ?? '');

    for (const frame of parts) {
      if (!frame.trim()) {
        continue;
      }
      let eventName = '';
      const dataLines: string[] = [];

      for (const line of frame.split('\n')) {
        if (line.startsWith('event:')) {
          eventName = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trimStart());
        }
      }

      if (dataLines.length === 0) {
        continue;
      }
      const rawData = dataLines.join('\n');
      if (rawData === '[DONE]') {
        continue;
      }

      try {
        const parsed = JSON.parse(rawData) as AgentEvent;
        if (!parsed.type && eventName) {
          parsed.type = eventName as AgentEvent['type'];
        }
        onEvent(parsed);
      } catch {
        // 兼容纯文本回退分片
        onEvent({
          type: 'token',
          content: rawData,
          timestamp: Date.now(),
        });
      }
    }
  };

  while (true) {
    const { value, done } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    flushFrames(false);
  }

  buffer += decoder.decode();
  if (buffer.trim()) {
    buffer += '\n\n';
    flushFrames(true);
  }
}

export function formatDuration(ms?: number) {
  if (ms === undefined || ms === null) {
    return '-';
  }
  if (ms < 1000) {
    return `${ms}ms`;
  }
  return `${(ms / 1000).toFixed(2)}s`;
}
