import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { useLocation, useNavigate } from 'react-router-dom';
import { Plus, MessageSquare, Trash2, ArrowUp, Sparkles, Copy, Bookmark, Square, BookOpenCheck, ChevronDown, Loader2, Lock, X, AlertCircle, Cpu, PanelRightClose, PanelRightOpen } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { cn } from '@/lib/utils';
import AgentCollabPanel from '@/components/AgentCollabPanel';
import {
  applyAgentEvent,
  createInitialRunState,
  formatDuration,
  parseAgentSseStream,
  type AgentRunLiveState,
} from '@/lib/agentStream';
import {
  createCollection,
  deleteConversation,
  getClientId,
  getConversationDetail,
  getErrorBookItem,
  getErrorMessage,
  getStudyPlanDetail,
  isAuthError,
  listChatSkills,
  listConversations,
  listErrorBookItems,
  listStudyPlans,
  openAgentChatStream,
  isAuthenticated,
  type ChatSkill,
  type ConversationDetail,
  type ConversationSummary,
  type ErrorBookDetail,
  type ErrorBookSummary,
  type StudyPlan,
} from '@/lib/api';

interface Message {
  id: string;
  role: 'user' | 'ai';
  content: string;
  collabTrace?: AgentRunLiveState;
}

interface StudyPlanOption {
  key: string;
  planId: number;
  planTitle: string;
  detailLabel: string;
  badgeLabel: string;
  context: string;
}

interface StudyPlanGroup {
  planId: number;
  planTitle: string;
  options: StudyPlanOption[];
}

interface ErrorBookOption {
  id: number;
  title: string;
  detailLabel: string;
  badgeLabel: string;
  mastered: boolean;
  context: string;
}

const JAVA_TUTOR_SKILL_CODE = 'java-tutor';
const AUTO_SKILL_CODE = 'auto';

const FALLBACK_CHAT_SKILLS: ChatSkill[] = [
  { code: 'auto', name: '智能协同' },
  { code: 'java-tutor', name: 'Java 导学' },
  { code: 'code-generate', name: '代码生成' },
  { code: 'code-fix', name: '代码纠错' },
  { code: 'code-optimize', name: '代码优化' },
  { code: 'planner-chat', name: '规划顾问' },
  { code: 'examiner-chat', name: '出题自测' },
];

function mapRole(role: string): 'user' | 'ai' {
  return role === 'assistant' ? 'ai' : 'user';
}

function normalizeSkillName(value?: string) {
  return (value || '').replace(/\s+/g, '').toLowerCase();
}

function findJavaTutorSkillCode(skillList: ChatSkill[]) {
  return skillList.find((item) => item.code === JAVA_TUTOR_SKILL_CODE || normalizeSkillName(item.name) === 'java导学')?.code
    || skillList.find((item) => normalizeSkillName(item.name).includes('java导学'))?.code
    || JAVA_TUTOR_SKILL_CODE;
}

function buildStudyPlanGroups(plans: StudyPlan[]): StudyPlanGroup[] {
  return plans
    .filter((plan) => plan.status !== 'COMPLETED')
    .map((plan) => {
      const pendingTaskOptions = plan.phases.flatMap((phase) => phase.tasks
        .filter((task) => !task.completed)
        .map((task) => {
          const badgeLabel = phase.weekLabel || `第 ${phase.phaseNo} 阶段`;
          const summaryLabel = plan.summary || plan.goal || '暂无概述';

          return {
            key: `${plan.id}-${phase.id}-${task.id}`,
            planId: plan.id,
            planTitle: plan.title,
            detailLabel: `${phase.title} - ${task.content}`,
            badgeLabel,
            context: [
              '以下是用户当前绑定的学习计划，请结合该计划进行循序渐进的辅导。',
              `大计划：${plan.title}`,
              `计划概述：${summaryLabel}`,
              `学习基础：${plan.baseLevel}`,
              `学习目标：${plan.goal}`,
              `计划阶段：${badgeLabel} / ${phase.title}`,
              `当前计划细则：${task.content}`,
              '回答时请优先围绕这条计划细则拆解知识点、提供示例，并给出下一步学习建议。',
            ].join('\n'),
          };
        }));

      const options = pendingTaskOptions.length > 0
        ? pendingTaskOptions
        : (() => {
          const currentPhase = plan.phases.find((phase) => phase.current) || plan.phases.find((phase) => !phase.completed) || plan.phases[0];
          if (!currentPhase) {
            return [];
          }

          const badgeLabel = currentPhase.weekLabel || `第 ${currentPhase.phaseNo} 阶段`;
          const summaryLabel = plan.summary || plan.goal || '暂无概述';

          return [{
            key: `${plan.id}-${currentPhase.id}-phase`,
            planId: plan.id,
            planTitle: plan.title,
            detailLabel: currentPhase.description
              ? `${currentPhase.title} - ${currentPhase.description}`
              : `${currentPhase.title} - 当前阶段学习内容`,
            badgeLabel,
            context: [
              '以下是用户当前绑定的学习计划，请结合该计划进行循序渐进的辅导。',
              `大计划：${plan.title}`,
              `计划概述：${summaryLabel}`,
              `学习基础：${plan.baseLevel}`,
              `学习目标：${plan.goal}`,
              `计划阶段：${badgeLabel} / ${currentPhase.title}`,
              `当前计划细则：${currentPhase.description || currentPhase.title}`,
              '回答时请优先围绕这条计划细则拆解知识点、提供示例，并给出下一步学习建议。',
            ].join('\n'),
          }];
        })();

      return {
        planId: plan.id,
        planTitle: plan.title,
        options,
      };
    })
    .filter((group) => group.options.length > 0);
}

function buildErrorBookContext(item: ErrorBookDetail) {
  return [
    '以下是用户当前选中的错题本记录，请结合该错题进行针对性讲解、纠错和复盘。',
    `错题标题：${item.title}`,
    `题目类型：${item.questionType}`,
    `掌握状态：${item.mastered ? '已掌握' : '未掌握'}`,
    `题目内容：${item.questionContent || '暂无题目内容'}`,
    `用户错误答案：${item.wrongAnswer || '暂无错误答案'}`,
    `错题解析：${item.analysisMarkdown || '暂无解析'}`,
    '回答时请优先围绕该错题指出薄弱点、解释正确思路，并给出可执行的复习建议。',
  ].join('\n');
}

