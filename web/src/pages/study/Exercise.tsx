import React, { useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { ArrowRight, CheckCircle2, Code2, Copy, FileCode2, Play, RotateCcw, Terminal, X, AlertTriangle, Loader2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import ReactMarkdown from 'react-markdown';
import { CustomSelect } from '@/components/CustomSelect';
import {
  createErrorBookItem,
  getErrorMessage,
  getExerciseMeta,
  getNextExercise,
  runJavaInSandbox,
  submitExercise,
  type ExerciseEvaluation,
  type ExerciseMeta,
  type ExerciseQuestion,
  type SandboxRunResult,
} from '@/lib/api';

const DEFAULT_EDITOR_CODE = `public class Main {
    public static void main(String[] args) {
        // TODO: 在这里完成你的代码
        System.out.println("Hello Java");
    }
}`;

export default function Exercise() {
  const [answer, setAnswer] = useState(DEFAULT_EDITOR_CODE);
  const [question, setQuestion] = useState<ExerciseQuestion | null>(null);
  const [evaluation, setEvaluation] = useState<ExerciseEvaluation | null>(null);
  const [meta, setMeta] = useState<ExerciseMeta | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isQuestionLoading, setIsQuestionLoading] = useState(false);
  const [isEvaluating, setIsEvaluating] = useState(false);
  const [isAddingToErrorBook, setIsAddingToErrorBook] = useState(false);
  const [category, setCategory] = useState('');
  const [difficulty, setDifficulty] = useState('');
  const [errorMessage, setErrorMessage] = useState('');
  const [outputMessage, setOutputMessage] = useState('点击“沙箱运行”在安全隔离环境中真实编译并执行 Java 代码。');
  const [sandboxResult, setSandboxResult] = useState<SandboxRunResult | null>(null);
  const [isRunningSandbox, setIsRunningSandbox] = useState(false);
  const [isCopying, setIsCopying] = useState(false);
  const [isFeedbackOpen, setIsFeedbackOpen] = useState(false);

  useEffect(() => {
    let cancelled = false;

    const loadMeta = async () => {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const result = await getExerciseMeta();
        if (cancelled) {
          return;
        }
        setMeta(result);
        setCategory(result.categories[0]?.value || '');
        setDifficulty(result.difficulties[0]?.value || '');
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '练习配置加载失败'));
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    };

    void loadMeta();

    return () => {
      cancelled = true;
    };
  }, []);

  const categoryMap = useMemo(
    () => new Map((meta?.categories ?? []).map((item) => [item.value, item.label])),
    [meta],
  );
  const difficultyMap = useMemo(
    () => new Map((meta?.difficulties ?? []).map((item) => [item.value, item.label])),
    [meta],
  );

  const loadQuestion = async (nextCategory = category, nextDifficulty = difficulty) => {
    if (!nextCategory && !nextDifficulty) {
      return;
    }

    setIsQuestionLoading(true);
    setErrorMessage('');
    setEvaluation(null);
    setSandboxResult(null);
    setOutputMessage('点击“沙箱运行”在安全隔离环境中真实编译并执行 Java 代码。');

    try {
      const result = await getNextExercise({
        categoryCode: nextCategory || undefined,
        difficultyCode: nextDifficulty || undefined,
      });
      setQuestion(result);
      if (!result) {
        setAnswer(DEFAULT_EDITOR_CODE);
        return;
      }
      setAnswer(result.starterCode?.trim() ? result.starterCode : DEFAULT_EDITOR_CODE);
    } catch (error) {
      setQuestion(null);
      setAnswer(DEFAULT_EDITOR_CODE);
      setErrorMessage(getErrorMessage(error, '加载题目失败'));
    } finally {
      setIsQuestionLoading(false);
    }
  };

  useEffect(() => {
    if (!meta) {
      return;
    }

    if (!category && !difficulty) {
      return;
    }

    void loadQuestion(category, difficulty);
  }, [meta, category, difficulty]);

  const categoryOptions = useMemo(() => meta?.categories.map((item) => item.value) ?? [], [meta]);
  const difficultyOptions = useMemo(() => meta?.difficulties.map((item) => item.value) ?? [], [meta]);
  const categoryLabel = useMemo(() => categoryMap.get(category) ?? category, [category, categoryMap]);
  const difficultyLabel = useMemo(() => difficultyMap.get(difficulty) ?? difficulty, [difficulty, difficultyMap]);
  const editorLineNumbers = useMemo(() => answer.split('\n').map((_, index) => index + 1), [answer]);

  const handleSubmit = async () => {
    if (!answer.trim() || !question || isEvaluating) {
      return;
    }

    setIsEvaluating(true);
    setErrorMessage('');

    try {
      const result = await submitExercise(question.id, { answer: answer.trim() });
      setEvaluation(result);
      if (result.sandboxResult) {
        setSandboxResult(result.sandboxResult);
      }
      setIsFeedbackOpen(true);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '提交批改失败'));
    } finally {
      setIsEvaluating(false);
    }
  };

  const handleAddToErrorBook = async () => {
    if (!question || !evaluation || evaluation.addedToErrorBook || isAddingToErrorBook) {
      return;
    }

    setIsAddingToErrorBook(true);
    setErrorMessage('');

    try {
      const result = await createErrorBookItem({
        exerciseId: question.id,
        submissionId: evaluation.submissionId,
      });
      setEvaluation((prev) =>
        prev
          ? {
              ...prev,
              addedToErrorBook: true,
              errorBookItemId: result.id,
            }
          : prev,
      );
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '加入错题本失败'));
    } finally {
      setIsAddingToErrorBook(false);
    }
  };

  const handleResetCode = () => {
    setAnswer(question?.starterCode?.trim() ? question.starterCode : DEFAULT_EDITOR_CODE);
    setOutputMessage('已恢复为题目默认代码模板。');
  };

  const closeFeedback = () => {
    setIsFeedbackOpen(false);
  };

  const handleRunPreview = async () => {
    if (!answer.trim() || isRunningSandbox) {
      return;
    }
    setIsRunningSandbox(true);
    setErrorMessage('');
    setOutputMessage('正在安全沙箱中编译并运行 Java 代码...');
    try {
      const result = await runJavaInSandbox({ code: answer });
      setSandboxResult(result);
      setOutputMessage(result.summary);
    } catch (error) {
      const msg = getErrorMessage(error, '沙箱运行失败');
      setOutputMessage(msg);
      setErrorMessage(msg);
    } finally {
      setIsRunningSandbox(false);
    }
  };

  const handleCopyCode = async () => {
    if (!navigator?.clipboard) {
      setOutputMessage('当前环境不支持剪贴板复制，请手动复制代码。');
      return;
    }

    try {
      setIsCopying(true);
      await navigator.clipboard.writeText(answer);
      setOutputMessage('代码已复制到剪贴板。');
    } catch {
      setOutputMessage('复制失败，请手动复制当前代码。');
    } finally {
      setIsCopying(false);
    }
  };

  return (
    <div className="flex-1 flex flex-col px-4 md:px-[64px] py-6 min-h-[calc(100vh-80px)]">
      <div className="w-full max-w-7xl mx-auto flex flex-col gap-5">
        <motion.div
          initial={{ opacity: 0, y: -10 }}
          animate={{ opacity: 1, y: 0 }}
          className="relative z-20 flex flex-col lg:flex-row lg:items-center lg:justify-between gap-3 glass-panel rounded-[16px] p-3 overflow-visible"
        >
          <div className="flex flex-wrap items-center gap-3">
            <div className="w-[150px]">
              <CustomSelect
                value={category || '请选择分类'}
                onChange={setCategory}
                options={categoryOptions}
                className="py-1.5 px-3 rounded-[8px] text-[13px] font-ui"
              />
            </div>
            <div className="w-[130px]">
              <CustomSelect
                value={difficulty || '请选择难度'}
                onChange={setDifficulty}
                options={difficultyOptions}
                className="py-1.5 px-3 rounded-[8px] text-[13px] font-ui"
              />
            </div>
            <div className="text-[13px] text-gray-text dark:text-white/55 font-ui">
              当前：{categoryLabel || '未选择'} / {difficultyLabel || '未选择'}
            </div>
          </div>
          <button
            type="button"
            onClick={() => void loadQuestion()}
            disabled={isQuestionLoading || isEvaluating}
            className="flex items-center gap-1 font-ui text-[13px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors disabled:opacity-60"
          >
            {isQuestionLoading ? '加载中...' : '下一题'} <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </motion.div>

        {errorMessage && (
          <div className="rounded-[16px] border border-red-500/15 bg-red-500/8 px-4 py-3 text-[14px] text-red-600 dark:text-red-300">
            {errorMessage}
          </div>
        )}

        <div className="grid grid-cols-1 xl:grid-cols-[1.02fr_1.18fr] gap-4">
          <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
            className="glass-panel rounded-[18px] p-6 md:p-7 min-h-[560px]"
          >
            {isLoading || isQuestionLoading ? (
              <div className="space-y-4 animate-pulse">
                <div className="h-6 w-20 rounded bg-black/5 dark:bg-white/10" />
                <div className="h-8 w-72 rounded bg-black/5 dark:bg-white/10" />
                <div className="h-24 rounded bg-black/5 dark:bg-white/10" />
              </div>
            ) : question ? (
              <>
                <div className="flex flex-wrap items-center gap-2 mb-4">
                  <span className="bg-black/5 dark:bg-white/10 text-black dark:text-white px-2 py-1 rounded-[6px] font-ui text-[12px] font-medium">
                    {question.type}
                  </span>
                  <span className="bg-[#5ae14c]/20 text-[#2b8a20] px-2 py-1 rounded-[6px] font-ui text-[12px] font-medium">
                    {question.difficultyLabel || difficultyLabel}
                  </span>
                  <span className="bg-blue-500/10 text-blue-600 dark:text-blue-300 px-2 py-1 rounded-[6px] font-ui text-[12px] font-medium">
                    {categoryLabel}
                  </span>
                </div>
                <h2 className="font-display font-bold text-[21px] text-black dark:text-white mb-3">{question.title}</h2>
                <div className="prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/70 prose-p:my-2 prose-ul:my-2 prose-ol:my-2 prose-pre:my-3">
                  <ReactMarkdown>{question.contentMarkdown}</ReactMarkdown>
                </div>
              </>
            ) : (
              <div className="text-[14px] text-gray-text dark:text-white/45">当前没有可练习的题目</div>
            )}
          </motion.div>

          <motion.div
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, delay: 0.08, ease: [0.22, 1, 0.36, 1] }}
            className="glass-panel rounded-[18px] overflow-hidden min-h-[560px]"
          >
            <div className="flex flex-col border-b border-black/5 dark:border-white/10">
              <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-2 px-4 py-3">
                <div>
                  <div className="flex items-center gap-2 text-black dark:text-white">
                    <Code2 className="w-4 h-4" />
                    <span className="font-ui text-[14px] font-medium">在线 Java 编辑器</span>
                  </div>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => void handleRunPreview()}
                    disabled={!question || isRunningSandbox}
                    className="px-3 h-9 rounded-[10px] bg-emerald-500/12 border border-emerald-500/25 text-emerald-700 dark:text-emerald-300 text-[13px] font-ui flex items-center gap-1.5 hover:bg-emerald-500/20 transition-colors disabled:opacity-60"
                  >
                    {isRunningSandbox ? <Loader2 className="w-4 h-4 animate-spin" /> : <Play className="w-4 h-4" />}
                    {isRunningSandbox ? '沙箱编译中...' : '沙箱运行'}
                  </button>
                  <button
                    type="button"
                    onClick={handleCopyCode}
                    disabled={!answer.trim() || isCopying}
                    className="px-3 h-9 rounded-[10px] bg-black/5 dark:bg-white/10 text-black dark:text-white text-[13px] font-ui flex items-center gap-1.5 hover:bg-black/10 dark:hover:bg-white/15 transition-colors disabled:opacity-60"
                  >
                    <Copy className="w-4 h-4" /> {isCopying ? '复制中...' : '复制代码'}
                  </button>
                  <button
                    type="button"
                    onClick={handleResetCode}
                    disabled={!question}
                    className="px-3 h-9 rounded-[10px] bg-black/5 dark:bg-white/10 text-black dark:text-white text-[13px] font-ui flex items-center gap-1.5 hover:bg-black/10 dark:hover:bg-white/15 transition-colors disabled:opacity-60"
                  >
                    <RotateCcw className="w-4 h-4" /> 重置模板
                  </button>
                </div>
              </div>

              <div className="px-4 pb-3 flex flex-wrap gap-3 text-[12px] font-ui text-gray-text dark:text-white/50">
                <span className="inline-flex items-center gap-1.5"><FileCode2 className="w-3.5 h-3.5" /> {question?.language?.toUpperCase() || 'JAVA'}</span>
                <span>建议包含 `public class` 与 `main` 方法</span>
              </div>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-[1fr_300px] min-h-[500px]">
              <div className="border-r border-black/5 dark:border-white/10 bg-[#fbfbfc] dark:bg-[#0e1116]">
                <div className="flex h-full">
                  <div className="w-12 shrink-0 border-r border-black/5 dark:border-white/10 bg-black/[0.03] dark:bg-white/[0.03] py-3 px-2 text-right text-[11px] leading-5 text-gray-text dark:text-white/35 font-mono select-none">
                    {editorLineNumbers.map((line) => (
                      <div key={line}>{line}</div>
                    ))}
                  </div>
                  <textarea
                    value={answer}
                    onChange={(e) => setAnswer(e.target.value)}
                    disabled={isEvaluating || !question}
                    spellCheck={false}
                    placeholder="在此输入你的 Java 代码..."
                    className="w-full min-h-[500px] bg-transparent px-4 py-4 font-mono text-[13px] leading-5 text-black dark:text-white outline-none resize-none disabled:opacity-70"
                  />
                </div>
              </div>

              <div className="flex flex-col bg-[#111318] text-white/90">
                <div className="p-3.5 border-b border-white/10 flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Terminal className="w-4 h-4 text-emerald-400" />
                    <span className="font-ui text-[13px] font-medium">Java 沙箱终端</span>
                  </div>
                  {sandboxResult && (
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-white/10 text-white/75">
                      {sandboxResult.executionMode === 'DOCKER' ? 'Docker 容器' : sandboxResult.executionMode === 'LOCAL_PROCESS' ? 'JDK 沙箱' : sandboxResult.executionMode}
                    </span>
                  )}
                </div>

                <div className="flex-1 p-4 space-y-3 font-mono text-[12px] leading-5 overflow-y-auto custom-scrollbar">
                  {sandboxResult ? (
                    <>
                      <div className="flex flex-wrap items-center gap-2 text-[11px]">
                        <span
                          className={
                            sandboxResult.success
                              ? 'px-2 py-0.5 rounded bg-emerald-500/20 text-emerald-300'
                              : 'px-2 py-0.5 rounded bg-amber-500/20 text-amber-300'
                          }
                        >
                          {sandboxResult.summary}
                        </span>
                        <span className="text-white/50">{sandboxResult.latencyMs}ms</span>
                        <span className="text-white/50">exit={sandboxResult.exitCode}</span>
                      </div>

                      {sandboxResult.stdout && (
                        <div>
                          <div className="text-[10px] uppercase tracking-wider text-emerald-400/80 mb-1">stdout</div>
                          <pre className="m-0 whitespace-pre-wrap break-words rounded-[8px] bg-white/[0.05] p-2.5 text-emerald-200">{sandboxResult.stdout}</pre>
                        </div>
                      )}

                      {sandboxResult.stderr && (
                        <div>
                          <div className="text-[10px] uppercase tracking-wider text-rose-400/85 mb-1">stderr</div>
                          <pre className="m-0 whitespace-pre-wrap break-words rounded-[8px] bg-rose-500/10 border border-rose-500/20 p-2.5 text-rose-200">{sandboxResult.stderr}</pre>
                        </div>
                      )}

                      {!sandboxResult.stdout && !sandboxResult.stderr && (
                        <div className="text-white/50">（程序执行结束，无标准输出）</div>
                      )}
                    </>
                  ) : (
                    <pre className="m-0 whitespace-pre-wrap break-words text-white/60">{outputMessage}</pre>
                  )}
                </div>
              </div>
            </div>

            <div className="px-4 py-3 border-t border-black/5 dark:border-white/10 flex flex-wrap items-center justify-end gap-2">
              {evaluation && (
                <button
                  type="button"
                  onClick={() => setIsFeedbackOpen(true)}
                  className="px-4 h-9 bg-[#5ae14c]/10 hover:bg-[#5ae14c]/20 text-[#2b8a20] rounded-[10px] font-ui text-[13px] font-medium transition-colors"
                >
                  查看 AI 解析
                </button>
              )}
              <button
                onClick={handleSubmit}
                disabled={!answer.trim() || isEvaluating || !question}
                className="px-5 h-9 bg-black dark:bg-white text-white dark:text-black rounded-[10px] font-ui font-medium text-[13px] flex items-center justify-center gap-2 hover:bg-black/90 dark:hover:bg-white/90 hover:shadow-md active:scale-[0.98] disabled:opacity-70 transition-all duration-200"
              >
                {isEvaluating ? (
                  <div className="w-4 h-4 border-2 border-white/30 dark:border-black/30 border-t-white dark:border-t-black rounded-full animate-spin" />
                ) : evaluation ? (
                  '重新提交'
                ) : (
                  '提交批改'
                )}
              </button>
            </div>
          </motion.div>
        </div>

        {isFeedbackOpen && evaluation && (
          <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 backdrop-blur-sm px-4 py-6">
            <motion.div
              initial={{ opacity: 0, scale: 0.96, y: 12 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
              className="w-full max-w-4xl max-h-[calc(100vh-3rem)] overflow-hidden rounded-[20px] border border-white/10 bg-white/95 dark:bg-[#0f1115]/95 shadow-2xl"
            >
              <div className="flex items-center justify-between gap-4 border-b border-black/5 dark:border-white/10 px-5 py-4">
                <div>
                  <div className="flex items-center gap-2">
                    <CheckCircle2 className="w-5 h-5 text-[#5ae14c]" />
                    <h3 className="font-display font-bold text-[20px] text-black dark:text-white">AI 解析</h3>
                  </div>
                  <p className="mt-1 text-[13px] text-gray-text dark:text-white/55">{evaluation.correct ? '解答通过' : '继续加油'} · 得分 {evaluation.score}/100</p>
                </div>
                <button
                  type="button"
                  onClick={closeFeedback}
                  className="rounded-full p-2 text-gray-text hover:bg-black/5 dark:text-white/60 dark:hover:bg-white/10 transition-colors"
                >
                  <X className="w-5 h-5" />
                </button>
              </div>

              <div className="max-h-[calc(100vh-10rem)] overflow-y-auto px-5 py-4">
                <div className="rounded-[16px] bg-black/[0.03] dark:bg-white/[0.04] px-4 py-3 text-[14px] text-gray-text dark:text-white/65 flex flex-wrap items-center justify-between gap-2">
                  <span>{evaluation.summary}</span>
                  {evaluation.runId && (
                    <Link
                      to={`/agent/studio?runId=${encodeURIComponent(evaluation.runId)}`}
                      className="text-[12px] font-ui text-indigo-600 dark:text-indigo-300 hover:underline shrink-0"
                    >
                      查看 GradingGraph 追踪 →
                    </Link>
                  )}
                </div>

                {evaluation.sandboxResult && evaluation.sandboxResult.executed && (
                  <div className="mt-3 rounded-[14px] bg-[#111318] text-white/90 p-3.5 font-mono text-[12px] space-y-2">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="inline-flex items-center gap-1.5 text-[12px] font-ui">
                        {evaluation.sandboxResult.success ? (
                          <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                        ) : (
                          <AlertTriangle className="w-4 h-4 text-amber-400" />
                        )}
                        沙箱实测：{evaluation.sandboxResult.summary}
                      </span>
                      <span className="text-[11px] text-white/55">
                        {evaluation.sandboxResult.executionMode} · {evaluation.sandboxResult.latencyMs}ms · exit={evaluation.sandboxResult.exitCode}
                      </span>
                    </div>
                    {evaluation.sandboxResult.stdout && (
                      <pre className="m-0 whitespace-pre-wrap break-words rounded bg-white/[0.06] p-2 text-emerald-200">
                        {evaluation.sandboxResult.stdout}
                      </pre>
                    )}
                    {evaluation.sandboxResult.stderr && (
                      <pre className="m-0 whitespace-pre-wrap break-words rounded bg-rose-500/15 p-2 text-rose-200">
                        {evaluation.sandboxResult.stderr}
                      </pre>
                    )}
                  </div>
                )}

                <div className="mt-4 prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/72 prose-headings:font-display prose-headings:text-black dark:prose-headings:text-white prose-p:leading-relaxed prose-li:my-1 prose-ol:my-3 prose-ul:my-3 prose-pre:bg-[#1e1e1e] prose-pre:text-white prose-pre:rounded-[12px] prose-pre:p-4 prose-pre:overflow-x-auto prose-blockquote:border-l-4 prose-blockquote:border-[#5ae14c] prose-blockquote:pl-4 prose-blockquote:italic prose-table:block prose-table:overflow-x-auto prose-th:border prose-th:border-black/10 dark:prose-th:border-white/10 prose-td:border prose-td:border-black/10 dark:prose-td:border-white/10 prose-td:px-3 prose-td:py-2 prose-th:px-3 prose-th:py-2">
                  <ReactMarkdown>{evaluation.feedbackMarkdown}</ReactMarkdown>
                </div>

                {evaluation.referenceAnswerMarkdown && (
                  <div className="mt-4 rounded-[16px] border border-black/5 dark:border-white/10 bg-white dark:bg-white/[0.03] p-4">
                    <div className="mb-2 font-ui text-[13px] text-black dark:text-white">参考答案</div>
                    <div className="prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/72 prose-pre:bg-[#1e1e1e] prose-pre:text-white prose-pre:rounded-[12px] prose-pre:p-4 prose-pre:overflow-x-auto">
                      <ReactMarkdown>{evaluation.referenceAnswerMarkdown}</ReactMarkdown>
                    </div>
                  </div>
                )}
              </div>

              <div className="flex flex-wrap justify-end gap-2 border-t border-black/5 dark:border-white/10 px-5 py-4">
                <button
                  type="button"
                  onClick={handleAddToErrorBook}
                  disabled={evaluation.addedToErrorBook || isAddingToErrorBook}
                  className="px-4 h-9 rounded-[10px] bg-black/5 dark:bg-white/10 text-black dark:text-white text-[13px] font-ui font-medium transition-colors hover:bg-black/10 dark:hover:bg-white/15 disabled:opacity-60"
                >
                  {evaluation.addedToErrorBook ? '已加入错题本' : isAddingToErrorBook ? '加入中...' : '加入错题本'}
                </button>
                <button
                  type="button"
                  onClick={() => void loadQuestion()}
                  className="px-4 h-9 rounded-[10px] bg-[#5ae14c]/10 text-[#2b8a20] text-[13px] font-ui font-medium transition-colors hover:bg-[#5ae14c]/20"
                >
                  下一题
                </button>
                <button
                  type="button"
                  onClick={() => {
                    closeFeedback();
                    setEvaluation(null);
                  }}
                  className="px-4 h-9 rounded-[10px] bg-black dark:bg-white text-white dark:text-black text-[13px] font-ui font-medium transition-colors hover:opacity-90"
                >
                  继续作答
                </button>
              </div>
            </motion.div>
          </div>
        )}
      </div>
    </div>
  );
}
