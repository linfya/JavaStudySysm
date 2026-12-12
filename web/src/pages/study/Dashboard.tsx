import React, { useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { Link } from 'react-router-dom';
import {
  Clock,
  BookOpen,
  Target,
  Flame,
  Calendar,
  Library,
  PenTool,
  AlertCircle,
  ChevronRight,
} from 'lucide-react';
import {
  getErrorMessage,
  getLearnerProfile,
  getStudyDashboard,
  type DashboardData,
  type DashboardModule,
  type LearnerProfile,
} from '@/lib/api';
import MasteryRadarSection from '@/components/MasteryRadarSection';

const statIconMap = {
  clock: Clock,
  book: BookOpen,
  target: Target,
  flame: Flame,
} as const;

const moduleIconMap = {
  calendar: Calendar,
  library: Library,
  exercise: PenTool,
  errorbook: AlertCircle,
} as const;

const defaultStudyModules: DashboardModule[] = [
  {
    code: 'study-plan',
    title: '学习计划',
    description: '制定阶段目标与每周安排，等待后端计划数据接入。',
    path: '/study/plan',
    iconKey: 'calendar',
  },
  {
    code: 'knowledge-base',
    title: '知识点库',
    description: '按主题查看 Java 知识体系，等待后端知识库数据接入。',
    path: '/study/knowledge',
    iconKey: 'library',
  },
  {
    code: 'exercise-center',
    title: '练习题',
    description: '进入练习与提交作答，等待后端题库与统计数据接入。',
    path: '/study/exercise',
    iconKey: 'exercise',
  },
  {
    code: 'error-book',
    title: '错题本',
    description: '查看历史错题与复盘记录，等待后端错题数据接入。',
    path: '/user/errorbook',
    iconKey: 'errorbook',
  },
];

export default function StudyDashboard() {
  const [data, setData] = useState<DashboardData | null>(null);
  const [profile, setProfile] = useState<LearnerProfile | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');

  useEffect(() => {
    let cancelled = false;

    const loadDashboard = async () => {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const [result, profileResult] = await Promise.all([
          getStudyDashboard(),
          getLearnerProfile().catch(() => null),
        ]);
        if (!cancelled) {
          setData(result);
          setProfile(profileResult);
        }
      } catch (error) {
        if (!cancelled) {
          setErrorMessage(getErrorMessage(error, '学习中心数据加载失败'));
          setData(null);
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    };

    void loadDashboard();

    return () => {
      cancelled = true;
    };
  }, []);

  const stats = useMemo(() => data?.stats ?? [], [data]);
  const modules = useMemo(
    () => (data?.modules && data.modules.length > 0 ? data.modules : defaultStudyModules),
    [data],
  );
  const recentActivities = useMemo(() => data?.recentActivities ?? [], [data]);

  return (
    <div className="flex-1 flex flex-col px-4 md:px-[120px] py-8 min-h-[calc(100vh-80px)]">
      <motion.div
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
        className="w-full max-w-6xl mx-auto flex flex-col gap-8"
      >
        <div>
          <h1 className="font-display font-bold text-[32px] text-black dark:text-white tracking-tight transition-colors duration-500">
            学习中心
          </h1>
          <p className="font-sans text-[15px] text-gray-text dark:text-white/60 mt-2 transition-colors duration-500">
            查看你的学习进度，或选择一个模块开始学习。
          </p>
        </div>

        {errorMessage && (
          <div className="rounded-[16px] border border-red-500/15 bg-red-500/8 px-4 py-3 text-[14px] text-red-600 dark:text-red-300">
            {errorMessage}
          </div>
        )}

        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          {isLoading
            ? Array.from({ length: 4 }).map((_, i) => (
                <div key={i} className="glass-panel rounded-[16px] p-5 animate-pulse">
                  <div className="h-5 w-24 rounded bg-black/5 dark:bg-white/10 mb-4" />
                  <div className="h-8 w-20 rounded bg-black/5 dark:bg-white/10" />
                </div>
              ))
            : stats.map((stat, i) => {
                const Icon = statIconMap[stat.iconKey as keyof typeof statIconMap] ?? BookOpen;
                return (
                  <motion.div
                    key={stat.code}
                    initial={{ opacity: 0, y: 20 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ delay: i * 0.1, duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
                    className="glass-panel rounded-[16px] p-5 hover:-translate-y-1 transition-transform duration-300 ease-smooth"
                  >
                    <div className="flex items-center gap-2 mb-3">
                      <div className="w-8 h-8 rounded-[8px] bg-black/5 dark:bg-white/10 flex items-center justify-center transition-colors duration-500">
                        <Icon className="w-4 h-4 text-black dark:text-white transition-colors duration-500" />
                      </div>
                      <span className="font-ui font-medium text-[13px] text-gray-text dark:text-white/60 transition-colors duration-500">
                        {stat.label}
                      </span>
                    </div>
                    <div className="flex items-baseline gap-2">
                      <span className="font-display font-bold text-[28px] text-black dark:text-white transition-colors duration-500">
                        {stat.value}
                      </span>
                      {stat.trend && <span className="font-ui text-[12px] text-[#5ae14c] font-medium">{stat.trend}</span>}
                    </div>
                  </motion.div>
                );
              })}
        </div>

        <MasteryRadarSection profile={profile} isLoading={isLoading} />

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4 mt-4">
          {isLoading
            ? Array.from({ length: 4 }).map((_, i) => (
                <div key={i} className="glass-panel rounded-[18px] p-6 animate-pulse">
                  <div className="h-6 w-32 rounded bg-black/5 dark:bg-white/10 mb-3" />
                  <div className="h-4 w-48 rounded bg-black/5 dark:bg-white/10" />
                </div>
              ))
            : modules.map((mod, i) => {
                const Icon = moduleIconMap[mod.iconKey as keyof typeof moduleIconMap] ?? BookOpen;
                return (
                  <motion.div
                    key={mod.code}
                    initial={{ opacity: 0, y: 20 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ delay: 0.2 + i * 0.1, duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
                  >
                    <Link
                      to={mod.path}
                      className="glass-panel rounded-[18px] p-6 flex items-center justify-between group hover:shadow-lg transition-all duration-300 ease-smooth"
                    >
                      <div className="flex items-center gap-4">
                        <div className="w-12 h-12 rounded-[12px] bg-black/5 dark:bg-white/10 flex items-center justify-center group-hover:bg-black/10 dark:group-hover:bg-white/20 transition-colors">
                          <Icon className="w-6 h-6 text-black dark:text-white transition-colors duration-500" />
                        </div>
                        <div>
                          <h3 className="font-display font-semibold text-[18px] text-black dark:text-white transition-colors duration-500">
                            {mod.title}
                          </h3>
                          <p className="font-sans text-[14px] text-gray-text dark:text-white/60 mt-1 transition-colors duration-500">
                            {mod.description}
                          </p>
                        </div>
                      </div>
                      <div className="w-8 h-8 rounded-full bg-black/5 dark:bg-white/10 flex items-center justify-center text-black dark:text-white group-hover:bg-black group-hover:text-white dark:group-hover:bg-white dark:group-hover:text-black transition-colors duration-300">
                        <ChevronRight className="w-4 h-4" />
                      </div>
                    </Link>
                  </motion.div>
                );
              })}
        </div>

        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          transition={{ delay: 0.6, duration: 0.5 }}
          className="mt-8 glass-panel rounded-[18px] p-6"
        >
          <h3 className="font-display font-semibold text-[16px] text-black dark:text-white mb-4 transition-colors duration-500">
            最近学习
          </h3>
          <div className="flex flex-col gap-3">
            {isLoading ? (
              Array.from({ length: 3 }).map((_, i) => (
                <div key={i} className="h-12 rounded-[10px] bg-black/5 dark:bg-white/10 animate-pulse" />
              ))
            ) : recentActivities.length > 0 ? (
              recentActivities.map((activity) => (
                <Link
                  key={activity.id}
                  to={activity.targetPath}
                  className="flex items-center justify-between p-3 rounded-[10px] hover:bg-black/5 dark:hover:bg-white/5 transition-colors cursor-pointer"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <BookOpen className="w-4 h-4 text-gray-text dark:text-white/60 transition-colors duration-500 shrink-0" />
                    <span className="font-sans text-[14px] text-black dark:text-white transition-colors duration-500 truncate">
                      {activity.title}
                    </span>
                  </div>
                  <span className="font-ui text-[12px] text-gray-text dark:text-white/45 transition-colors duration-500 shrink-0 ml-4">
                    {activity.relativeTime}
                  </span>
                </Link>
              ))
            ) : (
              <div className="text-[14px] text-gray-text dark:text-white/45">暂无最近学习记录</div>
            )}
          </div>
        </motion.div>
      </motion.div>
    </div>
  );
}
