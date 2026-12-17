const API_PREFIX = ((import.meta as ImportMeta & { env?: { VITE_API_BASE_URL?: string } }).env?.VITE_API_BASE_URL || '/api').replace(/\/$/, '');
const ACCESS_TOKEN_KEY = 'java-study-access-token';
const CLIENT_ID_KEY = 'java-study-client-id';

export const AUTH_CHANGE_EVENT = 'java-study-auth-change';

export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

export class ApiError extends Error {
  status: number;

  constructor(message: string, status = 500) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

export interface UserProfile {
  id: number;
  nickname: string;
  email: string;
  avatarUrl?: string;
  registeredAt: string;
  learningStatus?: string;
  membershipName?: string;
  membershipLevel?: string;
  bio?: string;
}

export interface AuthSessionResponse {
  accessToken: string;
  refreshToken?: string;
  expiresIn?: number;
  user: UserProfile;
}

export interface DashboardStat {
  code: string;
  label: string;
  value: string;
  trend?: string;
  iconKey: 'clock' | 'book' | 'target' | 'flame' | string;
}

export interface DashboardModule {
  code: string;
  title: string;
  description: string;
  path: string;
  iconKey: 'calendar' | 'library' | 'exercise' | 'errorbook' | string;
}

export interface DashboardRecentActivity {
  id: number;
  title: string;
  relativeTime: string;
  targetPath: string;
}

export interface DashboardData {
  stats: DashboardStat[];
  modules: DashboardModule[];
  recentActivities: DashboardRecentActivity[];
}

export interface StudyPlanTask {
  id: number;
  taskNo: number;
  content: string;
  completed: boolean;
  completedAt?: string | null;
}

export interface StudyPlanPhase {
  id: number;
  phaseNo: number;
  weekLabel: string;
  title: string;
  description?: string;
  current: boolean;
  completed: boolean;
  tasks: StudyPlanTask[];
}

export interface StudyPlan {
  id: number;
  title: string;
  summary?: string;
  estimatedWeeks: number;
  dailyHoursLabel: string;
  baseLevel: string;
  goal: string;
  generatedAt: string;
  status: string;
  currentPhaseNo: number;
  runId?: string | null;
  phases: StudyPlanPhase[];
}

export interface StudyPlanSummary {
  id: number;
  title: string;
  summary?: string;
  estimatedWeeks: number;
  dailyHoursLabel: string;
  status: string;
  generatedAt: string;
}

export interface StudyPlanGenerateRequest {
  baseLevel: string;
  goal: string;
  dailyHours: string;
}

export interface KnowledgeCategory {
  id: number;
  code: string;
  name: string;
}

export interface KnowledgeTopicSummary {
  id: number;
  title: string;
  description: string;
}

export interface KnowledgeTopicDetail {
  id: number;
  title: string;
  description: string;
  categoryCode: string;
  categoryName: string;
  breadcrumbLabel?: string;
  contentMarkdown: string;
  collected: boolean;
  collectionId?: number;
}

export interface SelectOption {
  label: string;
  value: string;
}

export interface ExerciseMeta {
  categories: SelectOption[];
  difficulties: SelectOption[];
}

export interface ExerciseQuestion {
  id: number;
  type: string;
  difficultyLabel: string;
  title: string;
  contentMarkdown: string;
  categoryCode: string;
  difficultyCode: string;
  starterCode?: string;
  language?: string;
  hint?: string;
}

export interface SandboxRunResult {
  executed: boolean;
  executionMode: 'DOCKER' | 'LOCAL_PROCESS' | 'BLOCKED' | 'SKIPPED' | string;
  compiled: boolean;
  success: boolean;
  timedOut: boolean;
  exitCode: number;
  mainClass?: string | null;
  stdout: string;
  stderr: string;
  latencyMs: number;
  summary: string;
}

export interface SandboxStatus {
  enabled: boolean;
  dockerAvailable: boolean;
  imageReady: boolean;
  localFallbackAllowed: boolean;
  dockerImage: string;
  message: string;
}

export interface ExerciseEvaluation {
  submissionId: number;
  runId?: string | null;
  correct: boolean;
  score: number;
  summary: string;
  feedbackMarkdown: string;
  referenceAnswerMarkdown?: string;
  addedToErrorBook?: boolean;
  errorBookItemId?: number;
  sandboxResult?: SandboxRunResult | null;
}

export interface ErrorBookSummary {
  id: number;
  title: string;
  date: string;
  mastered: boolean;
  questionType: string;
}

export interface ErrorBookDetail {
  id: number;
  title: string;
  questionType: string;
  mastered: boolean;
  createdAt: string;
  questionContent: string;
  wrongAnswer: string;
  analysisMarkdown: string;
}

export interface CollectionSummary {
  id: number;
  title: string;
  typeLabel: string;
  language?: string;
  date: string;
  description: string;
}

export interface CollectionDetail {
  id: number;
  title: string;
  typeLabel: string;
  language?: string;
  date: string;
  description: string;
  content: string;
  contentFormat: 'code' | 'markdown' | 'text';
}

export interface CollectionCreateRequest {
  sourceType: 'CHAT_MESSAGE' | 'KNOWLEDGE_TOPIC' | 'EXERCISE_REFERENCE';
  sourceId?: number;
  title?: string;
  description?: string;
  content?: string;
  contentFormat?: 'code' | 'markdown' | 'text';
  language?: string;
}

export interface ChatSkill {
  code: string;
  name: string;
  description?: string;
  promptPrefix?: string;
}

export interface ConversationSummary {
  id: number;
  title: string;
  skillCode: string;
  lastMessagePreview?: string;
  messageCount: number;
  lastActiveAt: string;
  createdAt: string;
}

export interface ConversationMessage {
  id: number;
  role: string;
  content: string;
  status: string;
  skillCode?: string;
  seqNo: number;
  createdAt: string;
}

export interface ConversationDetail {
  id: number;
  title: string;
  skillCode: string;
  messages: ConversationMessage[];
}

export interface ChatStreamPayload {
  conversationId?: number | null;
  clientId?: string;
  message: string;
  skillCode?: string | null;
  studyPlanContext?: string | null;
  errorBookContext?: string | null;
}

export type AgentEventType =
  | 'run_start'
  | 'agent_start'
  | 'tool_call'
  | 'tool_result'
  | 'token'
  | 'agent_end'
  | 'run_end'
  | 'error';

export interface AgentEvent {
  type: AgentEventType;
  runId?: string;
  conversationId?: number;
  agent?: string;
  agentName?: string;
  provider?: string;
  model?: string;
  content?: string;
  latencyMs?: number;
  data?: Record<string, unknown>;
  timestamp?: number;
}

export interface ProviderStatus {
  provider: string;
  displayName: string;
  type: string;
  defaultModel?: string | null;
  active: boolean;
}

export interface RoleRouteSnapshot {
  role: string;
  displayName: string;
  responsibility: string;
  activeProvider?: string | null;
  activeProviderName?: string | null;
  activeModel?: string | null;
  fallbackUsed: boolean;
}

export interface ModelCatalogSnapshot {
  defaultProvider: string;
  providers: ProviderStatus[];
  roles: RoleRouteSnapshot[];
}

export interface AgentRunSummary {
  runId: string;
  conversationId?: number | null;
  workflow: string;
  status: string;
  inputSummary?: string | null;
  outputSummary?: string | null;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  latencyMs: number;
  errorMessage?: string | null;
  createdAt?: string | null;
  finishedAt?: string | null;
}

export interface AgentStepRecord {
  id: number;
  seqNo: number;
  agent: string;
  agentName?: string | null;
  stepType: string;
  provider?: string | null;
  model?: string | null;
  fallbackUsed?: boolean;
  status: string;
  inputSummary?: string | null;
  outputSummary?: string | null;
  detailJson?: string | null;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  latencyMs: number;
  createdAt?: string | null;
}

export interface AgentRunDetail {
  run: AgentRunSummary;
  steps: AgentStepRecord[];
}

export interface KnowledgeMasteryItem {
  pointId: number;
  code: string;
  name: string;
  categoryCode: string;
  description?: string | null;
  masteryPercent: number;
  masteryScore: number;
  evidenceCount: number;
  correctCount: number;
  wrongCount: number;
  lastEvidenceSummary?: string | null;
  lastPracticedAt?: string | null;
  nextReviewAt?: string | null;
  dueForReview: boolean;
}

export interface ReviewRecommendation {
  code: string;
  name: string;
  masteryPercent: number;
  reason: string;
  suggestedAction: string;
}

export interface LearnerProfile {
  overallMasteryPercent: number;
  totalPoints: number;
  practicedPoints: number;
  masteredPoints: number;
  dueReviewCount: number;
  items: KnowledgeMasteryItem[];
  recommendations: ReviewRecommendation[];
}

export interface RagStatus {
  vectorStoreReady: boolean;
  statusMessage: string;
  indexName: string;
  embeddingModel: string;
  totalTopics: number;
  indexedTopics: number;
  totalChunks: number;
}

export interface RagReindexResult {
  totalTopics: number;
  indexedTopics: number;
  totalChunks: number;
  vectorIndexed: boolean;
  message: string;
}

export interface RetrievedChunk {
  topicId?: number | null;
  title: string;
  difficulty?: string | null;
  content: string;
  score?: number | null;
  source: 'vector' | 'keyword' | string;
}

function isBrowser() {
  return typeof window !== 'undefined';
}

function getStorageItem(key: string) {
  if (!isBrowser()) {
    return null;
  }
  return window.localStorage.getItem(key);
}

function setStorageItem(key: string, value: string) {
  if (!isBrowser()) {
    return;
  }
  window.localStorage.setItem(key, value);
}

function removeStorageItem(key: string) {
  if (!isBrowser()) {
    return;
  }
  window.localStorage.removeItem(key);
}

function createFallbackClientId() {
  return `client-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function getClientId() {
  const existing = getStorageItem(CLIENT_ID_KEY);
  if (existing) {
    return existing;
  }

  const created = typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
    ? crypto.randomUUID()
    : createFallbackClientId();

  setStorageItem(CLIENT_ID_KEY, created);
  return created;
}

export function getAccessToken() {
  return getStorageItem(ACCESS_TOKEN_KEY);
}

export function setAccessToken(token: string) {
  setStorageItem(ACCESS_TOKEN_KEY, token);
  dispatchAuthChange();
}

export function clearAccessToken() {
  removeStorageItem(ACCESS_TOKEN_KEY);
  dispatchAuthChange();
}

export function isAuthenticated() {
  return Boolean(getAccessToken());
}

export function dispatchAuthChange() {
  if (!isBrowser()) {
    return;
  }
  window.dispatchEvent(new Event(AUTH_CHANGE_EVENT));
}

function buildUrl(path: string, query?: Record<string, string | number | boolean | null | undefined>) {
  const searchParams = new URLSearchParams();

  Object.entries(query ?? {}).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') {
      return;
    }
    searchParams.set(key, String(value));
  });

  const queryString = searchParams.toString();
  return `${API_PREFIX}${path}${queryString ? `?${queryString}` : ''}`;
}

function buildHeaders(headers?: HeadersInit, useJsonContentType = true) {
  const result = new Headers(headers);

  if (useJsonContentType && !result.has('Content-Type')) {
    result.set('Content-Type', 'application/json');
  }

  const accessToken = getAccessToken();
  if (accessToken && !result.has('Authorization')) {
    result.set('Authorization', `Bearer ${accessToken}`);
  }

  return result;
}

async function parseResponseBody(response: Response) {
  const text = await response.text();
  if (!text) {
    return undefined;
  }

  try {
    return JSON.parse(text) as unknown;
  } catch {
    return text;
  }
}

async function request<T>(
  path: string,
  init: RequestInit = {},
  query?: Record<string, string | number | boolean | null | undefined>,
): Promise<T> {
  const useJsonContentType = !(init.body instanceof FormData);
  const response = await fetch(buildUrl(path, query), {
    ...init,
    headers: buildHeaders(init.headers, useJsonContentType),
  });

  const parsedBody = await parseResponseBody(response);

  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      clearAccessToken();
    }

    if (parsedBody && typeof parsedBody === 'object' && 'message' in parsedBody) {
      throw new ApiError(String((parsedBody as { message?: unknown }).message ?? '请求失败'), response.status);
    }

    if (typeof parsedBody === 'string' && parsedBody.trim()) {
      throw new ApiError(parsedBody, response.status);
    }

    throw new ApiError(response.statusText || '请求失败', response.status);
  }

  if (parsedBody && typeof parsedBody === 'object' && 'success' in parsedBody) {
    const apiResponse = parsedBody as ApiResponse<T>;
    if (!apiResponse.success) {
      throw new ApiError(apiResponse.message || '请求失败', response.status);
    }
    return apiResponse.data;
  }

  return parsedBody as T;
}

export function isAuthError(error: unknown) {
  return error instanceof ApiError && (error.status === 401 || error.status === 403);
}

export function getErrorMessage(error: unknown, fallback = '请求失败') {
  if (error instanceof ApiError) {
    return error.message;
  }

  if (error instanceof Error) {
    return error.message;
  }

  return fallback;
}

export async function login(payload: { email: string; password: string }) {
  return request<AuthSessionResponse>('/v1/auth/login', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function register(payload: { nickname: string; email: string; password: string }) {
  return request<AuthSessionResponse>('/v1/auth/register', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function logout() {
  try {
    await request<void>('/v1/auth/logout', {
      method: 'POST',
    });
  } finally {
    clearAccessToken();
  }
}

export async function getCurrentUser() {
  return request<UserProfile>('/v1/auth/me');
}

export async function getStudyDashboard() {
  return request<DashboardData>('/v1/study/dashboard');
}

export async function listStudyPlans() {
  return request<StudyPlanSummary[]>('/v1/study/plans');
}

export async function getCurrentPlan() {
  return request<StudyPlan | null>('/v1/study/plans/current');
}

export async function getStudyPlanDetail(planId: number) {
  return request<StudyPlan>(`/v1/study/plans/${planId}`);
}

export async function deleteStudyPlan(planId: number) {
  return request<void>(`/v1/study/plans/${planId}`, {
    method: 'DELETE',
  });
}

export async function generateStudyPlan(payload: StudyPlanGenerateRequest) {
  return request<StudyPlan>('/v1/study/plans/generate', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function updateStudyPlanPhase(planId: number, payload: { currentPhaseNo: number }) {
  return request<StudyPlan>(`/v1/study/plans/${planId}/phase`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
}

export async function updateStudyPlanTaskStatus(planId: number, taskId: number, payload: { completed: boolean }) {
  return request<StudyPlan>(`/v1/study/plans/${planId}/tasks/${taskId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
}

export async function listKnowledgeCategories() {
  return request<KnowledgeCategory[]>('/v1/knowledge/categories');
}

export async function listKnowledgeTopics(categoryCode?: string) {
  return request<KnowledgeTopicSummary[]>('/v1/knowledge/topics', {}, { categoryCode });
}

export async function getKnowledgeTopicDetail(topicId: number) {
  return request<KnowledgeTopicDetail>(`/v1/knowledge/topics/${topicId}`);
}

export async function getExerciseMeta() {
  return request<ExerciseMeta>('/v1/exercises/meta');
}

export async function getNextExercise(filters: { categoryCode?: string; difficultyCode?: string }) {
  return request<ExerciseQuestion | null>('/v1/exercises/next', {}, filters);
}

export async function submitExercise(exerciseId: number, payload: { answer: string }) {
  return request<ExerciseEvaluation>(`/v1/exercises/${exerciseId}/submissions`, {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function createErrorBookItem(payload: { exerciseId: number; submissionId: number }) {
  return request<{ id: number }>('/v1/error-book/items', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function listErrorBookItems() {
  return request<ErrorBookSummary[]>('/v1/error-book/items');
}

export async function getErrorBookItem(itemId: number) {
  return request<ErrorBookDetail>(`/v1/error-book/items/${itemId}`);
}

export async function updateErrorBookItem(itemId: number, payload: { mastered: boolean }) {
  return request<ErrorBookDetail>(`/v1/error-book/items/${itemId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
}

export async function deleteErrorBookItem(itemId: number) {
  return request<void>(`/v1/error-book/items/${itemId}`, {
    method: 'DELETE',
  });
}

export async function listCollections() {
  return request<CollectionSummary[]>('/v1/collections');
}

export async function getCollectionDetail(collectionId: number) {
  return request<CollectionDetail>(`/v1/collections/${collectionId}`);
}

export async function createCollection(payload: CollectionCreateRequest) {
  return request<{ id: number } | CollectionDetail>('/v1/collections', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function deleteCollection(collectionId: number) {
  return request<void>(`/v1/collections/${collectionId}`, {
    method: 'DELETE',
  });
}

export async function listChatSkills() {
  return request<ChatSkill[]>('/v1/chat/skills');
}

export async function listConversations(clientId = getClientId()) {
  return request<ConversationSummary[]>('/v1/chat/conversations', {}, { clientId });
}

export async function getConversationDetail(conversationId: number, clientId = getClientId()) {
  return request<ConversationDetail>(`/v1/chat/conversations/${conversationId}/messages`, {}, { clientId });
}

export async function deleteConversation(conversationId: number, clientId = getClientId()) {
  return request<void>(`/v1/chat/conversations/${conversationId}`, {
    method: 'DELETE',
  }, { clientId });
}

export async function openChatStream(payload: ChatStreamPayload, signal?: AbortSignal) {
  return postStream('/v1/chat/new', payload, signal);
}

export async function openAgentChatStream(payload: ChatStreamPayload, signal?: AbortSignal) {
  return postStream('/v1/chat/stream', payload, signal);
}

async function postStream(path: string, payload: ChatStreamPayload, signal?: AbortSignal) {
  const message = payload.message.trim();

  if (!message) {
    throw new ApiError('消息内容不能为空', 400);
  }

  const requestPayload = {
    clientId: payload.clientId ?? undefined,
    message,
    conversationId: payload.conversationId ?? undefined,
    skillCode: payload.skillCode ?? undefined,
    studyPlanContext: payload.studyPlanContext ?? undefined,
    errorBookContext: payload.errorBookContext ?? undefined,
  };

  const response = await fetch(buildUrl(path), {
    method: 'POST',
    headers: buildHeaders({
      Accept: 'text/event-stream, text/plain, application/json',
      'Content-Type': 'application/json',
    }),
    body: JSON.stringify(requestPayload),
    signal,
  });

  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      clearAccessToken();
    }

    const parsedBody = await parseResponseBody(response);

    if (parsedBody && typeof parsedBody === 'object' && 'message' in parsedBody) {
      throw new ApiError(String((parsedBody as { message?: unknown }).message ?? '请求失败'), response.status);
    }

    if (typeof parsedBody === 'string' && parsedBody.trim()) {
      throw new ApiError(parsedBody, response.status);
    }

    throw new ApiError(response.statusText || '请求失败', response.status);
  }

  return response;
}

export async function getAgentModels() {
  return request<ModelCatalogSnapshot>('/v1/agent/models');
}

export async function listAgentRuns(params?: { conversationId?: number; workflow?: string; limit?: number }) {
  return request<AgentRunSummary[]>('/v1/agent/runs', {}, {
    conversationId: params?.conversationId,
    workflow: params?.workflow,
    limit: params?.limit ?? 20,
  });
}

export async function getAgentRunDetail(runId: string) {
  return request<AgentRunDetail>(`/v1/agent/runs/${encodeURIComponent(runId)}`);
}

export async function getLearnerProfile() {
  return request<LearnerProfile>('/v1/agent/profile');
}

export async function getRagStatus() {
  return request<RagStatus>('/v1/agent/rag/status');
}

export async function reindexKnowledgeBase() {
  return request<RagReindexResult>('/v1/agent/rag/reindex', {
    method: 'POST',
  });
}

export async function searchKnowledgeRag(query: string, topK = 4) {
  return request<RetrievedChunk[]>('/v1/agent/rag/search', {}, { query, topK });
}

export async function getSandboxStatus() {
  return request<SandboxStatus>('/v1/agent/sandbox/status');
}

export async function runJavaInSandbox(payload: { code: string; stdin?: string }) {
  return request<SandboxRunResult>('/v1/agent/sandbox/run', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}