export default function Chat() {
  const location = useLocation();
  const navigate = useNavigate();
  const clientId = useMemo(() => getClientId(), []);
  const [messages, setMessages] = useState<Message[]>([]);
  const [conversations, setConversations] = useState<ConversationSummary[]>([]);
  const [skills, setSkills] = useState<ChatSkill[]>([]);
  const [activeConversationId, setActiveConversationId] = useState<number | null>(null);
  const [selectedSkillCode, setSelectedSkillCode] = useState<string>('');
  const [inputValue, setInputValue] = useState(location.state?.initialMessage || '');
  const [isFocused, setIsFocused] = useState(false);
  const [isGenerating, setIsGenerating] = useState(false);
  const [pageError, setPageError] = useState('');
  const [loadingConversationId, setLoadingConversationId] = useState<number | null>(null);
  const [savingMessageId, setSavingMessageId] = useState<string | null>(null);
  const [studyPlanGroups, setStudyPlanGroups] = useState<StudyPlanGroup[]>([]);
  const [selectedStudyPlanOption, setSelectedStudyPlanOption] = useState<StudyPlanOption | null>(null);
  const [errorBookOptions, setErrorBookOptions] = useState<ErrorBookOption[]>([]);
  const [selectedErrorBookOption, setSelectedErrorBookOption] = useState<ErrorBookOption | null>(null);
  const [isStudyPlanMenuOpen, setIsStudyPlanMenuOpen] = useState(false);
  const [isErrorBookMenuOpen, setIsErrorBookMenuOpen] = useState(false);
  const [isSkillMenuOpen, setIsSkillMenuOpen] = useState(false);
  const [expandedStudyPlanId, setExpandedStudyPlanId] = useState<number | null>(null);
  const [isLoadingStudyPlans, setIsLoadingStudyPlans] = useState(false);
  const [isLoadingErrorBookItems, setIsLoadingErrorBookItems] = useState(false);
  const [activeCollabRun, setActiveCollabRun] = useState<AgentRunLiveState | null>(null);
  const [isCollabPanelOpen, setIsCollabPanelOpen] = useState(true);
  const messagesEndRef = useRef<HTMLDivElement>(null);
  const planMenuRef = useRef<HTMLDivElement>(null);
  const errorBookMenuRef = useRef<HTMLDivElement>(null);
  const skillMenuRef = useRef<HTMLDivElement>(null);
  const assistantMessageIdRef = useRef<string | null>(null);
  const pendingDeltaRef = useRef('');
  const flushFrameRef = useRef<number | null>(null);
  const conversationRefreshPendingRef = useRef(false);
  const abortControllerRef = useRef<AbortController | null>(null);

  const redirectToLogin = useCallback(() => {
    navigate('/login', { replace: true, state: { from: '/chat' } });
  }, [navigate]);

  const loadConversationsData = useCallback(async () => {
    const result = await listConversations(clientId);
    setConversations(result);
    return result;
  }, [clientId]);

  const loadSkillData = useCallback(async () => {
    try {
      const result = await listChatSkills();
      const availableSkills = result.length > 0 ? result : FALLBACK_CHAT_SKILLS;
      setSkills(availableSkills);
      setSelectedSkillCode((prev) => prev || availableSkills[0]?.code || '');
    } catch (error) {
      if (isAuthError(error)) {
        throw error;
      }
      setSkills(FALLBACK_CHAT_SKILLS);
      setSelectedSkillCode((prev) => prev || FALLBACK_CHAT_SKILLS[0]?.code || '');
    }
  }, []);

  const javaTutorSkillCode = useMemo(
    () => findJavaTutorSkillCode(skills.length > 0 ? skills : FALLBACK_CHAT_SKILLS),
    [skills],
  );

  const loadIncompleteStudyPlanOptions = useCallback(async () => {
    if (!isAuthenticated()) {
      redirectToLogin();
      return;
    }

    setIsLoadingStudyPlans(true);
    setPageError('');

    try {
      const planSummaries = await listStudyPlans();
      const unfinishedPlanSummaries = planSummaries.filter((item) => item.status !== 'COMPLETED');

      if (unfinishedPlanSummaries.length === 0) {
        setStudyPlanGroups([]);
        setExpandedStudyPlanId(null);
        setIsStudyPlanMenuOpen(true);
        return;
      }

      const planDetails = await Promise.all(unfinishedPlanSummaries.map((item) => getStudyPlanDetail(item.id)));
      setStudyPlanGroups(buildStudyPlanGroups(planDetails));
      setExpandedStudyPlanId(null);
      setIsStudyPlanMenuOpen(true);
    } catch (error) {
      if (isAuthError(error)) {
        redirectToLogin();
        return;
      }
      setPageError(getErrorMessage(error, '拉取学习计划失败'));
    } finally {
      setIsLoadingStudyPlans(false);
    }
  }, [redirectToLogin]);

  const loadErrorBookOptions = useCallback(async () => {
    if (!isAuthenticated()) {
      redirectToLogin();
      return;
    }

    setIsLoadingErrorBookItems(true);
    setPageError('');

    try {
      const summaries = await listErrorBookItems();
      const details = await Promise.all(summaries.map((item: ErrorBookSummary) => getErrorBookItem(item.id)));
      setErrorBookOptions(details.map((item) => ({
        id: item.id,
        title: item.title,
        detailLabel: item.questionContent || item.wrongAnswer || '暂无题目内容',
        badgeLabel: item.mastered ? '已掌握' : '待复盘',
        mastered: item.mastered,
        context: buildErrorBookContext(item),
      })));
      setIsErrorBookMenuOpen(true);
    } catch (error) {
      if (isAuthError(error)) {
        redirectToLogin();
        return;
      }
      setPageError(getErrorMessage(error, '拉取错题本失败'));
    } finally {
      setIsLoadingErrorBookItems(false);
    }
  }, [redirectToLogin]);

  useEffect(() => {
    const tasks: Array<Promise<unknown>> = [loadSkillData()];

    if (isAuthenticated()) {
      tasks.unshift(loadConversationsData());
    } else {
      setConversations([]);
    }

    void Promise.allSettled(tasks).then((results) => {
      const rejected = results.find((item) => item.status === 'rejected') as PromiseRejectedResult | undefined;
      if (!rejected) {
        return;
      }

      if (isAuthError(rejected.reason) && isAuthenticated()) {
        redirectToLogin();
        return;
      }

      setPageError(getErrorMessage(rejected.reason, '初始化聊天数据失败'));
    });
  }, [loadConversationsData, loadSkillData, redirectToLogin]);

  useEffect(() => {
    if (location.state?.initialMessage && messages.length === 0) {
      void handleSend(location.state.initialMessage);
    }
  }, [location.state, messages.length]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: messages.length <= 2 ? 'smooth' : 'auto' });
  }, [messages]);

  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (planMenuRef.current && !planMenuRef.current.contains(event.target as Node)) {
        setIsStudyPlanMenuOpen(false);
        setExpandedStudyPlanId(null);
      }

      if (errorBookMenuRef.current && !errorBookMenuRef.current.contains(event.target as Node)) {
        setIsErrorBookMenuOpen(false);
      }

      if (skillMenuRef.current && !skillMenuRef.current.contains(event.target as Node)) {
        setIsSkillMenuOpen(false);
      }
    };

    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  useEffect(() => {
    if (!selectedStudyPlanOption) {
      return;
    }
    setSelectedSkillCode((prev) => (prev === AUTO_SKILL_CODE ? AUTO_SKILL_CODE : javaTutorSkillCode));
  }, [javaTutorSkillCode, selectedStudyPlanOption]);

  const flushPendingDelta = useCallback(() => {
    flushFrameRef.current = null;
    const delta = pendingDeltaRef.current;
    const targetMessageId = assistantMessageIdRef.current;

    if (!delta || !targetMessageId) {
      return;
    }

    pendingDeltaRef.current = '';
    setMessages((prev) =>
      prev.map((msg) =>
        msg.id === targetMessageId
          ? { ...msg, content: `${msg.content}${delta}` }
          : msg,
      ),
    );
  }, []);

  const scheduleDeltaFlush = useCallback(() => {
    if (flushFrameRef.current !== null) {
      return;
    }

    flushFrameRef.current = window.requestAnimationFrame(flushPendingDelta);
  }, [flushPendingDelta]);

  const refreshConversations = useCallback(async () => {
    if (conversationRefreshPendingRef.current) {
      return null;
    }

    conversationRefreshPendingRef.current = true;
    try {
      return await loadConversationsData();
    } finally {
      conversationRefreshPendingRef.current = false;
    }
  }, [loadConversationsData]);

  useEffect(() => {
    return () => {
      if (flushFrameRef.current !== null) {
        window.cancelAnimationFrame(flushFrameRef.current);
      }
    };
  }, []);

  const loadConversation = useCallback(async (conversationId: number) => {
    setLoadingConversationId(conversationId);
    setPageError('');

    try {
      const result: ConversationDetail = await getConversationDetail(conversationId, clientId);
      setActiveConversationId(result.id);
      setSelectedStudyPlanOption(null);
      setSelectedErrorBookOption(null);
      setIsStudyPlanMenuOpen(false);
      setIsErrorBookMenuOpen(false);
      setIsSkillMenuOpen(false);
      setExpandedStudyPlanId(null);
      setSelectedSkillCode(result.skillCode || '');
      setMessages(
        result.messages.map((item) => ({
          id: String(item.id),
          role: mapRole(item.role),
          content: item.content,
        })),
      );
    } catch (error) {
      if (isAuthError(error)) {
        redirectToLogin();
        return;
      }
      setPageError(getErrorMessage(error, '加载历史会话失败'));
    } finally {
      setLoadingConversationId(null);
    }
  }, [clientId]);

  const handleDeleteConversation = useCallback(async (conversationId: number) => {
    try {
      await deleteConversation(conversationId, clientId);
      if (activeConversationId === conversationId) {
        setActiveConversationId(null);
        setMessages([]);
      }
      await loadConversationsData();
    } catch (error) {
      if (isAuthError(error)) {
        redirectToLogin();
        return;
      }
      setPageError(getErrorMessage(error, '删除会话失败'));
    }
  }, [activeConversationId, clientId, loadConversationsData, redirectToLogin]);

  const resetConversation = () => {
    setActiveConversationId(null);
    setMessages([]);
    setPageError('');
    setSelectedStudyPlanOption(null);
    setSelectedErrorBookOption(null);
    setIsStudyPlanMenuOpen(false);
    setIsErrorBookMenuOpen(false);
    setIsSkillMenuOpen(false);
    setExpandedStudyPlanId(null);
  };

  const handleCollectMessage = useCallback(async (messageId: string, content: string) => {
    if (!content.trim()) {
      return;
    }

    setSavingMessageId(messageId);
    setPageError('');

    try {
      await createCollection({
        sourceType: 'CHAT_MESSAGE',
        sourceId: Number(messageId) || undefined,
        title: content.slice(0, 20) || 'AI 回复收藏',
        description: '来自 AI 对话页的收藏内容',
        content,
        contentFormat: 'markdown',
      });
    } catch (error) {
      if (isAuthError(error)) {
        redirectToLogin();
        return;
      }
      setPageError(getErrorMessage(error, '收藏失败'));
    } finally {
      setSavingMessageId(null);
    }
  }, []);

  const handleAbortGeneration = useCallback(() => {
    abortControllerRef.current?.abort();
  }, []);

  const handleStudyPlanTrigger = useCallback(() => {
    if (selectedStudyPlanOption) {
      return;
    }

    if (isStudyPlanMenuOpen) {
      setIsStudyPlanMenuOpen(false);
      setExpandedStudyPlanId(null);
      return;
    }

    setIsErrorBookMenuOpen(false);
    void loadIncompleteStudyPlanOptions();
  }, [isStudyPlanMenuOpen, loadIncompleteStudyPlanOptions, selectedStudyPlanOption]);

  const handleToggleStudyPlanGroup = useCallback((planId: number) => {
    setExpandedStudyPlanId((prev) => (prev === planId ? null : planId));
  }, []);

  const handleStudyPlanSelect = useCallback((option: StudyPlanOption) => {
    setSelectedStudyPlanOption(option);
    setSelectedSkillCode((prev) => (prev === AUTO_SKILL_CODE ? AUTO_SKILL_CODE : javaTutorSkillCode));
    setExpandedStudyPlanId(option.planId);
    setIsStudyPlanMenuOpen(false);
  }, [javaTutorSkillCode]);

  const handleClearStudyPlan = useCallback(() => {
    setSelectedStudyPlanOption(null);
    setIsStudyPlanMenuOpen(false);
    setExpandedStudyPlanId(null);
  }, []);

  const handleErrorBookTrigger = useCallback(() => {
    if (selectedErrorBookOption) {
      return;
    }

    if (isErrorBookMenuOpen) {
      setIsErrorBookMenuOpen(false);
      return;
    }

    setIsStudyPlanMenuOpen(false);
    setExpandedStudyPlanId(null);
    void loadErrorBookOptions();
  }, [isErrorBookMenuOpen, loadErrorBookOptions, selectedErrorBookOption]);

  const handleErrorBookSelect = useCallback((option: ErrorBookOption) => {
    setSelectedErrorBookOption(option);
    setSelectedSkillCode((prev) => (prev === AUTO_SKILL_CODE ? AUTO_SKILL_CODE : javaTutorSkillCode));
    setIsErrorBookMenuOpen(false);
  }, [javaTutorSkillCode]);

  const handleClearErrorBook = useCallback(() => {
    setSelectedErrorBookOption(null);
    setIsErrorBookMenuOpen(false);
  }, []);

  const handleSkillMenuToggle = useCallback(() => {
    setIsStudyPlanMenuOpen(false);
    setIsErrorBookMenuOpen(false);
    setExpandedStudyPlanId(null);
    setIsSkillMenuOpen((prev) => !prev);
  }, []);

  const handleSkillSelect = useCallback((skillCode: string) => {
    setSelectedSkillCode(skillCode);
    setIsSkillMenuOpen(false);
  }, []);

  const handleSend = async (text: string) => {
    const normalizedText = text.trim();
    const shouldPersistConversation = isAuthenticated();

    if (!normalizedText || isGenerating) {
      return;
    }

    const userId = `user-${Date.now()}`;
    const assistantId = `assistant-${Date.now() + 1}`;
    const abortController = new AbortController();

    abortControllerRef.current = abortController;
    assistantMessageIdRef.current = assistantId;
    pendingDeltaRef.current = '';
    setPageError('');

    if (flushFrameRef.current !== null) {
      window.cancelAnimationFrame(flushFrameRef.current);
      flushFrameRef.current = null;
    }

    const initialRun = createInitialRunState();
    let liveRunState: AgentRunLiveState = initialRun;
    setActiveCollabRun(initialRun);

    setMessages((prev) => [
      ...prev,
      { id: userId, role: 'user', content: normalizedText },
      { id: assistantId, role: 'ai', content: '', collabTrace: initialRun },
    ]);
    setInputValue('');
    setIsGenerating(true);

    try {
      const response = await openAgentChatStream({
        clientId,
        conversationId: shouldPersistConversation ? activeConversationId : null,
        message: normalizedText,
        skillCode: selectedSkillCode || AUTO_SKILL_CODE,
        studyPlanContext: selectedStudyPlanOption?.context,
        errorBookContext: selectedErrorBookOption?.context,
      }, abortController.signal);

      const appendAssistantDelta = (delta: string) => {
        if (!delta) {
          return;
        }
        pendingDeltaRef.current += delta;

        if (pendingDeltaRef.current.length >= 48 || delta.includes('\n')) {
          flushPendingDelta();
          return;
        }

        scheduleDeltaFlush();
      };

      const flushAssistantContent = (fallbackText = '') => {
        if (flushFrameRef.current !== null) {
          window.cancelAnimationFrame(flushFrameRef.current);
          flushFrameRef.current = null;
        }

        const remainDelta = pendingDeltaRef.current;
        pendingDeltaRef.current = '';

        setMessages((prev) =>
          prev.map((msg) => {
            if (msg.id !== assistantId) {
              return msg;
            }

            const nextContent = `${msg.content}${remainDelta}`;
            return {
              ...msg,
              content: nextContent || fallbackText,
              collabTrace: liveRunState,
            };
          }),
        );
      };

      await parseAgentSseStream(response, (event) => {
        if (event.type === 'token') {
          if (event.content) {
            appendAssistantDelta(event.content);
          }
          return;
        }

        liveRunState = applyAgentEvent(liveRunState, event);
        setActiveCollabRun(liveRunState);

        if (event.type === 'error' && event.content) {
          setPageError(event.content);
          appendAssistantDelta(event.content);
        }

        if (event.type === 'agent_end' || event.type === 'run_end') {
          const traceSnapshot = liveRunState;
          setMessages((prev) =>
            prev.map((msg) => (msg.id === assistantId ? { ...msg, collabTrace: traceSnapshot } : msg)),
          );
        }
      });

      flushAssistantContent();

      if (shouldPersistConversation) {
        const refreshedConversations = await refreshConversations();
        if (!activeConversationId) {
          if (liveRunState.conversationId) {
            setActiveConversationId(liveRunState.conversationId);
          } else if (refreshedConversations && refreshedConversations.length > 0) {
            setActiveConversationId(refreshedConversations[0].id);
          }
        }
      }
    } catch (error) {
      const targetAssistantId = assistantMessageIdRef.current ?? assistantId;
      const isAbortError = error instanceof Error && error.name === 'AbortError';

      if (isAbortError) {
        if (flushFrameRef.current !== null) {
          window.cancelAnimationFrame(flushFrameRef.current);
          flushFrameRef.current = null;
        }

        const remainDelta = pendingDeltaRef.current;
        pendingDeltaRef.current = '';
        setMessages((prev) =>
          prev.map((msg) => {
            if (msg.id !== targetAssistantId && msg.id !== assistantId) {
              return msg;
            }

            const nextContent = `${msg.content}${remainDelta}`;
            return { ...msg, content: nextContent || '已停止生成' };
          }),
        );
        return;
      }

      const message = getErrorMessage(error, '生成失败');
      if (flushFrameRef.current !== null) {
        window.cancelAnimationFrame(flushFrameRef.current);
        flushFrameRef.current = null;
      }
      pendingDeltaRef.current = '';
      setMessages((prev) =>
        prev.map((msg) =>
          msg.id === targetAssistantId || msg.id === assistantId ? { ...msg, content: message } : msg,
        ),
      );

      if (isAuthError(error) && shouldPersistConversation) {
        redirectToLogin();
        return;
      }

      setPageError(message);
    } finally {
      abortControllerRef.current = null;
      assistantMessageIdRef.current = null;
      setIsGenerating(false);
    }
  };

  const currentStreamingMessageId = messages[messages.length - 1]?.id;
  const selectedSkillName = skills.find((item) => item.code === selectedSkillCode)?.name;

  return (
    <div
      className={cn(
        'flex-1 flex min-h-0 h-[calc(100vh-80px)] max-h-[calc(100vh-80px)] pb-6 pt-4 gap-5 transition-all duration-300',
        isCollabPanelOpen ? 'px-4 md:px-6 xl:px-10' : 'px-4 md:px-[120px]',
      )}
    >
      <motion.div
        initial={{ opacity: 0, x: -20 }}
        animate={{ opacity: 1, x: 0 }}
        transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
        className="hidden md:flex w-[268px] xl:w-[288px] min-h-0 glass-panel rounded-[18px] flex-col overflow-hidden shrink-0"
      >
        <div className="p-4 border-b border-black/5 dark:border-white/10 transition-colors duration-500 space-y-3">
          <button
            onClick={resetConversation}
            className="w-full h-10 bg-black/5 dark:bg-white/10 hover:bg-black/10 dark:hover:bg-white/20 text-black dark:text-white rounded-[10px] flex items-center justify-center gap-2 font-ui text-[14px] transition-colors duration-200"
          >
            <Plus className="w-4 h-4" />
            新建对话
          </button>
        </div>
        <div className="flex-1 min-h-0 overflow-y-auto p-3 flex flex-col gap-2 custom-scrollbar">
          {conversations.length === 0 ? (
            <div className="text-center text-[13px] text-gray-text dark:text-white/45 mt-4">暂无历史会话</div>
          ) : (
            conversations.map((item) => (
              <div
                key={item.id}
                className={cn(
                  'group flex items-start gap-3 p-3 rounded-[10px] cursor-pointer transition-all duration-200',
                  item.id === activeConversationId ? 'bg-black/10 dark:bg-white/10' : 'hover:bg-black/5 dark:hover:bg-white/5',
                  loadingConversationId === item.id && 'opacity-70',
                )}
                onClick={() => void loadConversation(item.id)}
              >
                <MessageSquare className="w-4 h-4 text-gray-text dark:text-white/60 mt-0.5 shrink-0 transition-colors duration-500" />
                <div className="flex-1 min-w-0">
                  <div className="font-sans text-[14px] text-black/90 dark:text-white truncate transition-colors duration-500">
                    {item.title}
                  </div>
                  <div className="font-sans text-[12px] text-gray-text dark:text-white/45 mt-1 truncate transition-colors duration-500">
                    {item.lastMessagePreview || '暂无摘要'}
                  </div>
                </div>
                <button
                  onClick={(event) => {
                    event.stopPropagation();
                    void handleDeleteConversation(item.id);
                  }}
                  className="opacity-0 group-hover:opacity-100 p-1 hover:bg-black/10 dark:hover:bg-white/10 rounded-md transition-all"
                >
                  <Trash2 className="w-3.5 h-3.5 text-gray-text dark:text-white/55 hover:text-red-500" />
                </button>
              </div>
            ))
          )}
        </div>
      </motion.div>

      <motion.div
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
        className="flex-1 min-w-0 min-h-0 glass-panel rounded-[18px] flex flex-col overflow-hidden relative"
      >
        <div className="h-14 border-b border-black/5 dark:border-white/10 flex items-center justify-between px-6 bg-white/40 dark:bg-black/25 backdrop-blur-md z-10 transition-colors duration-500">
          <div>
            <h2 className="font-ui font-medium text-[15px] text-black/90 dark:text-white transition-colors duration-500">
              {activeConversationId ? `会话 #${activeConversationId}` : '当前会话'}
            </h2>
            {selectedSkillName && (
              <p className="font-ui text-[11px] text-gray-text dark:text-white/45 mt-0.5">{selectedSkillName}</p>
            )}
          </div>
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setIsCollabPanelOpen((prev) => !prev)}
              className={cn(
                'hidden lg:inline-flex items-center gap-1.5 rounded-[9px] border px-2.5 py-1.5 font-ui text-[12px] transition-all duration-200',
                isCollabPanelOpen
                  ? 'border-black/15 dark:border-white/20 bg-black/[0.06] dark:bg-white/[0.10] text-black dark:text-white'
                  : 'border-black/8 dark:border-white/12 bg-white/40 dark:bg-black/20 text-gray-text dark:text-white/65 hover:text-black dark:hover:text-white',
              )}
              title="切换多 Agent 协作可视化面板"
            >
              {isCollabPanelOpen ? <PanelRightClose className="w-3.5 h-3.5" /> : <PanelRightOpen className="w-3.5 h-3.5" />}
              <span>协作面板</span>
              {isGenerating && <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />}
            </button>
            <button
              onClick={resetConversation}
              className="text-[13px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors"
            >
              清空对话
            </button>
          </div>
        </div>

        <div className="flex-1 min-h-0 overflow-y-auto p-6 flex flex-col gap-6 custom-scrollbar">
          {pageError && (
            <div className="rounded-[14px] border border-red-500/15 bg-red-500/8 px-4 py-3 text-[14px] text-red-600 dark:text-red-300">
              {pageError}
            </div>
          )}

          {messages.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center text-gray-text/60 dark:text-white/40 transition-colors duration-500">
              <Sparkles className="w-8 h-8 mb-4 opacity-50" />
              <p className="font-sans text-[15px]">开始一个新的 Java 学习对话</p>
            </div>
          ) : (
            messages.map((msg) => {
              const isStreamingMessage = msg.role === 'ai' && isGenerating && msg.id === currentStreamingMessageId;

              return (
                <motion.div
                  key={msg.id}
                  initial={{ opacity: 0, y: 10 }}
                  animate={{ opacity: 1, y: 0 }}
                  className={cn('flex w-full', msg.role === 'user' ? 'justify-end' : 'justify-start')}
                >
                  <div
                    className={cn(
                      'min-w-0 max-w-[85%] overflow-hidden rounded-[16px] px-5 py-3.5 transition-colors duration-500',
                      msg.role === 'user'
                        ? 'bg-black/5 dark:bg-white/10 text-black dark:text-white font-sans text-[15px] leading-relaxed'
                        : 'bg-white/80 dark:bg-black/40 backdrop-blur-sm border border-black/5 dark:border-white/10 text-black dark:text-white shadow-sm',
                    )}
                  >
                    {msg.role === 'ai' ? (
                      <>
                        {msg.collabTrace && msg.collabTrace.nodes.length > 0 && (
                          <button
                            type="button"
                            onClick={() => {
                              setActiveCollabRun(msg.collabTrace ?? null);
                              setIsCollabPanelOpen(true);
                            }}
                            className="mb-3 flex flex-wrap items-center gap-1.5 rounded-[10px] border border-black/6 dark:border-white/10 bg-black/[0.03] dark:bg-white/[0.05] px-2.5 py-1.5 text-left text-[11px] font-ui text-black/75 dark:text-white/75 hover:bg-black/[0.06] dark:hover:bg-white/[0.08] transition-colors w-full"
                            title="点击在右侧查看完整协作时间线"
                          >
                            <Cpu className="w-3.5 h-3.5 text-indigo-500 shrink-0" />
                            <span className="truncate">
                              {msg.collabTrace.nodes
                                .filter((n) => n.kind === 'agent')
                                .map((n) => `${n.agentName.replace(' Agent', '')}${n.score !== undefined ? `(${n.score}分)` : ''}`)
                                .join(' → ')}
                            </span>
                            {msg.collabTrace.totalLatencyMs > 0 && (
                              <span className="ml-auto font-mono text-[10px] text-gray-text dark:text-white/45 shrink-0">
                                {formatDuration(msg.collabTrace.totalLatencyMs)}
                                {msg.collabTrace.totalTokens > 0 ? ` · ${msg.collabTrace.totalTokens} tok` : ''}
                              </span>
                            )}
                          </button>
                        )}
                        <div className="prose prose-sm dark:prose-invert max-w-none break-words prose-p:leading-relaxed prose-p:break-words prose-p:[overflow-wrap:anywhere] prose-li:break-words prose-li:[overflow-wrap:anywhere] prose-code:break-all prose-pre:max-w-full prose-pre:overflow-x-auto prose-pre:bg-[#f8f8f8] dark:prose-pre:bg-[#111111] prose-pre:text-black dark:prose-pre:text-white prose-pre:border prose-pre:border-black/5 dark:prose-pre:border-white/10 prose-pre:rounded-[10px] prose-pre:p-4 custom-scrollbar">
                          {isStreamingMessage ? (
                            <div className="whitespace-pre-wrap break-words [overflow-wrap:anywhere] leading-relaxed">
                              {msg.content || (
                                <span className="text-[13px] text-gray-text dark:text-white/50">
                                  多 Agent 正在协同思考与审查中...
                                </span>
                              )}
                              <span className="inline-block w-1.5 h-4 bg-black/40 dark:bg-white/50 ml-1 animate-pulse align-middle" />
                            </div>
                          ) : (
                            <ReactMarkdown>{msg.content}</ReactMarkdown>
                          )}
                        </div>
                      </>
                    ) : (
                      <div className="whitespace-pre-wrap break-words [overflow-wrap:anywhere]">{msg.content}</div>
                    )}

                    {msg.role === 'ai' && !isStreamingMessage && (
                      <div className="flex items-center gap-2 mt-3 pt-3 border-t border-black/5 dark:border-white/10 transition-colors duration-500">
                        <button
                          onClick={() => navigator.clipboard.writeText(msg.content)}
                          className="flex items-center gap-1.5 text-[12px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors"
                        >
                          <Copy className="w-3.5 h-3.5" /> 复制
                        </button>
                        <button
                          onClick={() => void handleCollectMessage(msg.id, msg.content)}
                          disabled={savingMessageId === msg.id}
                          className="flex items-center gap-1.5 text-[12px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors disabled:opacity-60"
                        >
                          <Bookmark className="w-3.5 h-3.5" /> {savingMessageId === msg.id ? '收藏中...' : '收藏'}
                        </button>
                      </div>
                    )}
                  </div>
                </motion.div>
              );
            })
          )}
          <div ref={messagesEndRef} />
        </div>

        <div className="relative p-4 pt-4 bg-gradient-to-t from-white/80 dark:from-black/50 to-transparent transition-colors duration-500">
          <div
            className={cn(
              'w-full max-w-3xl mx-auto glass-panel rounded-[18px] p-3 flex flex-col gap-3 transition-all duration-300 ease-smooth',
              isFocused ? 'shadow-xl border-black/10 dark:border-white/15 bg-white/90 dark:bg-black/60' : 'shadow-md',
            )}
          >
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void handleSend(inputValue);
              }}
              className="rounded-[12px] p-2 flex items-end gap-2"
            >
              <textarea
                value={inputValue}
                onChange={(e) => {
                  setInputValue(e.target.value);
                  e.target.style.height = 'auto';
                  e.target.style.height = `${Math.min(e.target.scrollHeight, 200)}px`;
                }}
                onFocus={() => setIsFocused(true)}
                onBlur={() => setIsFocused(false)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    void handleSend(inputValue);
                    e.currentTarget.style.height = 'auto';
                  }
                }}
                placeholder="输入 Java 问题，或粘贴报错/代码片段..."
                className="flex-1 overflow-y-auto bg-transparent border-none outline-none resize-none min-h-[44px] max-h-[200px] p-2 font-sans text-[15px] text-black dark:text-white placeholder:text-gray-text/50 dark:placeholder:text-white/35 custom-scrollbar transition-colors duration-500"
                rows={1}
              />
              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="submit"
                  disabled={!inputValue.trim() || isGenerating}
                  className="w-9 h-9 rounded-full bg-black dark:bg-white text-white dark:text-black flex items-center justify-center shrink-0 disabled:opacity-50 disabled:cursor-not-allowed hover:bg-black/90 dark:hover:bg-white/90 hover:scale-[0.98] transition-all duration-200"
                >
                  {isGenerating ? (
                    <div className="w-4 h-4 border-2 border-white/30 dark:border-black/30 border-t-white dark:border-t-black rounded-full animate-spin" />
                  ) : (
                    <ArrowUp className="w-5 h-5" />
                  )}
                </button>
                {isGenerating && (
                  <button
                    type="button"
                    onClick={handleAbortGeneration}
                    className="w-9 h-9 rounded-full bg-black dark:bg-white text-white dark:text-black flex items-center justify-center shrink-0 hover:bg-black/90 dark:hover:bg-white/90 hover:scale-[0.98] transition-all duration-200"
                    aria-label="终止生成"
                    title="终止生成"
                  >
                    <Square className="w-3.5 h-3.5 fill-current" />
                  </button>
                )}
              </div>
            </form>

            <div className="flex flex-col gap-3 px-4 pt-1 pb-1">
              <div className="flex items-start justify-between gap-4">
                <div className="flex items-start gap-2 w-full max-w-[160px]">
                  <div className="relative shrink-0" ref={skillMenuRef}>
                    <button
                      type="button"
                      onClick={handleSkillMenuToggle}
                      className="flex h-[46px] w-[46px] items-center justify-center rounded-[12px] border border-black/5 dark:border-white/10 bg-white/45 dark:bg-black/25 text-black/80 dark:text-white/80 shadow-sm transition-all duration-200 hover:bg-white/60 dark:hover:bg-black/40 hover:border-black/10 dark:hover:border-white/15 hover:text-black dark:hover:text-white"
                      aria-label="选择对话模式"
                      title="选择对话模式"
                    >
                      <Plus className={cn('h-4.5 w-4.5 transition-transform duration-200', isSkillMenuOpen && 'rotate-45')} />
                    </button>

                    <AnimatePresence>
                      {isSkillMenuOpen && (
                        <motion.div
                          initial={{ opacity: 0, y: 6, filter: 'blur(6px)' }}
                          animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
                          exit={{ opacity: 0, y: 6, filter: 'blur(6px)' }}
                          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                          className="absolute bottom-[calc(100%+10px)] left-0 z-30 min-w-[180px] glass-panel rounded-[14px] p-2 border border-white/40 dark:border-white/10 shadow-xl"
                        >
                          <div className="flex flex-col gap-1">
                            {skills.map((skill) => {
                              const isLockedSkill =
                                Boolean(selectedStudyPlanOption || selectedErrorBookOption)
                                && skill.code !== javaTutorSkillCode
                                && skill.code !== AUTO_SKILL_CODE;
                              const isActiveSkill = selectedSkillCode === skill.code;
                              return (
                                <button
                                  key={skill.code}
                                  type="button"
                                  disabled={isLockedSkill}
                                  onClick={() => handleSkillSelect(skill.code)}
                                  className={cn(
                                    'flex w-full items-center justify-between gap-3 rounded-[10px] px-3 py-2.5 text-left font-ui text-[13px] transition-all duration-200',
                                    isActiveSkill
                                      ? 'bg-black dark:bg-white text-white dark:text-black'
                                      : 'bg-transparent text-black/80 dark:text-white/80 hover:bg-black/5 dark:hover:bg-white/[0.06] hover:text-black dark:hover:text-white',
                                    isLockedSkill && 'cursor-not-allowed opacity-45 hover:bg-transparent dark:hover:bg-transparent',
                                  )}
                                >
                                  <span className="inline-flex items-center gap-2 whitespace-nowrap">
                                    {isLockedSkill && <Lock className="h-3.5 w-3.5" />}
                                    {skill.name}
                                  </span>
                                  {isActiveSkill && <span className="text-[11px] opacity-70">当前</span>}
                                </button>
                              );
                            })}
                          </div>
                        </motion.div>
                      )}
                    </AnimatePresence>
                  </div>

                  <div className="flex flex-1 min-w-0 items-start gap-2">
                    <div className="relative shrink-0 w-[46px]" ref={planMenuRef}>
                      {selectedStudyPlanOption ? (
                        <motion.button
                          type="button"
                          onClick={handleClearStudyPlan}
                          initial={{ opacity: 0, y: 8 }}
                          animate={{ opacity: 1, y: 0 }}
                          className="flex h-[46px] w-[46px] items-center justify-center rounded-[12px] border border-emerald-500/20 bg-emerald-500/[0.10] dark:bg-emerald-500/[0.12] text-emerald-700 dark:text-emerald-300 shadow-sm transition-all duration-200 hover:bg-emerald-500/[0.14] dark:hover:bg-emerald-500/[0.18]"
                          aria-label="取消当前学习计划"
                          title={`已选择学习计划：${selectedStudyPlanOption.planTitle}，点击取消`}
                        >
                          <BookOpenCheck className="h-4 w-4" />
                        </motion.button>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={handleStudyPlanTrigger}
                            className="flex h-[46px] w-[46px] items-center justify-center rounded-[12px] border border-black/5 dark:border-white/10 bg-white/45 dark:bg-black/25 text-black/80 dark:text-white/80 shadow-sm transition-all duration-200 hover:bg-white/60 dark:hover:bg-black/40 hover:border-black/10 dark:hover:border-white/15 hover:text-black dark:hover:text-white"
                            aria-label="学习计划"
                            title="学习计划"
                          >
                            {isLoadingStudyPlans ? <Loader2 className="h-4 w-4 animate-spin" /> : <BookOpenCheck className={cn('h-4 w-4 transition-transform duration-200', isStudyPlanMenuOpen && 'rotate-180')} />}
                          </button>

                          <AnimatePresence>
                            {isStudyPlanMenuOpen && (
                              <motion.div
                                initial={{ opacity: 0, y: 6, filter: 'blur(6px)' }}
                                animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
                                exit={{ opacity: 0, y: 6, filter: 'blur(6px)' }}
                                transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                                className="absolute left-0 bottom-[calc(100%+10px)] z-30 w-[320px] glass-panel rounded-[14px] p-2 border border-white/40 dark:border-white/10 shadow-xl"
                              >
                                {isLoadingStudyPlans ? (
                                  <div className="flex items-center justify-center px-4 py-8 text-gray-text dark:text-white/55">
                                    <Loader2 className="w-4 h-4 animate-spin" />
                                  </div>
                                ) : studyPlanGroups.length === 0 ? (
                                  <div className="px-4 py-8 text-center text-[13px] text-gray-text dark:text-white/55">
                                    暂无未完成计划
                                  </div>
                                ) : (
                                  <div className="max-h-[320px] overflow-y-auto custom-scrollbar flex flex-col gap-2">
                                    {studyPlanGroups.map((group) => {
                                      const isExpanded = expandedStudyPlanId === group.planId;
                                      return (
                                        <div
                                          key={group.planId}
                                          className="rounded-[12px] border border-black/5 dark:border-white/10 bg-white/20 dark:bg-white/[0.03]"
                                        >
                                          <button
                                            type="button"
                                            onClick={() => handleToggleStudyPlanGroup(group.planId)}
                                            className="flex w-full items-center justify-between gap-3 px-3.5 py-3 text-left transition-colors duration-200 hover:bg-black/5 dark:hover:bg-white/[0.04]"
                                          >
                                            <div className="min-w-0 text-[13px] font-ui text-black/90 dark:text-white truncate transition-colors duration-500">
                                              {group.planTitle}
                                            </div>
                                            <div className="flex items-center gap-2 shrink-0">
                                              <span className="inline-flex min-w-6 items-center justify-center rounded-full bg-black/5 dark:bg-white/10 px-2 py-0.5 text-[11px] text-black/70 dark:text-white/65">
                                                {group.options.length}
                                              </span>
                                              <ChevronDown className={cn('w-4 h-4 text-gray-text dark:text-white/50 transition-transform duration-200', isExpanded && 'rotate-180')} />
                                            </div>
                                          </button>

                                          <AnimatePresence initial={false}>
                                            {isExpanded && (
                                              <motion.div
                                                initial={{ height: 0, opacity: 0 }}
                                                animate={{ height: 'auto', opacity: 1 }}
                                                exit={{ height: 0, opacity: 0 }}
                                                transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                                                className="overflow-hidden"
                                              >
                                                <div className="px-2 pb-2 flex flex-col gap-1.5">
                                                  {group.options.map((option) => (
                                                    <button
                                                      key={option.key}
                                                      type="button"
                                                      onClick={() => handleStudyPlanSelect(option)}
                                                      className="w-full rounded-[10px] border border-transparent bg-black/[0.03] dark:bg-white/[0.03] px-3 py-2.5 text-left transition-all duration-200 hover:border-black/8 hover:bg-black/5 dark:hover:border-white/10 dark:hover:bg-white/[0.06]"
                                                    >
                                                      <div className="text-[12px] text-black/85 dark:text-white/85 break-words transition-colors duration-500">
                                                        {option.detailLabel}
                                                      </div>
                                                      <div className="mt-2 inline-flex items-center rounded-full bg-black/5 dark:bg-white/10 px-2 py-0.5 text-[11px] text-black/65 dark:text-white/65">
                                                        {option.badgeLabel}
                                                      </div>
                                                    </button>
                                                  ))}
                                                </div>
                                              </motion.div>
                                            )}
                                          </AnimatePresence>
                                        </div>
                                      );
                                    })}
                                  </div>
                                )}
                              </motion.div>
                            )}
                          </AnimatePresence>
                        </>
                      )}
                    </div>

                    <div className="relative shrink-0 w-[46px]" ref={errorBookMenuRef}>
                      {selectedErrorBookOption ? (
                        <motion.button
                          type="button"
                          onClick={handleClearErrorBook}
                          initial={{ opacity: 0, y: 8 }}
                          animate={{ opacity: 1, y: 0 }}
                          className="flex h-[46px] w-[46px] items-center justify-center rounded-[12px] border border-amber-500/20 bg-amber-500/[0.10] dark:bg-amber-500/[0.12] text-amber-700 dark:text-amber-300 shadow-sm transition-all duration-200 hover:bg-amber-500/[0.14] dark:hover:bg-amber-500/[0.18]"
                          aria-label="取消当前错题本"
                          title={`已选择错题本：${selectedErrorBookOption.title}，点击取消`}
                        >
                          <AlertCircle className="h-4 w-4" />
                        </motion.button>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={handleErrorBookTrigger}
                            className="flex h-[46px] w-[46px] items-center justify-center rounded-[12px] border border-black/5 dark:border-white/10 bg-white/45 dark:bg-black/25 text-black/80 dark:text-white/80 shadow-sm transition-all duration-200 hover:bg-white/60 dark:hover:bg-black/40 hover:border-black/10 dark:hover:border-white/15 hover:text-black dark:hover:text-white"
                            aria-label="错题本"
                            title="错题本"
                          >
                            {isLoadingErrorBookItems ? <Loader2 className="h-4 w-4 animate-spin" /> : <AlertCircle className={cn('h-4 w-4 transition-transform duration-200', isErrorBookMenuOpen && 'rotate-180')} />}
                          </button>

                          <AnimatePresence>
                            {isErrorBookMenuOpen && (
                              <motion.div
                                initial={{ opacity: 0, y: 6, filter: 'blur(6px)' }}
                                animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
                                exit={{ opacity: 0, y: 6, filter: 'blur(6px)' }}
                                transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                                className="absolute left-0 bottom-[calc(100%+10px)] z-30 w-[320px] glass-panel rounded-[14px] p-2 border border-white/40 dark:border-white/10 shadow-xl"
                              >
                                {isLoadingErrorBookItems ? (
                                  <div className="flex items-center justify-center px-4 py-8 text-gray-text dark:text-white/55">
                                    <Loader2 className="w-4 h-4 animate-spin" />
                                  </div>
                                ) : errorBookOptions.length === 0 ? (
                                  <div className="px-4 py-8 text-center text-[13px] text-gray-text dark:text-white/55">
                                    暂无错题记录
                                  </div>
                                ) : (
                                  <div className="max-h-[320px] overflow-y-auto custom-scrollbar flex flex-col gap-1.5">
                                    {errorBookOptions.map((option) => (
                                      <button
                                        key={option.id}
                                        type="button"
                                        onClick={() => handleErrorBookSelect(option)}
                                        className="w-full rounded-[10px] border border-transparent bg-black/[0.03] dark:bg-white/[0.03] px-3 py-2.5 text-left transition-all duration-200 hover:border-black/8 hover:bg-black/5 dark:hover:border-white/10 dark:hover:bg-white/[0.06]"
                                      >
                                        <div className="text-[12px] font-ui text-black/85 dark:text-white/85 truncate transition-colors duration-500">
                                          {option.title}
                                        </div>
                                        <div className="mt-1.5 text-[12px] text-black/60 dark:text-white/60 break-words line-clamp-2 transition-colors duration-500">
                                          {option.detailLabel}
                                        </div>
                                        <div className="mt-2 inline-flex items-center rounded-full bg-black/5 dark:bg-white/10 px-2 py-0.5 text-[11px] text-black/65 dark:text-white/65">
                                          {option.badgeLabel}
                                        </div>
                                      </button>
                                    ))}
                                  </div>
                                )}
                              </motion.div>
                            )}
                          </AnimatePresence>
                        </>
                      )}
                    </div>
                  </div>
                </div>

                <span className="font-ui text-[12px] text-gray-text/60 dark:text-white/45 shrink-0 transition-colors duration-500 pt-3">
                  {inputValue.length.toLocaleString()}/3,000
                </span>
              </div>
            </div>
          </div>
        </div>
      </motion.div>

      <AnimatePresence>
        {isCollabPanelOpen && (
          <AgentCollabPanel
            activeRun={activeCollabRun}
            conversationId={activeConversationId}
            isGenerating={isGenerating}
            onSelectReplayRun={(replayState) => setActiveCollabRun(replayState)}
          />
        )}
      </AnimatePresence>
    </div>
  );
}
