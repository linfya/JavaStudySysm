import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { Link, useSearchParams } from 'react-router-dom';
import {
  Activity,
  ArrowRight,
  Bot,
  CheckCircle2,
  Clock,
  Code2,
  Cpu,
  Database,
  Layers,
  Loader2,
  RefreshCw,
  ShieldCheck,
  Terminal,
  Zap,
} from 'lucide-react';
import { cn } from '@/lib/utils';
import {
  getAgentModels,
  getAgentRunDetail,
  getErrorMessage,
  getRagStatus,
  getSandboxStatus,
  listAgentRuns,
  type AgentRunSummary,
  type ModelCatalogSnapshot,
  type RagStatus,
  type SandboxStatus,
} from '@/lib/api';
import {
  formatDuration,
  runDetailToLiveState,
  type AgentRunLiveState,
} from '@/lib/agentStream';

const WORKFLOW_OPTIONS = [
  { value: '', label: '全部工作流' },
  { value: 'CHAT', label: '多 Agent 对话' },
  { value: 'STUDY_PLAN', label: '学习计划 StateGraph' },
  { value: 'EXERCISE_GRADING', label: '练习批改 StateGraph' },
  { value: 'PROFILE_UPDATE', label: '异步画像 Profiler' },
];

const WORKFLOW_BADGE: Record<string, string> = {
  CHAT: 'bg-sky-500/12 text-sky-700 dark:text-sky-300 border-sky-500/20',
  STUDY_PLAN: 'bg-violet-500/12 text-violet-700 dark:text-violet-300 border-violet-500/20',
  EXERCISE_GRADING: 'bg-emerald-500/12 text-emerald-700 dark:text-emerald-300 border-emerald-500/20',
  PROFILE_UPDATE: 'bg-fuchsia-500/12 text-fuchsia-700 dark:text-fuchsia-300 border-fuchsia-500/20',
};

const WORKFLOW_LABEL: Record<string, string> = {
  CHAT: '多 Agent 对话',
  STUDY_PLAN: '学习计划 Graph',
  EXERCISE_GRADING: '沙箱批改 Graph',
  PROFILE_UPDATE: '异步画像 Profiler',
};

