import React, { useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { BookOpen, ChevronRight, Bookmark, Code2, Database, RefreshCw, Search, Sparkles } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { cn } from '@/lib/utils';
import {
  createCollection,
  getErrorMessage,
  getKnowledgeTopicDetail,
  getRagStatus,
  listKnowledgeCategories,
  listKnowledgeTopics,
  reindexKnowledgeBase,
  searchKnowledgeRag,
  type KnowledgeCategory,
  type KnowledgeTopicDetail,
  type KnowledgeTopicSummary,
  type RagStatus,
  type RetrievedChunk,
} from '@/lib/api';

export default function KnowledgeBase() {
  const [categories, setCategories] = useState<KnowledgeCategory[]>([]);
  const [topics, setTopics] = useState<KnowledgeTopicSummary[]>([]);
  const [detail, setDetail] = useState<KnowledgeTopicDetail | null>(null);
  const [activeCategory, setActiveCategory] = useState<string>('');
  const [activeItem, setActiveItem] = useState<number | null>(null);
  const [isCategoryLoading, setIsCategoryLoading] = useState(true);
  const [isTopicLoading, setIsTopicLoading] = useState(false);
  const [isDetailLoading, setIsDetailLoading] = useState(false);
  const [isCollecting, setIsCollecting] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const [ragStatus, setRagStatus] = useState<RagStatus | null>(null);
  const [isReindexing, setIsReindexing] = useState(false);
  const [ragMessage, setRagMessage] = useState('');
  const [ragQuery, setRagQuery] = useState('');
  const [isSearchingRag, setIsSearchingRag] = useState(false);
  const [ragResults, setRagResults] = useState<RetrievedChunk[] | null>(null);

  useEffect(() => {
    let cancelled = false;

    const loadCategories = async () => {
      setIsCategoryLoading(true);
      setErrorMessage('');

      try {
        const result = await listKnowledgeCategories();
        if (cancelled) {
          return;
        }
        setCategories(result);
        if (result.length > 0) {
          setActiveCategory(result[0].code);
        }
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '知识点分类加载失败'));
        }
      } finally {
        if (!cancelled) {
          setIsCategoryLoading(false);
        }
      }
    };

    void loadCategories();
    void getRagStatus().then((res) => {
      if (!cancelled) {
        setRagStatus(res);
      }
    }).catch(() => {});

    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (!activeCategory) {
      return;
    }

    let cancelled = false;

    const loadTopics = async () => {
      setIsTopicLoading(true);
      setErrorMessage('');

      try {
        const result = await listKnowledgeTopics(activeCategory);
        if (cancelled) {
          return;
        }
        setTopics(result);
        const nextTopicId = result[0]?.id ?? null;
        setActiveItem(nextTopicId);
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '知识点列表加载失败'));
          setTopics([]);
          setActiveItem(null);
        }
      } finally {
        if (!cancelled) {
          setIsTopicLoading(false);
        }
      }
    };

    void loadTopics();

    return () => {
      cancelled = true;
    };
  }, [activeCategory]);

  useEffect(() => {
    if (activeItem === null) {
      setDetail(null);
      return;
    }

    let cancelled = false;

    const loadDetail = async () => {
      setIsDetailLoading(true);
      setErrorMessage('');

      try {
        const result = await getKnowledgeTopicDetail(activeItem);
        if (!cancelled) {
          setDetail(result);
        }
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '知识点详情加载失败'));
          setDetail(null);
        }
      } finally {
        if (!cancelled) {
          setIsDetailLoading(false);
        }
      }
    };

    void loadDetail();

    return () => {
      cancelled = true;
    };
  }, [activeItem]);

  const activeCategoryName = useMemo(
    () => categories.find((item) => item.code === activeCategory)?.name || '',
    [activeCategory, categories],
  );

  const handleCollect = async () => {
    if (!detail || isCollecting || detail.collected) {
      return;
    }

    setIsCollecting(true);
    setErrorMessage('');

    try {
      await createCollection({
        sourceType: 'KNOWLEDGE_TOPIC',
        sourceId: detail.id,
        title: detail.title,
        description: detail.description,
        content: detail.contentMarkdown,
        contentFormat: 'markdown',
      });
      setDetail((prev) => (prev ? { ...prev, collected: true } : prev));
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '收藏知识点失败'));
    } finally {
      setIsCollecting(false);
    }
  };

  const handleReindexRag = async () => {
    if (isReindexing) {
      return;
    }
    setIsReindexing(true);
    setRagMessage('');
    setErrorMessage('');
    try {
      const result = await reindexKnowledgeBase();
      setRagMessage(`${result.message}（已切片 ${result.indexedTopics}/${result.totalTopics} 篇，共 ${result.totalChunks} 个向量块）`);
      const freshStatus = await getRagStatus();
      setRagStatus(freshStatus);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '向量知识库同步失败'));
    } finally {
      setIsReindexing(false);
    }
  };

  const handleRagSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    const q = ragQuery.trim();
    if (!q || isSearchingRag) {
      return;
    }
    setIsSearchingRag(true);
    setErrorMessage('');
    try {
      const chunks = await searchKnowledgeRag(q, 4);
      setRagResults(chunks);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '语义检索失败'));
    } finally {
      setIsSearchingRag(false);
    }
  };

  const showEmptyTopics = !isTopicLoading && topics.length === 0;

  return (
    <div className="flex-1 flex flex-col px-4 md:px-[120px] py-8 min-h-[calc(100vh-80px)] gap-5">
      {/* Redis Stack RAG 向量索引状态与语义检索栏 */}
      <div className="w-full max-w-7xl mx-auto glass-panel rounded-[16px] p-4 space-y-3">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <span className="inline-flex items-center gap-1.5 rounded-[9px] bg-indigo-500/12 border border-indigo-500/20 px-2.5 py-1 text-[12px] font-ui font-medium text-indigo-700 dark:text-indigo-300">
              <Database className="w-3.5 h-3.5" />
              Redis Stack RAG 知识库
            </span>
            {ragStatus && (
              <>
                <span
                  className={cn(
                    'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-[11px] font-ui',
                    ragStatus.vectorStoreReady
                      ? 'bg-emerald-500/12 text-emerald-700 dark:text-emerald-300'
                      : 'bg-amber-500/12 text-amber-700 dark:text-amber-300',
                  )}
                >
                  <span
                    className={cn(
                      'w-1.5 h-1.5 rounded-full',
                      ragStatus.vectorStoreReady ? 'bg-emerald-500' : 'bg-amber-500',
                    )}
                  />
                  {ragStatus.vectorStoreReady ? `向量引擎就绪 (${ragStatus.embeddingModel})` : '关键词降级模式'}
                </span>
                <span className="text-[12px] font-mono text-gray-text dark:text-white/55">
                  已索引 {ragStatus.indexedTopics}/{ragStatus.totalTopics} 篇 · {ragStatus.totalChunks} 切片
                </span>
              </>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <form onSubmit={(e) => void handleRagSearch(e)} className="flex items-center gap-1.5">
              <div className="relative">
                <Search className="w-3.5 h-3.5 text-gray-text dark:text-white/45 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={ragQuery}
                  onChange={(e) => setRagQuery(e.target.value)}
                  placeholder="语义检索知识点，例如：HashMap 扩容..."
                  className="h-9 w-[220px] sm:w-[270px] rounded-[10px] border border-black/10 dark:border-white/12 bg-white/70 dark:bg-black/30 pl-8 pr-3 text-[13px] text-black dark:text-white placeholder:text-gray-text/55 outline-none focus:border-indigo-500/50"
                />
              </div>
              <button
                type="submit"
                disabled={isSearchingRag || !ragQuery.trim()}
                className="h-9 px-3 rounded-[10px] bg-black dark:bg-white text-white dark:text-black text-[12px] font-ui disabled:opacity-50"
              >
                {isSearchingRag ? '检索中...' : 'RAG 检索'}
              </button>
            </form>

            <button
              type="button"
              onClick={() => void handleReindexRag()}
              disabled={isReindexing}
              className="h-9 px-3 rounded-[10px] border border-black/10 dark:border-white/15 bg-white/60 dark:bg-white/[0.06] hover:bg-white/90 dark:hover:bg-white/12 text-[12px] font-ui text-black dark:text-white inline-flex items-center gap-1.5 disabled:opacity-60"
            >
              <RefreshCw className={cn('w-3.5 h-3.5', isReindexing && 'animate-spin')} />
              {isReindexing ? '向量化同步中...' : '同步向量索引'}
            </button>
          </div>
        </div>

        {ragMessage && (
          <div className="rounded-[10px] bg-emerald-500/10 border border-emerald-500/20 px-3 py-2 text-[12px] text-emerald-700 dark:text-emerald-300">
            {ragMessage}
          </div>
        )}

        {ragResults && (
          <div className="pt-2 border-t border-black/5 dark:border-white/10 space-y-2">
            <div className="flex items-center justify-between text-[12px] font-ui text-gray-text dark:text-white/55">
              <span className="inline-flex items-center gap-1">
                <Sparkles className="w-3.5 h-3.5 text-indigo-500" />
                检索命中 {ragResults.length} 个知识片段
              </span>
              <button
                type="button"
                onClick={() => setRagResults(null)}
                className="hover:text-black dark:hover:text-white"
              >
                收起结果
              </button>
            </div>
            {ragResults.length === 0 ? (
              <div className="text-[12px] text-gray-text dark:text-white/45 py-2">
                未找到匹配片段（请先点击右侧「同步向量索引」或更换关键词）
              </div>
            ) : (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
                {ragResults.map((chunk, idx) => (
                  <button
                    key={`${chunk.topicId ?? 'c'}-${idx}`}
                    type="button"
                    onClick={() => {
                      if (chunk.topicId) {
                        setActiveItem(chunk.topicId);
                      }
                    }}
                    className="text-left rounded-[11px] border border-black/6 dark:border-white/10 bg-white/60 dark:bg-white/[0.04] hover:bg-white/90 dark:hover:bg-white/[0.08] p-3 space-y-1 transition-colors"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-ui font-medium text-[13px] text-black dark:text-white truncate">
                        {chunk.title}
                      </span>
                      <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-indigo-500/10 text-indigo-700 dark:text-indigo-300 shrink-0">
                        {chunk.source === 'vector'
                          ? `向量 ${chunk.score ? chunk.score.toFixed(2) : ''}`
                          : '关键词'}
                      </span>
                    </div>
                    <p className="text-[12px] text-gray-text dark:text-white/60 line-clamp-2 leading-relaxed">
                      {chunk.content}
                    </p>
                  </button>
                ))}
              </div>
            )}
          </div>
        )}
      </div>

      <div className="w-full max-w-7xl mx-auto flex flex-col md:flex-row gap-6">
        <motion.div
          initial={{ opacity: 0, x: -20 }}
          animate={{ opacity: 1, x: 0 }}
          transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
          className="w-full md:w-[240px] shrink-0 flex flex-col gap-1 sticky top-[100px] h-fit"
        >
          <h2 className="font-display font-bold text-[20px] text-black dark:text-white mb-4 px-2">知识点库</h2>
          {isCategoryLoading
            ? Array.from({ length: 6 }).map((_, index) => (
                <div key={index} className="h-10 rounded-[10px] bg-black/5 dark:bg-white/10 animate-pulse" />
              ))
            : categories.map((cat) => (
                <button
                  key={cat.code}
                  onClick={() => setActiveCategory(cat.code)}
                  className={cn(
                    'text-left px-4 py-2.5 rounded-[10px] font-ui text-[14px] transition-all duration-200 ease-smooth',
                    activeCategory === cat.code
                      ? 'bg-black dark:bg-white text-white dark:text-black font-medium shadow-md'
                      : 'text-gray-text dark:text-white/60 hover:bg-black/5 dark:hover:bg-white/10 hover:text-black dark:hover:text-white',
                  )}
                >
                  {cat.name}
                </button>
              ))}
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
          className="w-full md:w-[320px] shrink-0 flex flex-col gap-3"
        >
          {isTopicLoading
            ? Array.from({ length: 4 }).map((_, index) => (
                <div key={index} className="glass-panel rounded-[12px] p-4 animate-pulse">
                  <div className="h-5 w-32 rounded bg-black/5 dark:bg-white/10 mb-2" />
                  <div className="h-4 w-full rounded bg-black/5 dark:bg-white/10" />
                </div>
              ))
            : topics.map((item) => (
                <div
                  key={item.id}
                  onClick={() => setActiveItem(item.id)}
                  className={cn(
                    'glass-panel rounded-[12px] p-4 cursor-pointer transition-all duration-300 ease-smooth',
                    activeItem === item.id
                      ? 'border-black/20 dark:border-white/20 shadow-md bg-white/90 dark:bg-black/40'
                      : 'hover:bg-white/90 dark:hover:bg-black/40 hover:shadow-sm',
                  )}
                >
                  <h3 className="font-display font-semibold text-[15px] text-black dark:text-white">{item.title}</h3>
                  <p className="font-sans text-[13px] text-gray-text dark:text-white/60 mt-1 line-clamp-2">{item.description}</p>
                </div>
              ))}
          {showEmptyTopics && (
            <div className="glass-panel rounded-[12px] p-4 text-[14px] text-gray-text dark:text-white/45">
              当前分类暂无知识点
            </div>
          )}
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.5, delay: 0.2, ease: [0.22, 1, 0.36, 1] }}
          className="flex-1 glass-panel rounded-[18px] p-8 min-h-[600px]"
        >
          {errorMessage && (
            <div className="mb-4 rounded-[12px] border border-red-500/15 bg-red-500/8 px-4 py-3 font-sans text-[14px] text-red-600 dark:text-red-300">
              {errorMessage}
            </div>
          )}

          {isDetailLoading ? (
            <div className="space-y-6 animate-pulse">
              <div className="h-6 w-32 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-10 w-72 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-40 rounded bg-black/5 dark:bg-white/10" />
            </div>
          ) : detail ? (
            <motion.div
              key={detail.id}
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.3 }}
              className="flex flex-col h-full"
            >
              <div className="flex items-start justify-between mb-6">
                <div>
                  <div className="flex items-center gap-2 text-[13px] font-ui text-gray-text dark:text-white/60 mb-2">
                    <span>{detail.categoryName || activeCategoryName}</span>
                    <ChevronRight className="w-3 h-3" />
                    <span>{detail.breadcrumbLabel || detail.title}</span>
                  </div>
                  <h1 className="font-display font-bold text-[28px] text-black dark:text-white">{detail.title}</h1>
                  {detail.description && (
                    <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-2">{detail.description}</p>
                  )}
                </div>
                <button
                  type="button"
                  onClick={() => void handleCollect()}
                  disabled={detail.collected || isCollecting}
                  className="p-2 rounded-full hover:bg-black/5 dark:hover:bg-white/10 text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors disabled:opacity-60"
                  title={detail.collected ? '已收藏' : '收藏'}
                >
                  <Bookmark className={cn('w-5 h-5', detail.collected && 'fill-current text-black dark:text-white')} />
                </button>
              </div>

              <div className="prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/60 prose-headings:font-display prose-headings:text-black dark:prose-headings:text-white prose-p:leading-relaxed prose-code:break-all prose-pre:bg-[#1e1e1e] prose-pre:text-white prose-pre:rounded-[12px] prose-pre:p-4">
                <ReactMarkdown
                  components={{
                    code(props) {
                      const { className, children, ...rest } = props;
                      const isBlock = Boolean(className);

                      if (isBlock) {
                        return (
                          <code className={className} {...rest}>
                            {children}
                          </code>
                        );
                      }

                      return (
                        <code className="px-1 py-0.5 rounded bg-black/5 dark:bg-white/10 text-black dark:text-white" {...rest}>
                          {children}
                        </code>
                      );
                    },
                    pre(props) {
                      return (
                        <div className="bg-[#1e1e1e] rounded-[12px] p-4 my-4 overflow-x-auto custom-scrollbar">
                          <div className="flex items-center gap-2 mb-2 text-white/50 text-[12px] font-ui">
                            <Code2 className="w-4 h-4" /> Markdown / Code
                          </div>
                          <pre {...props} className="m-0 bg-transparent p-0" />
                        </div>
                      );
                    },
                  }}
                >
                  {detail.contentMarkdown}
                </ReactMarkdown>
              </div>
            </motion.div>
          ) : (
            <div className="w-full h-full flex flex-col items-center justify-center text-gray-text dark:text-white/40">
              <BookOpen className="w-12 h-12 mb-4 opacity-20" />
              <p className="font-sans text-[15px]">选择左侧知识点查看详情</p>
            </div>
          )}
        </motion.div>
      </div>
    </div>
  );
}
