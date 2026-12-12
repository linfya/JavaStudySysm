import React, { useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import { Bookmark, Code2, Copy, Trash2 } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { cn } from '@/lib/utils';
import {
  deleteCollection,
  getCollectionDetail,
  getErrorMessage,
  listCollections,
  type CollectionDetail,
  type CollectionSummary,
} from '@/lib/api';

export default function Collection() {
  const [items, setItems] = useState<CollectionSummary[]>([]);
  const [activeItem, setActiveItem] = useState<number | null>(null);
  const [detail, setDetail] = useState<CollectionDetail | null>(null);
  const [isListLoading, setIsListLoading] = useState(true);
  const [isDetailLoading, setIsDetailLoading] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [errorMessage, setErrorMessage] = useState('');

  useEffect(() => {
    let cancelled = false;

    const loadCollections = async () => {
      setIsListLoading(true);
      setErrorMessage('');

      try {
        const result = await listCollections();
        if (cancelled) {
          return;
        }
        setItems(result);
        setActiveItem(result[0]?.id ?? null);
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '收藏列表加载失败'));
          setItems([]);
          setActiveItem(null);
        }
      } finally {
        if (!cancelled) {
          setIsListLoading(false);
        }
      }
    };

    void loadCollections();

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
        const result = await getCollectionDetail(activeItem);
        if (!cancelled) {
          setDetail(result);
        }
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '收藏详情加载失败'));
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

  const handleDelete = async (id: number) => {
    setDeletingId(id);
    setErrorMessage('');

    try {
      await deleteCollection(id);
      const nextItems = items.filter((item) => item.id !== id);
      setItems(nextItems);
      if (activeItem === id) {
        setActiveItem(nextItems[0]?.id ?? null);
      }
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '删除收藏失败'));
    } finally {
      setDeletingId(null);
    }
  };

  const renderDetailContent = () => {
    if (!detail) {
      return null;
    }

    if (detail.contentFormat === 'code') {
      return (
        <div className="flex-1 bg-[#1e1e1e] rounded-[12px] p-4 overflow-hidden flex flex-col">
          <div className="flex items-center gap-2 mb-3 text-white/50 text-[12px] font-ui">
            <Code2 className="w-4 h-4" /> {detail.language || 'Code'}
          </div>
          <div className="flex-1 overflow-auto custom-scrollbar">
            <pre className="text-white/90 text-[14px] font-mono m-0 p-0 bg-transparent whitespace-pre-wrap break-words">
              <code>{detail.content}</code>
            </pre>
          </div>
        </div>
      );
    }

    return (
      <div className="flex-1 bg-white/50 dark:bg-black/30 rounded-[12px] p-5 overflow-auto custom-scrollbar">
        <div className="prose prose-sm dark:prose-invert max-w-none font-sans text-gray-text dark:text-white/60">
          {detail.contentFormat === 'markdown' ? <ReactMarkdown>{detail.content}</ReactMarkdown> : <pre className="whitespace-pre-wrap font-sans">{detail.content}</pre>}
        </div>
      </div>
    );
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
            <Bookmark className="w-5 h-5 text-black dark:text-white" />
            <h2 className="font-display font-bold text-[20px] text-black dark:text-white">代码收藏</h2>
          </div>

          {isListLoading ? (
            Array.from({ length: 3 }).map((_, index) => (
              <div key={index} className="glass-panel rounded-[12px] p-4 animate-pulse">
                <div className="h-4 w-20 rounded bg-black/5 dark:bg-white/10 mb-2" />
                <div className="h-5 w-32 rounded bg-black/5 dark:bg-white/10 mb-2" />
                <div className="h-4 w-full rounded bg-black/5 dark:bg-white/10" />
              </div>
            ))
          ) : items.length > 0 ? (
            items.map((item) => (
              <div
                key={item.id}
                onClick={() => setActiveItem(item.id)}
                className={cn(
                  'glass-panel rounded-[12px] p-4 cursor-pointer transition-all duration-300 ease-smooth',
                  activeItem === item.id ? 'border-black/20 dark:border-white/20 shadow-md bg-white/90 dark:bg-black/40' : 'hover:bg-white/90 dark:hover:bg-black/40 hover:shadow-sm',
                )}
              >
                <div className="flex items-center justify-between mb-1 gap-3">
                  <span className="font-ui text-[11px] text-gray-text dark:text-white/60">{item.date}</span>
                  <span className="bg-black/5 dark:bg-white/10 text-black dark:text-white px-1.5 py-0.5 rounded-[4px] font-ui text-[10px] shrink-0">{item.language || item.typeLabel}</span>
                </div>
                <h3 className="font-display font-semibold text-[15px] text-black dark:text-white">{item.title}</h3>
                <p className="font-sans text-[13px] text-gray-text dark:text-white/60 mt-1 line-clamp-1">{item.description}</p>
              </div>
            ))
          ) : (
            <div className="glass-panel rounded-[12px] p-4 text-[14px] text-gray-text dark:text-white/45">暂无收藏内容</div>
          )}
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
          className="flex-1 glass-panel rounded-[18px] p-6 md:p-8 min-h-[600px] flex flex-col"
        >
          {errorMessage && (
            <div className="mb-4 rounded-[12px] border border-red-500/15 bg-red-500/8 px-4 py-3 font-sans text-[14px] text-red-600 dark:text-red-300">
              {errorMessage}
            </div>
          )}

          {isDetailLoading ? (
            <div className="space-y-4 animate-pulse">
              <div className="h-8 w-52 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-5 w-72 rounded bg-black/5 dark:bg-white/10" />
              <div className="h-[400px] rounded bg-black/5 dark:bg-white/10" />
            </div>
          ) : detail ? (
            <motion.div
              key={detail.id}
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.3 }}
              className="flex flex-col h-full"
            >
              <div className="flex items-start justify-between mb-6 gap-4">
                <div className="min-w-0">
                  <h1 className="font-display font-bold text-[24px] text-black dark:text-white mb-2">{detail.title}</h1>
                  <p className="font-sans text-[14px] text-gray-text dark:text-white/60">{detail.description}</p>
                </div>
                <div className="flex gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => navigator.clipboard.writeText(detail.content)}
                    className="p-2 rounded-[8px] hover:bg-black/5 dark:hover:bg-white/10 text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleDelete(detail.id)}
                    disabled={deletingId === detail.id}
                    className="p-2 rounded-[8px] hover:bg-red-50 dark:hover:bg-red-500/20 text-gray-text dark:text-white/60 hover:text-red-500 transition-colors disabled:opacity-60"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>

              {renderDetailContent()}
            </motion.div>
          ) : (
            <div className="w-full h-full flex flex-col items-center justify-center text-gray-text dark:text-white/40">
              <Bookmark className="w-12 h-12 mb-4 opacity-20" />
              <p className="font-sans text-[15px]">选择左侧收藏查看内容</p>
            </div>
          )}
        </motion.div>
      </div>
    </div>
  );
}
