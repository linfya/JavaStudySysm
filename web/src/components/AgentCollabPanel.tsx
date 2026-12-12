import React, { useCallback, useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Activity,
  AlertTriangle,
  Bot,
  CheckCircle2,
  Clock,
  Code2,
  Compass,
  Cpu,
  History,
  Layers,
  Loader2,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  Wrench,
  XCircle,
} from 'lucide-react';
import { cn } from '@/lib/utils';
import {
  getAgentModels,
  getAgentRunDetail,
  getErrorMessage,
  listAgentRuns,
  type AgentRunSummary,
  type ModelCatalogSnapshot,
} from '@/lib/api';
import {
  formatDuration,
  runDetailToLiveState,
  type AgentRunLiveState,
  type AgentTimelineNode,
} from '@/lib/agentStream';

interface AgentCollabPanelProps {
  activeRun: AgentRunLiveState | null;
  conversationId: number | null;
  isGenerating: boolean;
  onSelectReplayRun: (state: AgentRunLiveState) => void;
}

type PanelTab = 'timeline' | 'models' | 'history';

const ROLE_STYLES: Record<string, { icon: React.ComponentType<{ className?: string }>; badge: string; dot: string }> = {
  router: {
    icon: Compass,
    badge: 'bg-indigo-500/12 text-indigo-700 dark:text-indigo-300 border-indigo-500/20',
    dot: 'bg-indigo-500',
  },
  tutor: {
    icon: Sparkles,
    badge: 'bg-sky-500/12 text-sky-700 dark:text-sky-300 border-sky-500/20',
    dot: 'bg-sky-500',
  },
  coder: {
    icon: Code2,
    badge: 'bg-emerald-500/12 text-emerald-700 dark:text-emerald-300 border-emerald-500/20',
    dot: 'bg-emerald-500',
  },
  reviewer: {
    icon: ShieldCheck,
    badge: 'bg-amber-500/12 text-amber-700 dark:text-amber-300 border-amber-500/20',
    dot: 'bg-amber-500',
  },
  planner: {
    icon: Layers,
    badge: 'bg-violet-500/12 text-violet-700 dark:text-violet-300 border-violet-500/20',
    dot: 'bg-violet-500',
  },
  examiner: {
    icon: Activity,
    badge: 'bg-teal-500/12 text-teal-700 dark:text-teal-300 border-teal-500/20',
    dot: 'bg-teal-500',
  },
  profiler: {
    icon: Bot,
    badge: 'bg-fuchsia-500/12 text-fuchsia-700 dark:text-fuchsia-300 border-fuchsia-500/20',
    dot: 'bg-fuchsia-500',
  },
};

const WORKFLOW_LABEL: Record<string, string> = {
  CHAT: '多 Agent 对话',
  STUDY_PLAN: '学习计划生成',
  EXERCISE_GRADING: '练习题批改',
  PROFILE_UPDATE: '学习画像更新',
};

function NodeStatusIcon({ status }: { status: AgentTimelineNode['status'] }) {
  if (status === 'running') {
    return <Loader2 className="w-3.5 h-3.5 text-sky-500 animate-spin shrink-0" />;
  }
  if (status === 'rejected') {
    return <AlertTriangle className="w-3.5 h-3.5 text-amber-500 shrink-0" />;
  }
  if (status === 'failed') {
    return <XCircle className="w-3.5 h-3.5 text-red-500 shrink-0" />;
  }
  return <CheckCircle2 className="w-3.5 h-3.5 text-emerald-500 shrink-0" />;
}

