import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { Link, useNavigate } from 'react-router-dom';
import { Bookmark, MessageSquare, AlertCircle, LogOut, ChevronRight, RefreshCw } from 'lucide-react';
import { getCurrentUser, getErrorMessage, logout, type UserProfile } from '@/lib/api';

function formatDateLabel(value?: string) {
  if (!value) {
    return '暂无';
  }

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }

  return date.toLocaleDateString('zh-CN');
}

function getAvatarFallback(user: UserProfile | null) {
  return user?.nickname?.trim().slice(0, 1).toUpperCase() || 'U';
}

export default function UserProfile() {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const navigate = useNavigate();

  const loadProfile = useCallback(async () => {
    setIsLoading(true);
    setErrorMessage('');

    try {
      const result = await getCurrentUser();
      setUser(result);
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '加载个人信息失败'));
      setUser(null);
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadProfile();
  }, [loadProfile]);

  const menuItems = useMemo(
    () => [
      { title: '代码收藏', icon: Bookmark, path: '/user/collection' },
      { title: '对话历史', icon: MessageSquare, path: '/user/history' },
      { title: '错题本', icon: AlertCircle, path: '/user/errorbook' },
    ],
    [],
  );

  const tags = useMemo(
    () => [user?.learningStatus, user?.membershipName ?? user?.membershipLevel].filter(Boolean) as string[],
    [user],
  );

  const handleLogout = async () => {
    if (isLoggingOut) {
      return;
    }

    setIsLoggingOut(true);
    try {
      await logout();
      navigate('/login', { replace: true });
    } finally {
      setIsLoggingOut(false);
    }
  };

  return (
    <div className="flex-1 flex flex-col px-4 md:px-[120px] py-8 min-h-[calc(100vh-80px)]">
      <motion.div
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
        className="w-full max-w-3xl mx-auto flex flex-col gap-6"
      >
        <div className="glass-panel rounded-[18px] p-8 flex items-center gap-6">
          <div className="w-20 h-20 rounded-full bg-gray-200 dark:bg-white/15 overflow-hidden shrink-0 shadow-sm transition-colors duration-500 flex items-center justify-center">
            {user?.avatarUrl ? (
              <img
                src={user.avatarUrl}
                alt={user.nickname}
                className="w-full h-full object-cover"
                referrerPolicy="no-referrer"
              />
            ) : (
              <span className="font-display font-bold text-[28px] text-black dark:text-white transition-colors duration-500">
                {getAvatarFallback(user)}
              </span>
            )}
          </div>
          <div className="flex-1 min-w-0">
            {isLoading ? (
              <div className="space-y-3">
                <div className="h-8 w-40 rounded-md bg-black/5 dark:bg-white/10 animate-pulse" />
                <div className="h-5 w-52 rounded-md bg-black/5 dark:bg-white/10 animate-pulse" />
                <div className="h-5 w-32 rounded-md bg-black/5 dark:bg-white/10 animate-pulse" />
              </div>
            ) : user ? (
              <>
                <h1 className="font-display font-bold text-[24px] text-black dark:text-white transition-colors duration-500 truncate">
                  {user.nickname}
                </h1>
                <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1 transition-colors duration-500 break-all">
                  邮箱：{user.email}
                </p>
                <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1 transition-colors duration-500">
                  注册时间：{formatDateLabel(user.registeredAt)}
                </p>
                {tags.length > 0 && (
                  <div className="flex flex-wrap gap-2 mt-3">
                    {tags.map((tag) => (
                      <span
                        key={tag}
                        className="bg-black/5 dark:bg-white/10 text-black dark:text-white px-2 py-1 rounded-[6px] font-ui text-[12px] font-medium transition-colors duration-500"
                      >
                        {tag}
                      </span>
                    ))}
                  </div>
                )}
              </>
            ) : (
              <div className="flex flex-col gap-3">
                <p className="font-sans text-[14px] text-red-600 dark:text-red-300">
                  {errorMessage || '暂无用户信息'}
                </p>
                <button
                  type="button"
                  onClick={() => void loadProfile()}
                  className="w-fit px-3 py-2 rounded-[8px] bg-black/5 dark:bg-white/10 hover:bg-black/10 dark:hover:bg-white/20 text-[13px] font-ui text-black dark:text-white transition-colors"
                >
                  重新加载
                </button>
              </div>
            )}
          </div>
        </div>

        <div className="glass-panel rounded-[18px] overflow-hidden flex flex-col">
          {menuItems.map((item) => (
            <Link
              key={item.title}
              to={item.path}
              className="flex items-center justify-between p-5 hover:bg-black/5 dark:hover:bg-white/5 transition-colors duration-200 border-b border-black/5 dark:border-white/10 last:border-0 group"
            >
              <div className="flex items-center gap-3">
                <div className="w-8 h-8 rounded-[8px] bg-black/5 dark:bg-white/10 flex items-center justify-center group-hover:bg-black/10 dark:group-hover:bg-white/20 transition-colors">
                  <item.icon className="w-4 h-4 text-black dark:text-white transition-colors duration-500" />
                </div>
                <span className="font-ui font-medium text-[15px] text-black dark:text-white transition-colors duration-500">
                  {item.title}
                </span>
              </div>
              <ChevronRight className="w-4 h-4 text-gray-text dark:text-white/55 group-hover:text-black dark:group-hover:text-white transition-colors" />
            </Link>
          ))}
        </div>

        {errorMessage && user && (
          <div className="glass-panel rounded-[18px] p-4 flex items-center justify-between gap-3 text-[14px] font-sans text-red-600 dark:text-red-300">
            <span className="min-w-0">{errorMessage}</span>
            <button
              type="button"
              onClick={() => void loadProfile()}
              className="shrink-0 inline-flex items-center gap-2 px-3 py-2 rounded-[8px] bg-black/5 dark:bg-white/10 hover:bg-black/10 dark:hover:bg-white/20 text-black dark:text-white transition-colors"
            >
              <RefreshCw className="w-4 h-4" /> 刷新
            </button>
          </div>
        )}

        <button
          type="button"
          onClick={() => void handleLogout()}
          disabled={isLoggingOut}
          className="glass-panel rounded-[18px] p-5 flex items-center justify-center gap-2 text-red-500 hover:bg-red-50 dark:hover:bg-red-500/12 transition-colors duration-200 font-ui font-medium text-[15px] disabled:opacity-70"
        >
          <LogOut className="w-4 h-4" />
          {isLoggingOut ? '退出中...' : '退出登录'}
        </button>
      </motion.div>
    </div>
  );
}
