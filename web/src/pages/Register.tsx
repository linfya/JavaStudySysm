import React, { useState } from 'react';
import { motion } from 'framer-motion';
import { Link, useNavigate } from 'react-router-dom';
import { getErrorMessage, register, setAccessToken } from '@/lib/api';

export default function Register() {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState('');
  const navigate = useNavigate();

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isLoading) {
      return;
    }

    setIsLoading(true);
    setErrorMessage('');

    try {
      const session = await register({
        nickname: name,
        email,
        password,
      });
      setAccessToken(session.accessToken);
      navigate('/study', { replace: true });
    } catch (error) {
      setErrorMessage(getErrorMessage(error, '注册失败，请稍后重试'));
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="flex-1 flex items-center justify-center px-4 min-h-[calc(100vh-80px)] py-12">
      <motion.div
        initial={{ opacity: 0, y: 20, filter: 'blur(8px)' }}
        animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
        transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
        className="w-full max-w-[480px] glass-panel rounded-[18px] p-8 md:p-10"
      >
        <div className="text-center mb-8">
          <h1 className="font-display font-bold text-[32px] text-black dark:text-white tracking-tight mb-2 transition-colors duration-500">
            创建账号
          </h1>
          <p className="font-sans text-[15px] text-gray-text dark:text-white/60 transition-colors duration-500">
            注册 JavaAgent，开启智能学习
          </p>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-col gap-5">
          <div className="flex flex-col gap-1.5">
            <label className="font-ui font-medium text-[14px] text-black dark:text-white ml-1 transition-colors duration-500">
              用户名
            </label>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
              placeholder="你的称呼"
              className="w-full bg-white/80 dark:bg-black/35 border border-black/10 dark:border-white/10 rounded-[12px] px-4 py-3 font-sans text-[15px] text-black dark:text-white placeholder:text-black/35 dark:placeholder:text-white/35 outline-none focus:bg-white dark:focus:bg-black/50 focus:border-black/30 dark:focus:border-white/25 focus:shadow-[0_0_0_2px_rgba(0,0,0,0.05)] dark:focus:shadow-[0_0_0_2px_rgba(255,255,255,0.06)] transition-all duration-200"
            />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className="font-ui font-medium text-[14px] text-black dark:text-white ml-1 transition-colors duration-500">
              邮箱
            </label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
              placeholder="name@example.com"
              className="w-full bg-white/80 dark:bg-black/35 border border-black/10 dark:border-white/10 rounded-[12px] px-4 py-3 font-sans text-[15px] text-black dark:text-white placeholder:text-black/35 dark:placeholder:text-white/35 outline-none focus:bg-white dark:focus:bg-black/50 focus:border-black/30 dark:focus:border-white/25 focus:shadow-[0_0_0_2px_rgba(0,0,0,0.05)] dark:focus:shadow-[0_0_0_2px_rgba(255,255,255,0.06)] transition-all duration-200"
            />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className="font-ui font-medium text-[14px] text-black dark:text-white ml-1 transition-colors duration-500">
              密码
            </label>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
              minLength={8}
              placeholder="设置至少 8 位密码"
              className="w-full bg-white/80 dark:bg-black/35 border border-black/10 dark:border-white/10 rounded-[12px] px-4 py-3 font-sans text-[15px] text-black dark:text-white placeholder:text-black/35 dark:placeholder:text-white/35 outline-none focus:bg-white dark:focus:bg-black/50 focus:border-black/30 dark:focus:border-white/25 focus:shadow-[0_0_0_2px_rgba(0,0,0,0.05)] dark:focus:shadow-[0_0_0_2px_rgba(255,255,255,0.06)] transition-all duration-200"
            />
          </div>

          {errorMessage && (
            <div className="rounded-[12px] border border-red-500/15 bg-red-500/8 px-4 py-3 font-sans text-[14px] text-red-600 dark:text-red-300">
              {errorMessage}
            </div>
          )}

          <button
            type="submit"
            disabled={isLoading}
            className="w-full h-12 mt-2 bg-black dark:bg-white text-white dark:text-black rounded-[12px] font-ui font-medium text-[16px] flex items-center justify-center hover:bg-black/90 dark:hover:bg-white/90 hover:shadow-md active:scale-[0.98] disabled:opacity-70 disabled:cursor-not-allowed transition-all duration-200"
          >
            {isLoading ? (
              <div className="w-5 h-5 border-2 border-white/30 dark:border-black/30 border-t-white dark:border-t-black rounded-full animate-spin" />
            ) : (
              '注册'
            )}
          </button>
        </form>

        <div className="mt-8 text-center">
          <p className="font-sans text-[14px] text-gray-text dark:text-white/60 transition-colors duration-500">
            已有账号？{' '}
            <Link to="/login" className="text-black dark:text-white font-medium hover:underline underline-offset-4">
              直接登录
            </Link>
          </p>
        </div>
      </motion.div>
    </div>
  );
}
