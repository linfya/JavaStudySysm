import React, { useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import { AlertCircle, CheckCircle2, Trash2, Sparkles } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { cn } from '@/lib/utils';
import { useNavigate } from 'react-router-dom';
import {
  deleteErrorBookItem,
  getErrorBookItem,
  getErrorMessage,
  listErrorBookItems,
  updateErrorBookItem,
  type ErrorBookDetail,
  type ErrorBookSummary,
} from '@/lib/api';

export default function ErrorBook() {
  const [items, setItems] = useState<ErrorBookSummary[]>([]);
  const [activeItem, setActiveItem] = useState<number | null>(null);
  const [detail, setDetail] = useState<ErrorBookDetail | null>(null);
  const [isListLoading, setIsListLoading] = useState(true);
  const [isDetailLoading, setIsDetailLoading] = useState(false);
  const [updatingMastered, setUpdatingMastered] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [errorMessage, setErrorMessage] = useState('');
  const navigate = useNavigate();

  useEffect(() => {
    let cancelled = false;

    const loadItems = async () => {
      setIsListLoading(true);
      setErrorMessage('');

      try {
        const result = await listErrorBookItems();
        if (cancelled) {
          return;
        }
        setItems(result);
        setActiveItem(result[0]?.id ?? null);
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '错题本列表加载失败'));
          setItems([]);
          setActiveItem(null);
        }
      } finally {
        if (!cancelled) {
          setIsListLoading(false);
        }
      }
    };

    void loadItems();

    return () => {
      cancelled = true;
    };
  }, []);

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
        const result = await getErrorBookItem(activeItem);
        if (!cancelled) {
          setDetail(result);
        }
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '错题详情加载失败'));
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

  const handleMarkMastered = async () => {
    if (!detail || updatingMastered) {
      return;
    }

    setUpdatingMastered(true);
    setErrorMessage('');

    try {
      const result = await updateErrorBookItem(detail.id, { mastered: !detail.mastered });
      setDetail(result);
      setItems((prev) =>
        prev.map((item) =>
          item.id === result.id ? { ...item, mastered: result.mastered } : item,
        ),
      );
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '更新掌握状态失败'));
    } finally {
      setUpdatingMastered(false);
    }
  };

  const handleDelete = async (id: number) => {
    setDeletingId(id);
    setErrorMessage('');

    try {
      await deleteErrorBookItem(id);
      const nextItems = items.filter((item) => item.id !== id);
      setItems(nextItems);
      if (activeItem === id) {
        setActiveItem(nextItems[0]?.id ?? null);
      }
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '删除错题失败'));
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
          <div className="flex items-center justify-between mb-2 px-2">
            <div className="flex items-center gap-2">
              <AlertCircle className="w-5 h-5 text-black dark:text-white" />
              <h2 className="font-display font-bold text-[20px] text-black dark:text-white">错题本</h2>
            </div>
            <button
              onClick={() => navigate('/study/exercise')}
              className="text-[13px] font-ui text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors"
            >
              去练习
            </button>
          </div>

          {isListLoading ? (
            Array.from({ length: 3 }).map((_, index) => (
              <div key={index} className="glass-panel rounded-[12px] p-4 animate-pulse">
                <div className="h-4 w-20 rounded bg-black/5 dark:bg-white/10 mb-2" />
                <div className="h-5 w-32 rounded bg-black/5 dark:bg-white/10" />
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
                  item.mastered && 'opacity-60',
                )}
              >
                <div className="flex items-center justify-between mb-2">
                  <span
                    className={cn(
                      'px-1.5 py-0.5 rounded-[4px] font-ui text-[10px]',
                      item.mastered ? 'bg-[#5ae14c]/20 text-[#2b8a20]' : 'bg-red-500/10 text-red-600',
                    )}
                  >
                    {item.mastered ? '已掌握' : '待复习'}
                  </span>
                  <span className="font-ui text-[11px] text-gray-text dark:text-white/60">{item.date}</span>
                </div>
                <h3
                  className={cn(
                    'font-display font-semibold text-[15px] text-black dark:text-white line-clamp-2',
                    item.mastered && 'line-through decoration-black/20 dark:decoration-white/20',
                  )}
                >
                  {item.title}
                </h3>
              </div>
            ))
          ) : (
            <div className="glass-panel rounded-[12px] p-4 text-[14px] text-gray-text dark:text-white/45">暂无错题记录</div>
          )}
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
          className="flex-1 glass-panel rounded-[18px] p-6 md:p-8 min-h-[600px] max-h-[calc(100vh-144px)] flex flex-col relative overflow-hidden"
        >
          {errorMessage && (
            <div className="mb-4 rounded-[12px] border border-red-500/15 bg-red-500/8 px-4 py-3 font-sans text-[14px] text-red-600 dark:text-red-300">
              {errorMessage}
            </div>
          )}

          {isDetailLoading ? (
            <div className="space-y-4 animate-pulse">
              <div className="h-8 w-52 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-24 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-32 rounded bg-black/5 dark:bg-white/10" />
            </div>
          ) : detail ? (
            <motion.div
              key={detail.id}
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.3 }}
              className="flex flex-col h-full"
            >
              <div className="flex items-start justify-between mb-6 border-b border-black/5 dark:border-white/10 pb-6">
                <div>
                  <div className="flex items-center gap-2 mb-2">
                    <span className="bg-black/5 dark:bg-white/10 text-black dark:text-white px-2 py-1 rounded-[6px] font-ui text-[12px] font-medium">
                      {detail.questionType}
                    </span>
                  </div>
                  <h1 className="font-display font-bold text-[24px] text-black dark:text-white">{detail.title}</h1>
                </div>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => void handleMarkMastered()}
                    disabled={updatingMastered}
                    className="flex items-center gap-1.5 px-3 py-1.5 bg-[#5ae14c]/10 hover:bg-[#5ae14c]/20 text-[#2b8a20] rounded-[8px] font-ui text-[13px] font-medium transition-colors disabled:opacity-60"
                  >
                    <CheckCircle2 className="w-4 h-4" />
                    {detail.mastered ? '取消掌握' : '标记掌握'}
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleDelete(detail.id)}
                    disabled={deletingId === detail.id}
                    className="p-1.5 rounded-[8px] hover:bg-red-50 dark:hover:bg-red-500/20 text-gray-text dark:text-white/60 hover:text-red-500 transition-colors disabled:opacity-60"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>

              <div className="flex-1 min-h-0 overflow-y-auto custom-scrollbar pr-2 pb-6 [mask-image:linear-gradient(to_bottom,transparent_0,rgba(0,0,0,0.72)_8px,black_14px,black_calc(100%-14px),rgba(0,0,0,0.72)_calc(100%-8px),transparent_100%)] [-webkit-mask-image:linear-gradient(to_bottom,transparent_0,rgba(0,0,0,0.72)_8px,black_14px,black_calc(100%-14px),rgba(0,0,0,0.72)_calc(100%-8px),transparent_100%)]">
                <div className="mb-8">
                  <h3 className="font-ui font-medium text-[14px] text-black dark:text-white mb-3">题目内容</h3>
                  <div className="bg-black/5 dark:bg-white/10 rounded-[12px] p-4 font-sans text-[14px] text-gray-text dark:text-white/60 whitespace-pre-wrap leading-relaxed">
                    {detail.questionContent}
                  </div>
                </div>

                <div className="mb-8">
                  <h3 className="font-ui font-medium text-[14px] text-red-600 mb-3">你的错误解答</h3>
                  <div className="bg-red-500/5 border border-red-500/10 rounded-[12px] p-4 font-sans text-[14px] text-gray-text dark:text-white/60 whitespace-pre-wrap leading-relaxed">
                    {detail.wrongAnswer}
                  </div>
                </div>

                <div>
                  <h3 className="font-ui font-medium text-[14px] text-[#2b8a20] mb-3 flex items-center gap-2">
                    <Sparkles className="w-4 h-4" /> AI 解析与正确答案
                  </h3>
                  <div className="prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/70 prose-headings:font-display prose-headings:text-black dark:prose-headings:text-white prose-p:leading-relaxed prose-li:my-1 prose-ol:my-3 prose-ul:my-3 prose-code:break-all prose-pre:bg-[#1e1e1e] prose-pre:text-white prose-pre:rounded-[12px] prose-pre:p-4 prose-pre:overflow-x-auto prose-table:block prose-table:overflow-x-auto prose-th:border prose-th:border-black/10 dark:prose-th:border-white/10 prose-td:border prose-td:border-black/10 dark:prose-td:border-white/10 prose-td:px-3 prose-td:py-2 prose-th:px-3 prose-th:py-2 prose-blockquote:border-l-4 prose-blockquote:border-[#5ae14c] prose-blockquote:pl-4 prose-blockquote:italic">
                    <ReactMarkdown>{detail.analysisMarkdown}</ReactMarkdown>
                  </div>
                </div>
              </div>
            </motion.div>
          ) : (
            <div className="w-full h-full flex flex-col items-center justify-center text-gray-text dark:text-white/40">
              <AlertCircle className="w-12 h-12 mb-4 opacity-20" />
              <p className="font-sans text-[15px]">选择左侧错题查看解析</p>
            </div>
          )}
        </motion.div>
      </div>
    </div>
  );
}
