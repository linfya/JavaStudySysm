import React, { useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { MessageSquare, Trash2, ArrowRight } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { cn } from '@/lib/utils';
import { useNavigate } from 'react-router-dom';
import {
  deleteConversation,
  getClientId,
  getConversationDetail,
  getErrorMessage,
  listConversations,
  type ConversationDetail,
  type ConversationSummary,
} from '@/lib/api';

function formatDateLabel(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString('zh-CN');
}

export default function History() {
  const navigate = useNavigate();
  const clientId = useMemo(() => getClientId(), []);
  const [items, setItems] = useState<ConversationSummary[]>([]);
  const [activeItem, setActiveItem] = useState<number | null>(null);
  const [detail, setDetail] = useState<ConversationDetail | null>(null);
  const [isListLoading, setIsListLoading] = useState(true);
  const [isDetailLoading, setIsDetailLoading] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [errorMessage, setErrorMessage] = useState('');

  useEffect(() => {
    let cancelled = false;

    const loadConversationsData = async () => {
      setIsListLoading(true);
      setErrorMessage('');

      try {
        const result = await listConversations(clientId);
        if (cancelled) {
          return;
        }
        setItems(result);
        setActiveItem(result[0]?.id ?? null);
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '历史记录加载失败'));
          setItems([]);
          setActiveItem(null);
        }
      } finally {
        if (!cancelled) {
          setIsListLoading(false);
        }
      }
    };

    void loadConversationsData();

    return () => {
      cancelled = true;
    };
  }, [clientId]);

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
        const result = await getConversationDetail(activeItem, clientId);
        if (!cancelled) {
          setDetail(result);
        }
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '历史详情加载失败'));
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
  }, [activeItem, clientId]);

  const handleDelete = async (id: number) => {
    setDeletingId(id);
    setErrorMessage('');

    try {
      await deleteConversation(id, clientId);
      const nextItems = items.filter((item) => item.id !== id);
      setItems(nextItems);
      if (activeItem === id) {
        setActiveItem(nextItems[0]?.id ?? null);
      }
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '删除历史记录失败'));
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <div className="flex-1 flex flex-col px-4 md:px-[120px] py-8 min-h-[calc(100vh-80px)]">
      <div className="w-full max-w-7xl mx-auto flex flex-col md:flex-row gap-6">
        <motion.div
          initial={{ opacity: 0, x: -20 }}
          animate={{ opacity: 1, x: 0 }}
          transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
          className="w-full md:w-[320px] shrink-0 flex flex-col gap-3"
        >
          <div className="flex items-center gap-2 mb-2 px-2">
            <MessageSquare className="w-5 h-5 text-black dark:text-white" />
            <h2 className="font-display font-bold text-[20px] text-black dark:text-white">对话历史</h2>
          </div>

          {isListLoading ? (
            Array.from({ length: 3 }).map((_, index) => (
              <div key={index} className="glass-panel rounded-[12px] p-4 animate-pulse">
                <div className="h-5 w-32 rounded bg-black/5 dark:bg-white/10 mb-2" />
                <div className="h-4 w-full rounded bg-black/5 dark:bg-white/10 mb-2" />
                <div className="h-3 w-20 rounded bg-black/5 dark:bg-white/10" />
              </div>
            ))
          ) : items.length > 0 ? (
            items.map((item) => (
              <div
                key={item.id}
                onClick={() => setActiveItem(item.id)}
                className={cn(
                  'glass-panel rounded-[12px] p-4 cursor-pointer transition-all duration-300 ease-smooth group',
                  activeItem === item.id ? 'border-black/20 dark:border-white/20 shadow-md bg-white/90 dark:bg-black/40' : 'hover:bg-white/90 dark:hover:bg-black/40 hover:shadow-sm',
                )}
              >
                <div className="flex items-center justify-between mb-1 gap-3">
                  <h3 className="font-display font-semibold text-[15px] text-black dark:text-white truncate pr-4">{item.title}</h3>
                  <button
                    type="button"
                    onClick={(event) => {
                      event.stopPropagation();
                      void handleDelete(item.id);
                    }}
                    disabled={deletingId === item.id}
                    className="opacity-0 group-hover:opacity-100 p-1 hover:bg-red-50 dark:hover:bg-red-500/20 rounded-md transition-all shrink-0 disabled:opacity-60"
                  >
                    <Trash2 className="w-3.5 h-3.5 text-gray-text dark:text-white/60 hover:text-red-500" />
                  </button>
                </div>
                <p className="font-sans text-[13px] text-gray-text dark:text-white/60 line-clamp-1 mb-2">{item.lastMessagePreview || '暂无摘要'}</p>
                <span className="font-ui text-[11px] text-gray-text/60 dark:text-white/40">{formatDateLabel(item.lastActiveAt)}</span>
              </div>
            ))
          ) : (
            <div className="glass-panel rounded-[12px] p-4 text-[14px] text-gray-text dark:text-white/45">暂无对话历史</div>
          )}
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
          className="flex-1 glass-panel rounded-[18px] p-6 md:p-8 min-h-[600px] flex flex-col relative"
        >
          {errorMessage && (
            <div className="mb-4 rounded-[12px] border border-red-500/15 bg-red-500/8 px-4 py-3 font-sans text-[14px] text-red-600 dark:text-red-300">
              {errorMessage}
            </div>
          )}

          {isDetailLoading ? (
            <div className="space-y-4 animate-pulse">
              <div className="h-8 w-52 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-[420px] rounded bg-black/5 dark:bg-white/10" />
            </div>
          ) : detail ? (
            <motion.div
              key={detail.id}
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.3 }}
              className="flex flex-col h-full"
            >
              <div className="flex items-center justify-between mb-8 border-b border-black/5 dark:border-white/10 pb-4 gap-4">
                <div className="min-w-0">
                  <h1 className="font-display font-bold text-[24px] text-black dark:text-white truncate">{detail.title}</h1>
                  <p className="font-sans text-[13px] text-gray-text dark:text-white/60 mt-1">
                    {detail.messages.length} 条消息 · {detail.skillCode || '默认模式'}
                  </p>
                </div>
                <button
                  onClick={() => navigate('/chat', { state: { conversationId: detail.id } })}
                  className="flex items-center gap-2 px-4 py-2 bg-black dark:bg-white text-white dark:text-black rounded-[8px] font-ui text-[13px] font-medium hover:bg-black/90 dark:hover:bg-white/90 transition-colors shrink-0"
                >
                  继续对话 <ArrowRight className="w-3.5 h-3.5" />
                </button>
              </div>

              <div className="flex-1 overflow-y-auto flex flex-col gap-6 custom-scrollbar pr-2">
                {detail.messages.map((message) => (
                  <div key={message.id} className={cn('flex w-full', message.role === 'user' ? 'justify-end' : 'justify-start')}>
                    <div
                      className={cn(
                        'max-w-[85%] rounded-[16px] px-5 py-3.5',
                        message.role === 'user'
                          ? 'bg-black/5 dark:bg-white/10 text-black dark:text-white font-sans text-[15px] leading-relaxed'
                          : 'bg-white dark:bg-black/40 text-black dark:text-white shadow-sm border border-black/5 dark:border-white/10',
                      )}
                    >
                      {message.role === 'user' ? (
                        <div className="whitespace-pre-wrap break-words">{message.content}</div>
                      ) : (
                        <div className="prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/60 prose-p:leading-relaxed">
                          <ReactMarkdown>{message.content}</ReactMarkdown>
                        </div>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </motion.div>
          ) : (
            <div className="w-full h-full flex flex-col items-center justify-center text-gray-text dark:text-white/40">
              <MessageSquare className="w-12 h-12 mb-4 opacity-20" />
              <p className="font-sans text-[15px]">选择左侧历史查看对话</p>
            </div>
          )}
        </motion.div>
      </div>
    </div>
  );
}
