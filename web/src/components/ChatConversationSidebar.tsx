import React from 'react';
import { motion } from 'framer-motion';
import { MessageSquare, Plus, Trash2 } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { ConversationSummary } from '@/lib/api';

interface ChatConversationSidebarProps {
  conversations: ConversationSummary[];
  activeConversationId: number | null;
  loadingConversationId: number | null;
  onNewConversation: () => void;
  onSelectConversation: (id: number) => void;
  onDeleteConversation: (id: number) => void;
}

export default function ChatConversationSidebar({
  conversations,
  activeConversationId,
  loadingConversationId,
  onNewConversation,
  onSelectConversation,
  onDeleteConversation,
}: ChatConversationSidebarProps) {
  return (
    <motion.div
      initial={{ opacity: 0, x: -20 }}
      animate={{ opacity: 1, x: 0 }}
      transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
      className="hidden md:flex w-[268px] xl:w-[288px] min-h-0 glass-panel rounded-[18px] flex-col overflow-hidden shrink-0"
    >
      <div className="p-4 border-b border-black/5 dark:border-white/10 transition-colors duration-500 space-y-3">
        <button
          onClick={onNewConversation}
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
              onClick={() => onSelectConversation(item.id)}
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
                  onDeleteConversation(item.id);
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
  );
}