export default function AgentCollabPanel({
  activeRun,
  conversationId,
  isGenerating,
  onSelectReplayRun,
}: AgentCollabPanelProps) {
  const [tab, setTab] = useState<PanelTab>('timeline');
  const [modelCatalog, setModelCatalog] = useState<ModelCatalogSnapshot | null>(null);
  const [loadingModels, setLoadingModels] = useState(false);
  const [runs, setRuns] = useState<AgentRunSummary[]>([]);
  const [loadingRuns, setLoadingRuns] = useState(false);
  const [loadingReplayId, setLoadingReplayId] = useState<string | null>(null);
  const [panelError, setPanelError] = useState('');

  // 当新对话流开始时，自动切回协作时间线 Tab
  useEffect(() => {
    if (isGenerating) {
      setTab('timeline');
    }
  }, [isGenerating]);

  const fetchModels = useCallback(async () => {
    setLoadingModels(true);
    setPanelError('');
    try {
      const data = await getAgentModels();
      setModelCatalog(data);
    } catch (err) {
      setPanelError(getErrorMessage(err, '加载模型路由失败'));
    } finally {
      setLoadingModels(false);
    }
  }, []);

  const fetchRuns = useCallback(async () => {
    setLoadingRuns(true);
    setPanelError('');
    try {
      const data = await listAgentRuns({ limit: 25 });
      setRuns(data);
    } catch (err) {
      setPanelError(getErrorMessage(err, '加载运行历史失败'));
    } finally {
      setLoadingRuns(false);
    }
  }, []);

  useEffect(() => {
    if (tab === 'models' && !modelCatalog && !loadingModels) {
      void fetchModels();
    }
    if (tab === 'history') {
      void fetchRuns();
    }
  }, [tab, modelCatalog, loadingModels, fetchModels, fetchRuns]);

  const handleReplay = async (runId: string) => {
    setLoadingReplayId(runId);
    setPanelError('');
    try {
      const detail = await getAgentRunDetail(runId);
      onSelectReplayRun(runDetailToLiveState(detail));
      setTab('timeline');
    } catch (err) {
      setPanelError(getErrorMessage(err, '加载运行回放失败'));
    } finally {
      setLoadingReplayId(null);
    }
  };

  const agentStepCount = activeRun ? activeRun.nodes.filter((n) => n.kind === 'agent').length : 0;

  return (
    <motion.aside
      initial={{ opacity: 0, x: 20 }}
      animate={{ opacity: 1, x: 0 }}
      exit={{ opacity: 0, x: 20 }}
      transition={{ duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
      className="hidden lg:flex w-[340px] xl:w-[376px] min-h-0 glass-panel rounded-[18px] flex-col overflow-hidden shrink-0"
    >
      {/* 头部标题与 Tab 切换 */}
      <div className="p-3.5 border-b border-black/5 dark:border-white/10 space-y-2.5 bg-white/35 dark:bg-black/20">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="w-7 h-7 rounded-[9px] bg-black dark:bg-white text-white dark:text-black flex items-center justify-center">
              <Cpu className="w-3.5 h-3.5" />
            </div>
            <div>
              <h3 className="font-ui text-[13px] font-medium text-black/90 dark:text-white leading-tight">
                多 Agent 协同视图
              </h3>
              <p className="font-ui text-[11px] text-gray-text dark:text-white/45">
                {isGenerating ? '协同流水线运行中...' : activeRun?.isReplay ? '历史运行回放模式' : '实时编排 · 多模型路由'}
              </p>
            </div>
          </div>
          {isGenerating && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/12 border border-emerald-500/25 px-2 py-0.5 text-[11px] text-emerald-700 dark:text-emerald-300 font-ui">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
              Live
            </span>
          )}
        </div>

        <div className="grid grid-cols-3 gap-1 p-1 rounded-[11px] bg-black/[0.04] dark:bg-white/[0.06]">
          {(
            [
              { id: 'timeline', label: '协作时间线', icon: Activity },
              { id: 'models', label: '模型路由', icon: Cpu },
              { id: 'history', label: '运行回放', icon: History },
            ] as const
          ).map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className={cn(
                  'flex items-center justify-center gap-1 rounded-[8px] py-1.5 font-ui text-[12px] transition-all duration-200',
                  active
                    ? 'bg-white dark:bg-white/15 text-black dark:text-white shadow-sm font-medium'
                    : 'text-gray-text dark:text-white/55 hover:text-black dark:hover:text-white',
                )}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* 主体内容 */}
      <div className="flex-1 min-h-0 overflow-y-auto p-3.5 custom-scrollbar space-y-3">
        {panelError && (
          <div className="rounded-[10px] border border-red-500/20 bg-red-500/8 px-3 py-2 text-[12px] text-red-600 dark:text-red-300">
            {panelError}
          </div>
        )}

        <AnimatePresence mode="wait">
          {tab === 'timeline' && (
            <motion.div
              key="timeline"
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.2 }}
              className="space-y-3"
            >
              {activeRun && activeRun.nodes.length > 0 ? (
                <>
                  {/* 顶部统计指标卡片 */}
                  <div className="grid grid-cols-3 gap-2">
                    <div className="rounded-[12px] border border-black/5 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-2.5">
                      <div className="text-[10px] font-ui text-gray-text dark:text-white/45">协同节点</div>
                      <div className="text-[15px] font-ui font-semibold text-black dark:text-white mt-0.5">
                        {agentStepCount}
                        <span className="text-[11px] font-normal text-gray-text dark:text-white/45 ml-0.5">步</span>
                      </div>
                    </div>
                    <div className="rounded-[12px] border border-black/5 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-2.5">
                      <div className="text-[10px] font-ui text-gray-text dark:text-white/45">总耗时</div>
                      <div className="text-[15px] font-ui font-semibold text-black dark:text-white mt-0.5">
                        {activeRun.status === 'RUNNING' ? '...' : formatDuration(activeRun.totalLatencyMs)}
                      </div>
                    </div>
                    <div className="rounded-[12px] border border-black/5 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-2.5">
                      <div className="text-[10px] font-ui text-gray-text dark:text-white/45">Token 消耗</div>
                      <div className="text-[15px] font-ui font-semibold text-black dark:text-white mt-0.5">
                        {activeRun.totalTokens > 0 ? activeRun.totalTokens.toLocaleString() : '-'}
                      </div>
                    </div>
                  </div>

                  {activeRun.isReplay && (
                    <div className="rounded-[10px] border border-indigo-500/20 bg-indigo-500/8 px-3 py-1.5 text-[11px] text-indigo-700 dark:text-indigo-300 flex items-center justify-between">
                      <span>回放：{WORKFLOW_LABEL[activeRun.workflow] || activeRun.workflow}</span>
                      <span className="font-mono opacity-75">{activeRun.runId.slice(0, 12)}</span>
                    </div>
                  )}

                  {/* 垂直协作时间线 */}
                  <div className="relative pl-4 space-y-2.5">
                    <div className="absolute left-[7px] top-2 bottom-2 w-px bg-black/10 dark:bg-white/12" />
                    {activeRun.nodes.map((node) => {
                      const roleStyle = ROLE_STYLES[node.agent] || ROLE_STYLES.tutor;
                      const RoleIcon = node.kind === 'tool' ? Wrench : roleStyle.icon;

                      return (
                        <motion.div
                          key={node.id}
                          initial={{ opacity: 0, y: 8 }}
                          animate={{ opacity: 1, y: 0 }}
                          transition={{ duration: 0.22 }}
                          className="relative"
                        >
                          {/* 节点圆点 */}
                          <span
                            className={cn(
                              'absolute -left-[13px] top-3.5 w-2.5 h-2.5 rounded-full ring-2 ring-white dark:ring-neutral-900',
                              node.kind === 'tool' ? 'bg-slate-400' : roleStyle.dot,
                              node.status === 'running' && 'animate-pulse',
                            )}
                          />

                          <div
                            className={cn(
                              'rounded-[12px] border p-3 transition-colors',
                              node.kind === 'tool'
                                ? 'border-dashed border-black/10 dark:border-white/15 bg-black/[0.02] dark:bg-white/[0.03]'
                                : 'border-black/6 dark:border-white/10 bg-white/65 dark:bg-white/[0.04]',
                              node.status === 'rejected' && 'border-amber-500/35 bg-amber-500/[0.06]',
                            )}
                          >
                            {/* 第一行：角色 + 轮次 + 状态 */}
                            <div className="flex items-center justify-between gap-2">
                              <div className="flex items-center gap-1.5 min-w-0">
                                <span
                                  className={cn(
                                    'inline-flex items-center gap-1 rounded-[7px] border px-1.5 py-0.5 text-[11px] font-ui font-medium shrink-0',
                                    node.kind === 'tool'
                                      ? 'bg-slate-500/10 text-slate-700 dark:text-slate-300 border-slate-500/20'
                                      : roleStyle.badge,
                                  )}
                                >
                                  <RoleIcon className="w-3 h-3" />
                                  {node.kind === 'tool' ? node.toolName : node.agentName}
                                </span>
                                {node.round && (
                                  <span className="text-[10px] font-ui px-1.5 py-0.5 rounded bg-black/5 dark:bg-white/10 text-gray-text dark:text-white/65 shrink-0">
                                    第 {node.round} 轮
                                  </span>
                                )}
                              </div>
                              <NodeStatusIcon status={node.status} />
                            </div>

                            {/* 模型厂商与模型徽章 */}
                            {node.kind === 'agent' && (node.provider || node.model) && (
                              <div className="mt-1.5 flex flex-wrap items-center gap-1.5 text-[10px] font-mono">
                                <span className="px-1.5 py-0.5 rounded bg-black/[0.05] dark:bg-white/[0.08] text-black/75 dark:text-white/75">
                                  {node.providerDisplayName || node.provider} · {node.model}
                                </span>
                                {node.fallbackUsed && (
                                  <span className="px-1.5 py-0.5 rounded bg-amber-500/15 text-amber-700 dark:text-amber-300 font-ui">
                                    已降级回退
                                  </span>
                                )}
                              </div>
                            )}

                            {/* 摘要文本 */}
                            <p className="mt-1.5 text-[12px] text-black/80 dark:text-white/80 leading-relaxed break-words">
                              {node.summary}
                            </p>

                            {/* Router 决策细节 */}
                            {node.intent && (
                              <div className="mt-2 flex flex-wrap gap-1.5 text-[10px] font-ui">
                                <span className="px-1.5 py-0.5 rounded bg-indigo-500/12 text-indigo-700 dark:text-indigo-300">
                                  意图：{node.intent}
                                  {node.codeMode ? ` / ${node.codeMode}` : ''}
                                </span>
                                {node.needsReview && (
                                  <span className="px-1.5 py-0.5 rounded bg-amber-500/15 text-amber-700 dark:text-amber-300">
                                    开启 Reviewer 反思审查
                                  </span>
                                )}
                              </div>
                            )}

                            {/* Reviewer 评分与问题清单 */}
                            {node.score !== undefined && (
                              <div className="mt-2 space-y-1.5">
                                <div className="flex items-center justify-between text-[11px] font-ui">
                                  <span
                                    className={cn(
                                      'font-medium',
                                      node.passed
                                        ? 'text-emerald-600 dark:text-emerald-300'
                                        : 'text-amber-600 dark:text-amber-300',
                                    )}
                                  >
                                    {node.passed ? '审查通过' : '打回 Coder 重写'}
                                  </span>
                                  <span className="font-mono font-semibold text-black dark:text-white">
                                    {node.score}/100
                                  </span>
                                </div>
                                <div className="h-1.5 w-full rounded-full bg-black/8 dark:bg-white/10 overflow-hidden">
                                  <div
                                    className={cn(
                                      'h-full rounded-full transition-all duration-500',
                                      node.passed ? 'bg-emerald-500' : 'bg-amber-500',
                                    )}
                                    style={{ width: `${Math.min(100, Math.max(0, node.score))}%` }}
                                  />
                                </div>
                                {node.issues && node.issues.length > 0 && (
                                  <ul className="mt-1.5 space-y-1 rounded-[8px] bg-black/[0.03] dark:bg-white/[0.04] p-2 text-[11px] text-black/75 dark:text-white/75">
                                    {node.issues.map((issue, idx) => (
                                      <li key={idx} className="leading-snug">
                                        {idx + 1}. {issue}
                                      </li>
                                    ))}
                                  </ul>
                                )}
                              </div>
                            )}

                            {/* 底部耗时与 Token */}
                            {(node.latencyMs !== undefined || (node.totalTokens ?? 0) > 0) && (
                              <div className="mt-2 pt-1.5 border-t border-black/5 dark:border-white/8 flex items-center justify-between text-[10px] font-mono text-gray-text dark:text-white/45">
                                <span className="inline-flex items-center gap-1">
                                  <Clock className="w-2.5 h-2.5" />
                                  {formatDuration(node.latencyMs)}
                                </span>
                                {(node.totalTokens ?? 0) > 0 && (
                                  <span>{node.totalTokens?.toLocaleString()} tok</span>
                                )}
                              </div>
                            )}
                          </div>
                        </motion.div>
                      );
                    })}
                  </div>
                </>
              ) : (
                /* 空态：多 Agent 协同拓扑说明卡片 */
                <div className="space-y-3 py-2">
                  <div className="rounded-[14px] border border-black/6 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-3.5 space-y-3">
                    <div className="text-[12px] font-ui font-medium text-black/85 dark:text-white">
                      多 Agent 协同编排拓扑
                    </div>
                    <div className="space-y-2 text-[11px] font-ui">
                      <div className="rounded-[10px] border border-indigo-500/25 bg-indigo-500/8 px-3 py-2 text-indigo-700 dark:text-indigo-300">
                        1. 总控路由 Agent（Router）— 意图识别与分流
                      </div>
                      <div className="pl-3 border-l-2 border-black/10 dark:border-white/12 space-y-1.5">
                        <div className="rounded-[9px] bg-sky-500/8 border border-sky-500/20 px-2.5 py-1.5 text-sky-700 dark:text-sky-300">
                          Java 导师（Tutor）· 概念讲解 + 知识库工具
                        </div>
                        <div className="rounded-[9px] bg-emerald-500/8 border border-emerald-500/20 px-2.5 py-1.5 text-emerald-700 dark:text-emerald-300">
                          代码专家（Coder）⇄ 审查专家（Reviewer）· 反思修订闭环
                        </div>
                        <div className="rounded-[9px] bg-violet-500/8 border border-violet-500/20 px-2.5 py-1.5 text-violet-700 dark:text-violet-300">
                          规划顾问（Planner）/ 出题批改（Examiner）· 学习数据工具
                        </div>
                      </div>
                    </div>
                    <p className="text-[11px] text-gray-text dark:text-white/50 leading-relaxed">
                      发送任意 Java 问题（尤其是代码生成/纠错/优化任务），这里将实时呈现多 Agent 协作流转、模型厂商命中情况、审查评分与 Token 统计。
                    </p>
                  </div>
                </div>
              )}
            </motion.div>
          )}

          {tab === 'models' && (
            <motion.div
              key="models"
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.2 }}
              className="space-y-3"
            >
              <div className="flex items-center justify-between">
                <span className="text-[12px] font-ui font-medium text-black/80 dark:text-white/85">
                  已接入模型厂商
                </span>
                <button
                  type="button"
                  onClick={() => void fetchModels()}
                  className="inline-flex items-center gap-1 text-[11px] text-gray-text dark:text-white/55 hover:text-black dark:hover:text-white"
                >
                  <RefreshCw className={cn('w-3 h-3', loadingModels && 'animate-spin')} /> 刷新
                </button>
              </div>

              {loadingModels && !modelCatalog ? (
                <div className="flex justify-center py-8 text-gray-text dark:text-white/50">
                  <Loader2 className="w-4 h-4 animate-spin" />
                </div>
              ) : modelCatalog ? (
                <>
                  <div className="grid grid-cols-2 gap-2">
                    {modelCatalog.providers.map((p) => (
                      <div
                        key={p.provider}
                        className="rounded-[11px] border border-black/6 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-2.5"
                      >
                        <div className="flex items-center justify-between gap-1">
                          <span className="text-[12px] font-ui font-medium text-black dark:text-white truncate">
                            {p.displayName}
                          </span>
                          <span
                            className={cn(
                              'w-2 h-2 rounded-full shrink-0',
                              p.active ? 'bg-emerald-500' : 'bg-black/20 dark:bg-white/25',
                            )}
                            title={p.active ? '已激活' : '未配置 API Key'}
                          />
                        </div>
                        <div className="text-[10px] font-mono text-gray-text dark:text-white/45 mt-1 truncate">
                          {p.defaultModel || p.provider}
                        </div>
                        <div className="text-[10px] font-ui mt-1">
                          {p.active ? (
                            <span className="text-emerald-600 dark:text-emerald-300">在线可用</span>
                          ) : (
                            <span className="text-gray-text dark:text-white/40">待配 Key（自动回退）</span>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>

                  <div className="pt-1 space-y-2">
                    <div className="text-[12px] font-ui font-medium text-black/80 dark:text-white/85">
                      各 Agent 角色模型路由表
                    </div>
                    {modelCatalog.roles.map((r) => {
                      const style = ROLE_STYLES[r.role] || ROLE_STYLES.tutor;
                      return (
                        <div
                          key={r.role}
                          className="rounded-[11px] border border-black/6 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-2.5 space-y-1"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className={cn('px-1.5 py-0.5 rounded-[6px] border text-[11px] font-ui font-medium', style.badge)}>
                              {r.displayName}
                            </span>
                            <span className="text-[10px] font-mono text-black/75 dark:text-white/75 truncate">
                              {r.activeProvider} / {r.activeModel}
                            </span>
                          </div>
                          <p className="text-[11px] text-gray-text dark:text-white/50 leading-snug">
                            {r.responsibility}
                          </p>
                          {r.fallbackUsed && (
                            <div className="text-[10px] text-amber-600 dark:text-amber-300 font-ui">
                              当前触发降级回退（配好首选厂商 Key 后自动切换）
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </>
              ) : null}
            </motion.div>
          )}

          {tab === 'history' && (
            <motion.div
              key="history"
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.2 }}
              className="space-y-2.5"
            >
              <div className="flex items-center justify-between">
                <span className="text-[12px] font-ui font-medium text-black/80 dark:text-white/85">
                  近期协作运行记录
                </span>
                <button
                  type="button"
                  onClick={() => void fetchRuns()}
                  className="inline-flex items-center gap-1 text-[11px] text-gray-text dark:text-white/55 hover:text-black dark:hover:text-white"
                >
                  <RefreshCw className={cn('w-3 h-3', loadingRuns && 'animate-spin')} /> 刷新
                </button>
              </div>

              {loadingRuns && runs.length === 0 ? (
                <div className="flex justify-center py-8 text-gray-text dark:text-white/50">
                  <Loader2 className="w-4 h-4 animate-spin" />
                </div>
              ) : runs.length === 0 ? (
                <div className="rounded-[12px] border border-dashed border-black/10 dark:border-white/12 p-6 text-center text-[12px] text-gray-text dark:text-white/45">
                  暂无运行记录（请先执行一次对话、学习计划生成或练习批改）
                </div>
              ) : (
                <div className="space-y-2">
                  {runs.map((run) => {
                    const isCurrentConv = conversationId !== null && run.conversationId === conversationId;
                    const isSelected = activeRun?.runId === run.runId;
                    return (
                      <button
                        key={run.runId}
                        type="button"
                        onClick={() => void handleReplay(run.runId)}
                        disabled={loadingReplayId === run.runId}
                        className={cn(
                          'w-full text-left rounded-[11px] border p-2.5 transition-all duration-200 space-y-1',
                          isSelected
                            ? 'border-black/25 dark:border-white/30 bg-black/[0.06] dark:bg-white/[0.10]'
                            : 'border-black/6 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] hover:bg-white/80 dark:hover:bg-white/[0.08]',
                        )}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-[11px] font-ui font-medium text-black/85 dark:text-white">
                            {WORKFLOW_LABEL[run.workflow] || run.workflow}
                            {isCurrentConv && (
                              <span className="ml-1.5 text-[10px] px-1.5 py-0.5 rounded bg-sky-500/12 text-sky-700 dark:text-sky-300">
                                当前会话
                              </span>
                            )}
                          </span>
                          {loadingReplayId === run.runId ? (
                            <Loader2 className="w-3 h-3 animate-spin" />
                          ) : (
                            <span
                              className={cn(
                                'text-[10px] font-mono',
                                run.status === 'COMPLETED'
                                  ? 'text-emerald-600 dark:text-emerald-300'
                                  : run.status === 'FAILED'
                                    ? 'text-red-500'
                                    : 'text-amber-600',
                              )}
                            >
                              {run.status}
                            </span>
                          )}
                        </div>
                        <p className="text-[12px] text-black/75 dark:text-white/75 line-clamp-2">
                          {run.inputSummary || '无输入摘要'}
                        </p>
                        <div className="flex items-center justify-between text-[10px] font-mono text-gray-text dark:text-white/45 pt-0.5">
                          <span>{formatDuration(run.latencyMs)}</span>
                          <span>{run.totalTokens > 0 ? `${run.totalTokens.toLocaleString()} tok` : '-'}</span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
            </motion.div>
          )}
        </AnimatePresence>
      </div>
    </motion.aside>
  );
}