export default function AgentStudio() {
  const [searchParams] = useSearchParams();
  const initialRunId = searchParams.get('runId');
  const [models, setModels] = useState<ModelCatalogSnapshot | null>(null);
  const [ragStatus, setRagStatus] = useState<RagStatus | null>(null);
  const [sandboxStatus, setSandboxStatus] = useState<SandboxStatus | null>(null);
  const [runs, setRuns] = useState<AgentRunSummary[]>([]);
  const [workflowFilter, setWorkflowFilter] = useState('');
  const [selectedRun, setSelectedRun] = useState<AgentRunLiveState | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadingDetailId, setLoadingDetailId] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState('');

  const loadAll = useCallback(async (wf = workflowFilter) => {
    setLoading(true);
    setErrorMessage('');
    try {
      const [modelRes, ragRes, sandboxRes, runRes] = await Promise.all([
        getAgentModels(),
        getRagStatus(),
        getSandboxStatus(),
        listAgentRuns({ workflow: wf || undefined, limit: 30 }),
      ]);
      setModels(modelRes);
      setRagStatus(ragRes);
      setSandboxStatus(sandboxRes);
      setRuns(runRes);
      const targetRunId = initialRunId || runRes[0]?.runId;
      if (targetRunId) {
        const detail = await getAgentRunDetail(targetRunId).catch(() => null);
        setSelectedRun(detail ? runDetailToLiveState(detail) : null);
      } else {
        setSelectedRun(null);
      }
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '加载多 Agent 监控中心失败（请先登录）'));
    } finally {
      setLoading(false);
    }
  }, [workflowFilter, initialRunId]);

  useEffect(() => {
    void loadAll(workflowFilter);
  }, [workflowFilter, loadAll]);

  const handleSelectRun = async (runId: string) => {
    setLoadingDetailId(runId);
    try {
      const detail = await getAgentRunDetail(runId);
      setSelectedRun(runDetailToLiveState(detail));
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '加载运行详情失败'));
    } finally {
      setLoadingDetailId(null);
    }
  };

  const metrics = useMemo(() => {
    const total = runs.length;
    const completed = runs.filter((r) => r.status === 'COMPLETED').length;
    const totalTokens = runs.reduce((sum, r) => sum + (r.totalTokens || 0), 0);
    const avgLatency = total > 0 ? Math.round(runs.reduce((sum, r) => sum + (r.latencyMs || 0), 0) / total) : 0;
    const successRate = total > 0 ? Math.round((completed / total) * 100) : 100;
    return { total, totalTokens, avgLatency, successRate };
  }, [runs]);

  const activeProvidersCount = models ? models.providers.filter((p) => p.active).length : 0;

  return (
    <div className="flex-1 flex flex-col px-4 md:px-[80px] xl:px-[120px] py-8 min-h-[calc(100vh-80px)]">
      <div className="w-full max-w-7xl mx-auto space-y-6">
        {/* 顶部标题 */}
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          animate={{ opacity: 1, y: 0 }}
          className="flex flex-col md:flex-row md:items-end justify-between gap-4"
        >
          <div>
            <div className="inline-flex items-center gap-1.5 rounded-full bg-indigo-500/12 border border-indigo-500/20 px-3 py-1 text-[12px] font-ui text-indigo-700 dark:text-indigo-300 mb-2">
              <Cpu className="w-3.5 h-3.5" />
              Multi-Agent Orchestration Observatory
            </div>
            <h1 className="font-display font-bold text-[30px] text-black dark:text-white tracking-tight">
              AI 多智能体编排中心
            </h1>
            <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1">
              实时观测多厂商模型路由、Redis Stack 向量 RAG、Docker Java 沙箱与四大协同工作流运行轨迹
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadAll(workflowFilter)}
            disabled={loading}
            className="h-10 px-4 rounded-[11px] bg-black dark:bg-white text-white dark:text-black font-ui text-[13px] inline-flex items-center gap-2 self-start md:self-auto disabled:opacity-60"
          >
            <RefreshCw className={cn('w-4 h-4', loading && 'animate-spin')} />
            刷新监控快照
          </button>
        </motion.div>

        {errorMessage && (
          <div className="rounded-[14px] border border-red-500/20 bg-red-500/8 px-4 py-3 text-[13px] text-red-600 dark:text-red-300">
            {errorMessage}
          </div>
        )}

        {/* 四大基础设施实时状态卡片 */}
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          <div className="glass-panel rounded-[16px] p-5 space-y-2">
            <div className="flex items-center justify-between text-gray-text dark:text-white/55 text-[12px] font-ui">
              <span className="inline-flex items-center gap-1.5"><Cpu className="w-4 h-4 text-indigo-500" /> 多厂商模型路由</span>
              <span className="text-emerald-600 dark:text-emerald-300 font-medium">{activeProvidersCount}/{models?.providers.length ?? 0} 在线</span>
            </div>
            <div className="font-display font-bold text-[24px] text-black dark:text-white">
              {models?.roles.length ?? 7} <span className="text-[13px] font-normal text-gray-text dark:text-white/50">Agent 角色</span>
            </div>
            <div className="flex flex-wrap gap-1 pt-1">
              {models?.providers.map((p) => (
                <span
                  key={p.provider}
                  className={cn(
                    'text-[10px] font-ui px-1.5 py-0.5 rounded',
                    p.active
                      ? 'bg-emerald-500/12 text-emerald-700 dark:text-emerald-300'
                      : 'bg-black/5 dark:bg-white/10 text-gray-text dark:text-white/45',
                  )}
                >
                  {p.provider}
                </span>
              ))}
            </div>
          </div>

          <div className="glass-panel rounded-[16px] p-5 space-y-2">
            <div className="flex items-center justify-between text-gray-text dark:text-white/55 text-[12px] font-ui">
              <span className="inline-flex items-center gap-1.5"><Database className="w-4 h-4 text-sky-500" /> Redis Stack RAG</span>
              <span className={ragStatus?.vectorStoreReady ? 'text-emerald-600 dark:text-emerald-300' : 'text-amber-600 dark:text-amber-300'}>
                {ragStatus?.vectorStoreReady ? '向量就绪' : '关键词降级'}
              </span>
            </div>
            <div className="font-display font-bold text-[24px] text-black dark:text-white">
              {ragStatus?.totalChunks ?? 0} <span className="text-[13px] font-normal text-gray-text dark:text-white/50">向量切片</span>
            </div>
            <div className="text-[11px] font-mono text-gray-text dark:text-white/50 truncate">
              {ragStatus ? `${ragStatus.embeddingModel} · ${ragStatus.indexedTopics}/${ragStatus.totalTopics} 篇` : '-'}
            </div>
          </div>

          <div className="glass-panel rounded-[16px] p-5 space-y-2">
            <div className="flex items-center justify-between text-gray-text dark:text-white/55 text-[12px] font-ui">
              <span className="inline-flex items-center gap-1.5"><Terminal className="w-4 h-4 text-emerald-500" /> Java 安全代码沙箱</span>
              <span
                className={
                  sandboxStatus?.dockerAvailable && sandboxStatus?.imageReady
                    ? 'text-emerald-600 dark:text-emerald-300'
                    : 'text-amber-600 dark:text-amber-300'
                }
              >
                {sandboxStatus?.dockerAvailable
                  ? (sandboxStatus.imageReady ? 'Docker 隔离就绪' : '缺少 Docker 镜像')
                  : 'JDK 受限沙箱'}
              </span>
            </div>
            <div className="font-display font-bold text-[22px] text-black dark:text-white truncate">
              {sandboxStatus?.dockerAvailable && sandboxStatus?.imageReady ? '容器隔离' : '子进程沙箱'}
            </div>
            <div className="text-[11px] font-mono text-gray-text dark:text-white/50 truncate" title={sandboxStatus?.message}>
              {sandboxStatus?.dockerAvailable && !sandboxStatus?.imageReady
                ? `请执行 docker pull ${sandboxStatus.dockerImage}`
                : (sandboxStatus?.dockerImage || 'eclipse-temurin:21-jdk-alpine')}
            </div>
          </div>

          <div className="glass-panel rounded-[16px] p-5 space-y-2">
            <div className="flex items-center justify-between text-gray-text dark:text-white/55 text-[12px] font-ui">
              <span className="inline-flex items-center gap-1.5"><Zap className="w-4 h-4 text-amber-500" /> 近期协同统计</span>
              <span className="text-emerald-600 dark:text-emerald-300 font-mono">成功率 {metrics.successRate}%</span>
            </div>
            <div className="font-display font-bold text-[24px] text-black dark:text-white">
              {metrics.totalTokens.toLocaleString()} <span className="text-[13px] font-normal text-gray-text dark:text-white/50">Tokens</span>
            </div>
            <div className="text-[11px] font-mono text-gray-text dark:text-white/50">
              {metrics.total} 次运行 · 平均耗时 {formatDuration(metrics.avgLatency)}
            </div>
          </div>
        </div>

        {/* 四大编排工作流全景卡片 */}
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
          {[
            {
              title: '对话协同编排',
              engine: 'Router + 反思闭环',
              flow: 'Router → Tutor / Coder ⇄ Reviewer(2轮) + 工具调用',
              to: '/chat',
              icon: Bot,
            },
            {
              title: '学习计划生成',
              engine: 'Spring AI StateGraph',
              flow: '并行聚合(画像/错题/历史) → Planner → 校验重试环',
              to: '/study/plan',
              icon: Layers,
            },
            {
              title: '编程题沙箱批改',
              engine: 'Spring AI StateGraph',
              flow: 'Docker 沙箱运行 → Examiner 评分 → 自动入错题本',
              to: '/study/exercise',
              icon: Code2,
            },
            {
              title: '学习者画像追踪',
              engine: 'Async Profiler',
              flow: '交互结束异步评估 → 12 维掌握度 + 遗忘曲线雷达图',
              to: '/study',
              icon: ShieldCheck,
            },
          ].map((wf) => {
            const Icon = wf.icon;
            return (
              <Link
                key={wf.title}
                to={wf.to}
                className="glass-panel rounded-[16px] p-4 flex flex-col justify-between gap-3 hover:shadow-md hover:-translate-y-0.5 transition-all group"
              >
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <span className="inline-flex items-center gap-1.5 font-ui font-semibold text-[14px] text-black dark:text-white">
                      <Icon className="w-4 h-4 text-indigo-500" />
                      {wf.title}
                    </span>
                    <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-black/5 dark:bg-white/10 text-gray-text dark:text-white/65">
                      {wf.engine}
                    </span>
                  </div>
                  <p className="text-[12px] text-gray-text dark:text-white/55 leading-relaxed">{wf.flow}</p>
                </div>
                <span className="text-[12px] font-ui text-indigo-600 dark:text-indigo-300 inline-flex items-center gap-1 group-hover:translate-x-0.5 transition-transform">
                  进入体验 <ArrowRight className="w-3.5 h-3.5" />
                </span>
              </Link>
            );
          })}
        </div>

        {/* 运行监控列表 + 步骤时间线回放 */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          {/* 左侧：运行记录列表 */}
          <div className="lg:col-span-5 glass-panel rounded-[18px] p-5 flex flex-col gap-3 min-h-[460px]">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="font-display font-semibold text-[16px] text-black dark:text-white inline-flex items-center gap-2">
                <Activity className="w-4 h-4 text-indigo-500" />
                全平台 Agent 运行流水
              </h2>
              <div className="flex flex-wrap gap-1">
                {WORKFLOW_OPTIONS.map((opt) => (
                  <button
                    key={opt.value || 'all'}
                    type="button"
                    onClick={() => setWorkflowFilter(opt.value)}
                    className={cn(
                      'px-2 py-1 rounded-[7px] text-[11px] font-ui transition-colors',
                      workflowFilter === opt.value
                        ? 'bg-black dark:bg-white text-white dark:text-black'
                        : 'bg-black/5 dark:bg-white/10 text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white',
                    )}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="flex-1 overflow-y-auto space-y-2 max-h-[520px] custom-scrollbar pr-1">
              {loading && runs.length === 0 ? (
                <div className="flex justify-center py-12 text-gray-text dark:text-white/50">
                  <Loader2 className="w-5 h-5 animate-spin" />
                </div>
              ) : runs.length === 0 ? (
                <div className="rounded-[12px] border border-dashed border-black/10 dark:border-white/15 p-8 text-center text-[13px] text-gray-text dark:text-white/50">
                  暂无追踪记录，去发起一次多 Agent 对话、生成学习计划或提交练习题即可看到完整轨迹
                </div>
              ) : (
                runs.map((run) => {
                  const active = selectedRun?.runId === run.runId;
                  return (
                    <button
                      key={run.runId}
                      type="button"
                      onClick={() => void handleSelectRun(run.runId)}
                      className={cn(
                        'w-full text-left rounded-[12px] border p-3 transition-all space-y-1.5',
                        active
                          ? 'border-indigo-500/40 bg-indigo-500/[0.08]'
                          : 'border-black/6 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] hover:bg-white/85 dark:hover:bg-white/[0.08]',
                      )}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span
                          className={cn(
                            'text-[11px] font-ui px-2 py-0.5 rounded-full border',
                            WORKFLOW_BADGE[run.workflow] || 'bg-black/5 text-black dark:text-white border-black/10',
                          )}
                        >
                          {WORKFLOW_LABEL[run.workflow] || run.workflow}
                        </span>
                        <span className="text-[11px] font-mono text-gray-text dark:text-white/50">
                          {loadingDetailId === run.runId ? '加载中...' : run.status}
                        </span>
                      </div>
                      <p className="text-[13px] text-black/85 dark:text-white/85 line-clamp-2">
                        {run.inputSummary || '无输入摘要'}
                      </p>
                      <div className="flex items-center justify-between text-[11px] font-mono text-gray-text dark:text-white/45">
                        <span>{formatDuration(run.latencyMs)}</span>
                        <span>{run.totalTokens > 0 ? `${run.totalTokens.toLocaleString()} tok` : '-'}</span>
                      </div>
                    </button>
                  );
                })
              )}
            </div>
          </div>

          {/* 右侧：运行步骤时间线详情 */}
          <div className="lg:col-span-7 glass-panel rounded-[18px] p-5 flex flex-col gap-4 min-h-[460px]">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-black/5 dark:border-white/10 pb-3">
              <div>
                <h2 className="font-display font-semibold text-[16px] text-black dark:text-white">
                  协同执行时间线详情
                </h2>
                <p className="text-[12px] font-mono text-gray-text dark:text-white/50 mt-0.5">
                  {selectedRun ? `${selectedRun.runId} · ${WORKFLOW_LABEL[selectedRun.workflow] || selectedRun.workflow}` : '在左侧选择一条运行记录进行回放'}
                </p>
              </div>
              {selectedRun && (
                <div className="flex items-center gap-3 text-[12px] font-mono">
                  <span className="px-2.5 py-1 rounded bg-black/5 dark:bg-white/10 text-black dark:text-white">
                    {formatDuration(selectedRun.totalLatencyMs)}
                  </span>
                  <span className="px-2.5 py-1 rounded bg-indigo-500/12 text-indigo-700 dark:text-indigo-300">
                    {selectedRun.totalTokens.toLocaleString()} tok
                  </span>
                </div>
              )}
            </div>

            {selectedRun && selectedRun.nodes.length > 0 ? (
              <div className="relative pl-5 space-y-3 overflow-y-auto max-h-[500px] custom-scrollbar pr-1">
                <div className="absolute left-[9px] top-2 bottom-2 w-px bg-black/10 dark:bg-white/15" />
                {selectedRun.nodes.map((node, index) => (
                  <div key={node.id} className="relative">
                    <span className="absolute -left-[15px] top-4 w-3 h-3 rounded-full bg-indigo-500 ring-2 ring-white dark:ring-neutral-900" />
                    <div className="rounded-[13px] border border-black/6 dark:border-white/10 bg-white/65 dark:bg-white/[0.04] p-3.5 space-y-1.5">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2">
                          <span className="text-[11px] font-mono text-gray-text dark:text-white/45">#{index + 1}</span>
                          <span className="font-ui font-medium text-[13px] text-black dark:text-white">
                            {node.kind === 'tool' ? `工具 · ${node.toolName}` : node.agentName}
                          </span>
                          {node.provider && (
                            <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-black/5 dark:bg-white/10 text-black/75 dark:text-white/75">
                              {node.provider} · {node.model}
                            </span>
                          )}
                          {node.fallbackUsed && (
                            <span className="text-[10px] font-ui px-1.5 py-0.5 rounded bg-amber-500/15 text-amber-700 dark:text-amber-300">
                              降级回退
                            </span>
                          )}
                        </div>
                        <span className="inline-flex items-center gap-1 text-[11px] font-mono text-gray-text dark:text-white/50">
                          <Clock className="w-3 h-3" /> {formatDuration(node.latencyMs)}
                          {(node.totalTokens ?? 0) > 0 && ` · ${node.totalTokens} tok`}
                        </span>
                      </div>
                      <p className="text-[12px] text-black/80 dark:text-white/80 leading-relaxed">{node.summary}</p>
                      {node.score !== undefined && (
                        <div className="inline-flex items-center gap-1.5 text-[11px] font-ui text-emerald-700 dark:text-emerald-300">
                          <CheckCircle2 className="w-3.5 h-3.5" />
                          评分 {node.score}/100 · {node.passed ? '通过' : '打回重写'}
                        </div>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            ) : (
              <div className="flex-1 flex items-center justify-center text-[13px] text-gray-text dark:text-white/45">
                暂无可回放的步骤详情
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
