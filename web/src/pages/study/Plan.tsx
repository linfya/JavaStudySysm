import React, { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { AnimatePresence, motion } from 'framer-motion';
import { ArrowRightCircle, Calendar, CheckCircle2, Circle, Cpu, Loader2, Sparkles, Trash2 } from 'lucide-react';
import { CustomSelect } from '@/components/CustomSelect';
import {
  deleteStudyPlan,
  generateStudyPlan,
  getCurrentPlan,
  getErrorMessage,
  getStudyPlanDetail,
  listStudyPlans,
  updateStudyPlanPhase,
  updateStudyPlanTaskStatus,
  type StudyPlan,
  type StudyPlanPhase,
  type StudyPlanSummary,
  type StudyPlanTask,
} from '@/lib/api';

function formatPlanTime(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '未知时间';
  }
  return date.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function buildPlanOptionLabel(item: StudyPlanSummary) {
  const statusLabel = item.status === 'ACTIVE' ? '当前计划' : item.status === 'COMPLETED' ? '已完成' : '历史计划';
  return `${statusLabel} · ${item.title} · ${formatPlanTime(item.generatedAt)}`;
}

export default function StudyPlan() {
  const [isGenerating, setIsGenerating] = useState(false);
  const [isLoading, setIsLoading] = useState(true);
  const [isDeletingPlan, setIsDeletingPlan] = useState(false);
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [plan, setPlan] = useState<StudyPlan | null>(null);
  const [planSummaries, setPlanSummaries] = useState<StudyPlanSummary[]>([]);
  const [selectedPlanId, setSelectedPlanId] = useState<number | null>(null);
  const [base, setBase] = useState('零基础');
  const [duration, setDuration] = useState('1-2 小时');
  const [goal, setGoal] = useState('');
  const [errorMessage, setErrorMessage] = useState('');
  const [updatingPhaseNo, setUpdatingPhaseNo] = useState<number | null>(null);
  const [updatingTaskId, setUpdatingTaskId] = useState<number | null>(null);

  const resetForm = () => {
    setBase('零基础');
    setDuration('1-2 小时');
    setGoal('');
  };

  const syncFormWithPlan = (result: StudyPlan | null) => {
    if (!result) {
      return;
    }
    setBase(result.baseLevel || '零基础');
    setDuration(result.dailyHoursLabel || '1-2 小时');
    setGoal(result.goal || '');
  };

  const loadPlanById = async (planId: number, cancelled = false) => {
    const result = await getStudyPlanDetail(planId);
    if (!cancelled) {
      setPlan(result);
      setSelectedPlanId(result.id);
      syncFormWithPlan(result);
    }
    return result;
  };

  useEffect(() => {
    let cancelled = false;

    const loadPlans = async () => {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const [summaries, currentPlan] = await Promise.all([listStudyPlans(), getCurrentPlan()]);
        if (cancelled) {
          return;
        }

        setPlanSummaries(summaries);

        if (currentPlan) {
          setPlan(currentPlan);
          setSelectedPlanId(currentPlan.id);
          syncFormWithPlan(currentPlan);
          return;
        }

        if (summaries.length > 0) {
          await loadPlanById(summaries[0].id, cancelled);
          return;
        }

        setPlan(null);
        setSelectedPlanId(null);
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '学习计划加载失败'));
          setPlan(null);
          setPlanSummaries([]);
          setSelectedPlanId(null);
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    };

    void loadPlans();

    return () => {
      cancelled = true;
    };
  }, []);

  const totalTaskCount = useMemo(
    () => plan?.phases.reduce((sum, phase) => sum + phase.tasks.length, 0) ?? 0,
    [plan],
  );
  const completedTaskCount = useMemo(
    () => plan?.phases.reduce((sum, phase) => sum + phase.tasks.filter((task) => task.completed).length, 0) ?? 0,
    [plan],
  );
  const planOptions = useMemo(() => planSummaries.map(buildPlanOptionLabel), [planSummaries]);
  const selectedPlanLabel = useMemo(() => {
    const current = planSummaries.find((item) => item.id === selectedPlanId);
    return current ? buildPlanOptionLabel(current) : (planOptions[0] ?? '暂无学习计划');
  }, [planOptions, planSummaries, selectedPlanId]);

  const refreshPlanSummaries = async (preferredPlanId?: number) => {
    const summaries = await listStudyPlans();
    setPlanSummaries(summaries);
    if (preferredPlanId !== undefined) {
      setSelectedPlanId(preferredPlanId);
      return summaries;
    }
    if (!summaries.some((item) => item.id === selectedPlanId)) {
      setSelectedPlanId(summaries[0]?.id ?? null);
    }
    return summaries;
  };

  const handlePlanSelect = async (optionLabel: string) => {
    const selectedSummary = planSummaries.find((item) => buildPlanOptionLabel(item) === optionLabel);
    if (!selectedSummary || selectedSummary.id === selectedPlanId || isLoading || isGenerating || isDeletingPlan) {
      return;
    }

    setIsLoading(true);
    setErrorMessage('');

    try {
      await loadPlanById(selectedSummary.id);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '学习计划切换失败'));
    } finally {
      setIsLoading(false);
    }
  };

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!goal.trim() || isGenerating) {
      return;
    }

    setIsGenerating(true);
    setErrorMessage('');

    try {
      const result = await generateStudyPlan({
        baseLevel: base,
        goal: goal.trim(),
        dailyHours: duration,
      });
      setPlan(result);
      setSelectedPlanId(result.id);
      syncFormWithPlan(result);
      await refreshPlanSummaries(result.id);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '生成学习计划失败'));
    } finally {
      setIsGenerating(false);
    }
  };

  const handleDeletePlan = async () => {
    if (!plan || isDeletingPlan) {
      return;
    }

    setIsDeletingPlan(true);
    setErrorMessage('');

    try {
      const deletedPlanId = plan.id;
      await deleteStudyPlan(deletedPlanId);
      setShowDeleteConfirm(false);

      const summaries = await listStudyPlans();
      setPlanSummaries(summaries);

      if (summaries.length === 0) {
        setPlan(null);
        setSelectedPlanId(null);
        resetForm();
        return;
      }

      const nextSummary = summaries.find((item) => item.status === 'ACTIVE') ?? summaries[0];
      await loadPlanById(nextSummary.id);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '删除学习计划失败'));
    } finally {
      setIsDeletingPlan(false);
    }
  };

  const handleSetCurrentPhase = async (phase: StudyPlanPhase) => {
    if (!plan || phase.current || updatingPhaseNo !== null) {
      return;
    }

    setUpdatingPhaseNo(phase.phaseNo);
    setErrorMessage('');

    try {
      const result = await updateStudyPlanPhase(plan.id, { currentPhaseNo: phase.phaseNo });
      setPlan(result);
      syncFormWithPlan(result);
      await refreshPlanSummaries(result.id);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '更新当前阶段失败'));
    } finally {
      setUpdatingPhaseNo(null);
    }
  };

  const handleToggleTask = async (task: StudyPlanTask) => {
    if (!plan || updatingTaskId !== null) {
      return;
    }

    setUpdatingTaskId(task.id);
    setErrorMessage('');

    try {
      const result = await updateStudyPlanTaskStatus(plan.id, task.id, { completed: !task.completed });
      setPlan(result);
      syncFormWithPlan(result);
      await refreshPlanSummaries(result.id);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '更新任务状态失败'));
    } finally {
      setUpdatingTaskId(null);
    }
  };

  return (
    <>
      <div className="flex-1 flex flex-col min-h-0 px-4 md:px-[120px] py-8 h-[calc(100vh-80px)] max-h-[calc(100vh-80px)] overflow-hidden">
        <div className="w-full max-w-6xl mx-auto flex-1 min-h-0 min-w-0 flex flex-col md:flex-row gap-8 overflow-hidden">
          <motion.div
            initial={{ opacity: 0, x: -20 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
            className="w-full md:w-[400px] shrink-0 min-h-0 max-h-full glass-panel rounded-[18px] p-6 flex flex-col overflow-y-auto custom-scrollbar"
          >
            <div className="mb-6">
              <h2 className="font-display font-bold text-[24px] text-black dark:text-white">定制学习计划</h2>
              <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1">告诉 AI 你的目标，生成专属学习路径。</p>
            </div>

            <form onSubmit={handleGenerate} className="flex flex-col gap-5">
              <div className="flex flex-col gap-2">
                <label className="font-ui font-medium text-[14px] text-black dark:text-white">已有学习计划</label>
                <CustomSelect
                  value={selectedPlanLabel}
                  onChange={(value) => void handlePlanSelect(value)}
                  options={planOptions.length > 0 ? planOptions : ['暂无学习计划']}
                />
                <p className="font-sans text-[12px] text-gray-text dark:text-white/45">
                  {planSummaries.length > 0 ? '选择后将展示对应学习计划详情。' : '当前还没有学习计划，生成后会自动出现在列表中。'}
                </p>
              </div>

              <div className="flex flex-col gap-2">
                <label className="font-ui font-medium text-[14px] text-black dark:text-white">当前基础</label>
                <CustomSelect
                  value={base}
                  onChange={setBase}
                  options={['零基础', '了解基本语法', '熟悉面向对象', '有项目经验']}
                />
              </div>

              <div className="flex flex-col gap-2">
                <label className="font-ui font-medium text-[14px] text-black dark:text-white">学习目标</label>
                <textarea
                  value={goal}
                  onChange={(e) => setGoal(e.target.value)}
                  placeholder="例如：想在一个月内掌握 Spring Boot 并能写简单的 CRUD 接口..."
                  className="w-full bg-white/40 dark:bg-black/40 backdrop-blur-md border border-white/40 dark:border-white/10 shadow-sm rounded-[10px] px-3 py-2.5 font-sans text-[14px] text-black dark:text-white outline-none focus:bg-white/60 focus:dark:bg-black/60 focus:border-white/60 focus:dark:border-white/20 transition-all duration-300 ease-smooth resize-none h-24 placeholder:text-black/40 dark:placeholder:text-white/40"
                />
              </div>

              <div className="flex flex-col gap-2">
                <label className="font-ui font-medium text-[14px] text-black dark:text-white">每日学习时长</label>
                <CustomSelect
                  value={duration}
                  onChange={setDuration}
                  options={['1-2 小时', '2-4 小时', '4小时以上']}
                />
              </div>

              {errorMessage && (
                <div className="rounded-[12px] border border-red-500/15 bg-red-500/8 px-4 py-3 font-sans text-[14px] text-red-600 dark:text-red-300">
                  {errorMessage}
                </div>
              )}

              <button
                type="submit"
                disabled={isGenerating || !goal.trim()}
                className="w-full h-11 mt-4 bg-black dark:bg-white text-white dark:text-black rounded-[10px] font-ui font-medium text-[15px] flex items-center justify-center gap-2 hover:bg-black/90 dark:hover:bg-white/90 hover:shadow-md active:scale-[0.98] disabled:opacity-70 transition-all duration-200"
              >
                {isGenerating ? (
                  <div className="w-4 h-4 border-2 border-white/30 dark:border-black/30 border-t-white dark:border-t-black rounded-full animate-spin" />
                ) : (
                  <>
                    <Sparkles className="w-4 h-4" />
                    {plan ? '重新生成计划' : '生成专属计划'}
                  </>
                )}
              </button>
            </form>
          </motion.div>

          <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
            className="flex-1 min-w-0 min-h-0 max-h-full glass-panel rounded-[18px] p-6 md:p-8 flex flex-col overflow-hidden"
          >
            {isLoading ? (
              <div className="flex-1 flex flex-col gap-6">
                <div className="w-1/3 h-8 bg-black/5 dark:bg-white/10 rounded-md animate-pulse" />
                <div className="w-full h-24 bg-black/5 dark:bg-white/10 rounded-xl animate-pulse" />
                <div className="w-full h-24 bg-black/5 dark:bg-white/10 rounded-xl animate-pulse delay-75" />
                <div className="w-full h-24 bg-black/5 dark:bg-white/10 rounded-xl animate-pulse delay-150" />
              </div>
            ) : !plan && !isGenerating ? (
              <div className="flex-1 flex flex-col items-center justify-center text-gray-text dark:text-white/40">
                <Calendar className="w-12 h-12 mb-4 opacity-20" />
                <p className="font-sans text-[15px]">填写左侧信息，生成你的学习计划</p>
              </div>
            ) : isGenerating ? (
              <div className="flex-1 flex flex-col gap-6">
                <div className="w-1/3 h-8 bg-black/5 dark:bg-white/10 rounded-md animate-pulse" />
                <div className="w-full h-24 bg-black/5 dark:bg-white/10 rounded-xl animate-pulse" />
                <div className="w-full h-24 bg-black/5 dark:bg-white/10 rounded-xl animate-pulse delay-75" />
                <div className="w-full h-24 bg-black/5 dark:bg-white/10 rounded-xl animate-pulse delay-150" />
              </div>
            ) : plan ? (
              <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="flex-1 min-w-0 min-h-0 flex flex-col gap-6 overflow-hidden">
                <div className="shrink-0 flex flex-col gap-4 border-b border-black/5 dark:border-white/10 pb-5">
                  <div className="flex flex-col md:flex-row md:items-start md:justify-between gap-4">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <h2 className="font-display font-bold text-[24px] text-black dark:text-white">{plan.title}</h2>
                        <span className="inline-flex items-center gap-1 rounded-full bg-violet-500/12 border border-violet-500/20 px-2.5 py-0.5 text-[11px] font-ui text-violet-700 dark:text-violet-300">
                          <Cpu className="w-3 h-3" />
                          StateGraph 个性化编排
                        </span>
                      </div>
                      <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1">
                        预计周期：{plan.estimatedWeeks} 周 · 每日 {plan.dailyHoursLabel}
                      </p>
                      {plan.summary && (
                        <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-2 break-words [overflow-wrap:anywhere]">{plan.summary}</p>
                      )}
                      {plan.runId && (
                        <Link
                          to={`/agent/studio?runId=${encodeURIComponent(plan.runId)}`}
                          className="mt-2 inline-flex items-center gap-1.5 text-[12px] font-ui text-indigo-600 dark:text-indigo-300 hover:underline"
                        >
                          查看本次 StudyPlanGraph 执行轨迹（画像聚合 → 规划 → 校验）→
                        </Link>
                      )}
                    </div>

                    <div className="flex items-start gap-3 self-start md:self-auto">
                      <div className="flex items-center gap-2 flex-wrap justify-end">
                        <span className="px-4 py-2 bg-black/5 dark:bg-white/10 text-black dark:text-white rounded-[8px] font-ui text-[14px] font-medium">
                          {plan.status === 'COMPLETED' ? '已完成' : plan.status === 'ACTIVE' ? '进行中' : '已归档'}
                        </span>
                        <span className="px-4 py-2 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 rounded-[8px] font-ui text-[14px] font-medium">
                          已完成 {completedTaskCount}/{totalTaskCount} 项任务
                        </span>
                      </div>

                      <button
                        type="button"
                        onClick={() => setShowDeleteConfirm(true)}
                        disabled={isDeletingPlan}
                        className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-[10px] border border-black/10 dark:border-white/10 text-gray-text dark:text-white/60 hover:bg-red-50 dark:hover:bg-red-500/20 hover:text-red-500 transition-colors disabled:opacity-60"
                        aria-label="删除学习计划"
                      >
                        {isDeletingPlan ? <Loader2 className="w-4 h-4 animate-spin" /> : <Trash2 className="w-4 h-4" />}
                      </button>
                    </div>
                  </div>
                </div>

                <div className="flex-1 min-h-0 overflow-y-auto pr-2 pb-1 flex flex-col gap-4 custom-scrollbar">
                  {plan.phases.map((phase) => (
                    <div
                      key={phase.id}
                      className={`rounded-[12px] p-5 border transition-all duration-200 ${phase.current
                        ? 'bg-black/[0.04] dark:bg-white/[0.06] border-black/10 dark:border-white/20'
                        : 'bg-white/60 dark:bg-black/40 border-black/5 dark:border-white/10'
                      }`}
                    >
                      <div className="flex flex-col gap-3 md:flex-row md:items-start md:justify-between mb-3">
                        <div>
                          <div className="flex flex-wrap items-center gap-2 mb-2">
                            <span className="bg-black dark:bg-white text-white dark:text-black text-[12px] font-ui font-bold px-2 py-1 rounded-[4px]">
                              {phase.weekLabel}
                            </span>
                            {phase.current && (
                              <span className="px-2 py-1 rounded-[999px] bg-blue-500/10 text-blue-700 dark:text-blue-300 text-[12px] font-ui font-medium">
                                当前阶段
                              </span>
                            )}
                            {phase.completed && (
                              <span className="px-2 py-1 rounded-[999px] bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 text-[12px] font-ui font-medium">
                                已完成
                              </span>
                            )}
                          </div>
                          <h3 className="font-display font-semibold text-[16px] text-black dark:text-white">{phase.title}</h3>
                          {phase.description && (
                            <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1 break-words [overflow-wrap:anywhere]">{phase.description}</p>
                          )}
                        </div>

                        {!phase.current && plan.status !== 'COMPLETED' && plan.status !== 'ARCHIVED' && (
                          <button
                            type="button"
                            disabled={updatingPhaseNo !== null}
                            onClick={() => void handleSetCurrentPhase(phase)}
                            className="inline-flex items-center gap-2 rounded-[10px] border border-black/10 dark:border-white/10 px-3 py-2 font-ui text-[13px] text-black dark:text-white hover:bg-black/5 dark:hover:bg-white/5 disabled:opacity-60 transition-colors"
                          >
                            {updatingPhaseNo === phase.phaseNo ? <Loader2 className="w-4 h-4 animate-spin" /> : <ArrowRightCircle className="w-4 h-4" />}
                            设为当前阶段
                          </button>
                        )}
                      </div>

                      <ul className="flex flex-col gap-2 ml-1">
                        {phase.tasks.map((task) => {
                          const taskLoading = updatingTaskId === task.id;
                          const disableTaskAction = taskLoading || updatingTaskId !== null || plan.status === 'ARCHIVED';
                          return (
                            <li key={task.id}>
                              <button
                                type="button"
                                disabled={disableTaskAction}
                                onClick={() => void handleToggleTask(task)}
                                className="w-full flex items-start gap-3 text-left rounded-[10px] px-3 py-2 hover:bg-black/5 dark:hover:bg-white/5 disabled:opacity-60 transition-colors"
                              >
                                {taskLoading ? (
                                  <Loader2 className="w-4 h-4 mt-0.5 shrink-0 animate-spin text-gray-text dark:text-white/60" />
                                ) : task.completed ? (
                                  <CheckCircle2 className="w-4 h-4 mt-0.5 shrink-0 text-emerald-600 dark:text-emerald-300" />
                                ) : (
                                  <Circle className="w-4 h-4 mt-0.5 shrink-0 text-gray-text dark:text-white/60" />
                                )}
                                <span className={`font-sans text-[14px] break-words [overflow-wrap:anywhere] ${task.completed
                                  ? 'text-gray-text/70 dark:text-white/40 line-through'
                                  : 'text-gray-text dark:text-white/70'
                                }`}>
                                  {task.content}
                                </span>
                              </button>
                            </li>
                          );
                        })}
                      </ul>
                    </div>
                  ))}
                </div>
              </motion.div>
            ) : null}
          </motion.div>
        </div>
      </div>

      <AnimatePresence>
        {showDeleteConfirm && plan && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-50 flex items-center justify-center bg-black/45 px-4 backdrop-blur-sm"
            onClick={() => {
              if (!isDeletingPlan) {
                setShowDeleteConfirm(false);
              }
            }}
          >
            <motion.div
              initial={{ opacity: 0, y: 16, scale: 0.96 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 16, scale: 0.96 }}
              transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
              onClick={(event) => event.stopPropagation()}
              className="w-full max-w-md glass-panel rounded-[18px] border border-white/40 dark:border-white/10 p-6 shadow-2xl"
            >
              <div className="flex items-start gap-4">
                <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[12px] bg-red-500/10 text-red-500">
                  <Trash2 className="w-5 h-5" />
                </div>
                <div className="min-w-0">
                  <h3 className="font-display font-bold text-[22px] text-black dark:text-white">确认删除学习计划</h3>
                  <p className="mt-2 font-sans text-[14px] leading-6 text-gray-text dark:text-white/60 break-words [overflow-wrap:anywhere]">
                    删除后将无法恢复，计划“{plan.title}”的阶段与任务记录也会一起移除。
                  </p>
                </div>
              </div>

              <div className="mt-6 flex items-center justify-end gap-3">
                <button
                  type="button"
                  onClick={() => setShowDeleteConfirm(false)}
                  disabled={isDeletingPlan}
                  className="h-10 px-4 rounded-[10px] border border-black/10 dark:border-white/10 font-ui text-[14px] text-black dark:text-white hover:bg-black/5 dark:hover:bg-white/5 transition-colors disabled:opacity-60"
                >
                  取消
                </button>
                <button
                  type="button"
                  onClick={() => void handleDeletePlan()}
                  disabled={isDeletingPlan}
                  className="h-10 px-4 rounded-[10px] bg-red-500 text-white font-ui text-[14px] font-medium inline-flex items-center justify-center gap-2 hover:bg-red-500/90 transition-colors disabled:opacity-60 min-w-[112px]"
                >
                  {isDeletingPlan ? <Loader2 className="w-4 h-4 animate-spin" /> : <Trash2 className="w-4 h-4" />}
                  确认删除
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  );
}
