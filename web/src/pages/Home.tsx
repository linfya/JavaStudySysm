import React from 'react';
import { motion } from 'framer-motion';
import { Sparkles, BookOpen, Calendar, Library, PenTool, AlertCircle } from 'lucide-react';
import { Link } from 'react-router-dom';

const easeSmooth = [0.22, 1, 0.36, 1] as const;

export default function Home() {
  const containerVariants = {
    hidden: { opacity: 0 },
    visible: {
      opacity: 1,
      transition: {
        staggerChildren: 0.1,
        delayChildren: 0.2,
      },
    },
  };

  const itemVariants = {
    hidden: { opacity: 0, y: 12, filter: 'blur(6px)' },
    visible: {
      opacity: 1,
      y: 0,
      filter: 'blur(0px)',
      transition: { duration: 0.8, ease: easeSmooth },
    },
  };

  return (
    <div className="flex-1 flex flex-col items-center px-4 md:px-[120px] pb-20 pt-12 justify-center min-h-[calc(100vh-80px)]">
      <motion.div
        variants={containerVariants}
        initial="hidden"
        animate="visible"
        className="w-full max-w-[728px] flex flex-col items-center"
      >
        <motion.h1
          variants={itemVariants}
          className="font-display font-bold text-[48px] md:text-[80px] leading-[1.1] tracking-[-4.8px] text-black dark:text-white text-center mb-[34px] transition-colors duration-500"
        >
          更快掌握 Java
        </motion.h1>

        <motion.p
          variants={itemVariants}
          className="font-display font-medium text-[18px] md:text-[20px] leading-relaxed tracking-[-0.4px] text-gray-text dark:text-white/65 text-center max-w-[542px] mb-[44px] text-balance transition-colors duration-500"
        >
          从知识点梳理、代码生成、错题复盘到学习计划制定，用一个 AI Agent 完成你的 Java 学习闭环。
        </motion.p>

        <motion.div variants={itemVariants} className="w-full grid grid-cols-1 md:grid-cols-3 gap-4 mt-8">
          {[
            { title: 'AI 对话', desc: '智能解答与代码生成', icon: Sparkles, path: '/chat' },
            { title: '学习中心', desc: '系统化掌握 Java', icon: BookOpen, path: '/study' },
            { title: '个人中心', desc: '学习数据与收藏', icon: Library, path: '/user' },
          ].map((card) => (
            <Link
              key={card.title}
              to={card.path}
              className="glass-panel rounded-[18px] p-6 flex flex-col gap-3 hover:-translate-y-1 hover:shadow-lg transition-all duration-300 ease-smooth group"
            >
              <div className="w-10 h-10 rounded-[10px] bg-black/5 dark:bg-white/10 flex items-center justify-center group-hover:bg-black/10 dark:group-hover:bg-white/20 transition-colors">
                <card.icon className="w-5 h-5 text-black dark:text-white" />
              </div>
              <div>
                <h3 className="font-display font-semibold text-[18px] text-black dark:text-white transition-colors duration-500">
                  {card.title}
                </h3>
                <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1 transition-colors duration-500">
                  {card.desc}
                </p>
              </div>
            </Link>
          ))}
        </motion.div>

        <motion.div variants={itemVariants} className="w-full grid grid-cols-2 md:grid-cols-4 gap-3 mt-6">
          {[
            { title: '学习计划', icon: Calendar, path: '/study/plan' },
            { title: '知识点库', icon: Library, path: '/study/knowledge' },
            { title: '练习题', icon: PenTool, path: '/study/exercise' },
            { title: '错题本', icon: AlertCircle, path: '/user/errorbook' },
          ].map((link) => (
            <Link
              key={link.title}
              to={link.path}
              className="bg-white/60 dark:bg-black/40 backdrop-blur-md border border-white/40 dark:border-white/10 rounded-[12px] p-4 flex items-center gap-3 hover:bg-white/80 dark:hover:bg-black/60 hover:shadow-sm transition-all duration-300 ease-smooth"
            >
              <link.icon className="w-4 h-4 text-gray-text dark:text-white/60" />
              <span className="font-ui font-medium text-[14px] text-black dark:text-white transition-colors duration-500">
                {link.title}
              </span>
            </Link>
          ))}
        </motion.div>
      </motion.div>
    </div>
  );
}
