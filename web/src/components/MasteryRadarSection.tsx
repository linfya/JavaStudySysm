import React, { useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { Link } from 'react-router-dom';
import { Brain, ArrowRight, Sparkles, Clock } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { KnowledgeMasteryItem, LearnerProfile } from '@/lib/api';

interface MasteryRadarSectionProps {
  profile: LearnerProfile | null;
  isLoading: boolean;
}

const RADAR_SIZE = 320;
const CENTER = RADAR_SIZE / 2;
const RADIUS = 108;
const RINGS = [25, 50, 75, 100];

function polarPoint(index: number, total: number, percent: number) {
  const angle = (Math.PI * 2 * index) / total - Math.PI / 2;
  const r = (RADIUS * Math.max(8, Math.min(100, percent))) / 100;
  return {
    x: CENTER + r * Math.cos(angle),
    y: CENTER + r * Math.sin(angle),
  };
}

function labelPoint(index: number, total: number) {
  const angle = (Math.PI * 2 * index) / total - Math.PI / 2;
  const r = RADIUS + 28;
  return {
    x: CENTER + r * Math.cos(angle),
    y: CENTER + r * Math.sin(angle),
  };
}

export default function MasteryRadarSection({ profile, isLoading }: MasteryRadarSectionProps) {
  const [hoveredCode, setHoveredCode] = useState<string | null>(null);

  // 雷达图最多取前 8 个维度保持标签清爽不拥挤，全部 12 个维度在下方进度条完整展示
  const radarItems = useMemo<KnowledgeMasteryItem[]>(
    () => (profile?.items ?? []).slice(0, 8),
    [profile],
  );

  const hoveredItem = useMemo(
    () => radarItems.find((item) => item.code === hoveredCode) ?? null,
    [radarItems, hoveredCode],
  );

  const polygonPoints = useMemo(() => {
    if (radarItems.length === 0) {
      return '';
    }
    return radarItems
      .map((item, idx) => {
        const pt = polarPoint(idx, radarItems.length, item.masteryPercent);
        return `${pt.x.toFixed(1)},${pt.y.toFixed(1)}`;
      })
      .join(' ');
  }, [radarItems]);

  if (isLoading) {
    return (
      <div className="glass-panel rounded-[18px] p-6 animate-pulse">
        <div className="h-6 w-48 rounded bg-black/5 dark:bg-white/10 mb-4" />
        <div className="h-[260px] rounded-[14px] bg-black/5 dark:bg-white/10" />
      </div>
    );
  }

  if (!profile || profile.items.length === 0) {
    return null;
  }

  return (
    <motion.section
      initial={{ opacity: 0, y: 16 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.5, delay: 0.25 }}
      className="glass-panel rounded-[18px] p-6 space-y-6"
    >
      {/* 头部摘要 */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-[12px] bg-indigo-500/12 border border-indigo-500/20 flex items-center justify-center text-indigo-600 dark:text-indigo-300">
            <Brain className="w-5 h-5" />
          </div>
          <div>
            <h3 className="font-display font-semibold text-[18px] text-black dark:text-white">
              AI 知识掌握度画像
            </h3>
            <p className="font-sans text-[13px] text-gray-text dark:text-white/55">
              由 Profiler Agent 结合对话与练习实时评估，并按遗忘曲线规划复习节点
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5 text-[12px] font-ui">
          <span className="px-3 py-1.5 rounded-full bg-indigo-500/10 text-indigo-700 dark:text-indigo-300 font-medium">
            综合掌握 {profile.overallMasteryPercent}%
          </span>
          <span className="px-3 py-1.5 rounded-full bg-emerald-500/10 text-emerald-700 dark:text-emerald-300">
            已掌握 {profile.masteredPoints}/{profile.totalPoints}
          </span>
          <span className="px-3 py-1.5 rounded-full bg-amber-500/10 text-amber-700 dark:text-amber-300">
            待复习 {profile.dueReviewCount} 项
          </span>
        </div>
      </div>

      {/* 中部：左侧雷达图 + 右侧薄弱复习推荐 */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
        <div className="lg:col-span-5 flex flex-col items-center">
          <svg
            viewBox={`0 0 ${RADAR_SIZE} ${RADAR_SIZE}`}
            className="w-full max-w-[320px] h-auto overflow-visible select-none"
          >
            {/* 同心多边形网格 */}
            {RINGS.map((ring) => {
              const pts = radarItems
                .map((_, idx) => {
                  const pt = polarPoint(idx, radarItems.length, ring);
                  return `${pt.x.toFixed(1)},${pt.y.toFixed(1)}`;
                })
                .join(' ');
              return (
                <polygon
                  key={ring}
                  points={pts}
                  fill="none"
                  className="stroke-black/10 dark:stroke-white/12"
                  strokeWidth={ring === 100 ? 1.2 : 0.8}
                  strokeDasharray={ring === 100 ? undefined : '3 3'}
                />
              );
            })}

            {/* 轴线 */}
            {radarItems.map((item, idx) => {
              const end = polarPoint(idx, radarItems.length, 100);
              return (
                <line
                  key={`axis-${item.code}`}
                  x1={CENTER}
                  y1={CENTER}
                  x2={end.x}
                  y2={end.y}
                  className="stroke-black/10 dark:stroke-white/12"
                  strokeWidth={0.8}
                />
              );
            })}

            {/* 数据区域 */}
            {polygonPoints && (
              <polygon
                points={polygonPoints}
                className="fill-indigo-500/20 stroke-indigo-500 dark:fill-indigo-400/25 dark:stroke-indigo-400"
                strokeWidth={2}
                strokeLinejoin="round"
              />
            )}

            {/* 数据顶点与标签 */}
            {radarItems.map((item, idx) => {
              const pt = polarPoint(idx, radarItems.length, item.masteryPercent);
              const lb = labelPoint(idx, radarItems.length);
              const isHovered = hoveredCode === item.code;
              return (
                <g
                  key={item.code}
                  className="cursor-pointer"
                  onMouseEnter={() => setHoveredCode(item.code)}
                  onMouseLeave={() => setHoveredCode(null)}
                >
                  <circle
                    cx={pt.x}
                    cy={pt.y}
                    r={isHovered ? 5.5 : 3.8}
                    className={cn(
                      'transition-all duration-200',
                      item.dueForReview
                        ? 'fill-amber-500 stroke-white dark:stroke-neutral-900'
                        : 'fill-indigo-500 dark:fill-indigo-400 stroke-white dark:stroke-neutral-900',
                    )}
                    strokeWidth={1.6}
                  />
                  <text
                    x={lb.x}
                    y={lb.y}
                    textAnchor="middle"
                    dominantBaseline="central"
                    className={cn(
                      'text-[10px] font-ui transition-colors',
                      isHovered
                        ? 'fill-black dark:fill-white font-semibold'
                        : 'fill-black/65 dark:fill-white/65',
                    )}
                  >
                    {item.name.length > 6 ? `${item.name.slice(0, 6)}` : item.name}
                  </text>
                </g>
              );
            })}
          </svg>

          <div className="min-h-[38px] mt-1 text-center text-[12px] text-gray-text dark:text-white/60">
            {hoveredItem ? (
              <span>
                <strong className="text-black dark:text-white">{hoveredItem.name}</strong>：掌握度{' '}
                <strong className="text-indigo-600 dark:text-indigo-300">{hoveredItem.masteryPercent}%</strong>（交互{' '}
                {hoveredItem.evidenceCount} 次
                {hoveredItem.lastEvidenceSummary ? ` · ${hoveredItem.lastEvidenceSummary}` : ''}）
              </span>
            ) : (
              <span>悬停雷达图节点查看各维度评估详情</span>
            )}
          </div>
        </div>

        {/* 右侧：智能复习推荐 */}
        <div className="lg:col-span-7 space-y-3">
          <div className="flex items-center justify-between">
            <span className="font-ui font-medium text-[14px] text-black dark:text-white flex items-center gap-1.5">
              <Sparkles className="w-4 h-4 text-amber-500" />
              今日优先巩固建议
            </span>
            <Link
              to="/chat"
              className="text-[12px] font-ui text-indigo-600 dark:text-indigo-300 hover:underline inline-flex items-center gap-1"
            >
              前往多 Agent 对话 <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {profile.recommendations.map((rec) => (
              <div
                key={rec.code}
                className="rounded-[14px] border border-black/6 dark:border-white/10 bg-white/55 dark:bg-white/[0.04] p-3.5 flex flex-col justify-between gap-2"
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-ui font-medium text-[13px] text-black dark:text-white truncate">
                      {rec.name}
                    </span>
                    <span className="font-mono text-[11px] px-1.5 py-0.5 rounded bg-black/5 dark:bg-white/10 text-black/80 dark:text-white/80 shrink-0">
                      {rec.masteryPercent}%
                    </span>
                  </div>
                  <p className="text-[12px] text-gray-text dark:text-white/55 mt-1 leading-relaxed">
                    {rec.reason}
                  </p>
                </div>
                <div className="pt-2 border-t border-black/5 dark:border-white/8 text-[11px] font-ui text-indigo-700 dark:text-indigo-300">
                  建议：{rec.suggestedAction}
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* 底部：全部 12 维度掌握进度条 */}
      <div className="pt-4 border-t border-black/5 dark:border-white/10">
        <div className="text-[12px] font-ui text-gray-text dark:text-white/50 mb-3">
          Java 核心知识体系全维度掌握进度（{profile.totalPoints} 项）
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {profile.items.map((item) => (
            <div
              key={item.code}
              className="rounded-[11px] border border-black/5 dark:border-white/8 bg-white/45 dark:bg-white/[0.03] px-3 py-2.5 space-y-1.5"
            >
              <div className="flex items-center justify-between gap-2 text-[12px]">
                <span className="font-ui text-black/85 dark:text-white/85 truncate flex items-center gap-1">
                  {item.name}
                  {item.dueForReview && (
                    <span title="已到遗忘曲线复习时间">
                      <Clock className="w-3 h-3 text-amber-500 shrink-0" />
                    </span>
                  )}
                </span>
                <span className="font-mono text-[11px] text-gray-text dark:text-white/60 shrink-0">
                  {item.masteryPercent}%
                </span>
              </div>
              <div className="h-1.5 w-full rounded-full bg-black/8 dark:bg-white/10 overflow-hidden">
                <div
                  className={cn(
                    'h-full rounded-full transition-all duration-500',
                    item.masteryPercent >= 75
                      ? 'bg-emerald-500'
                      : item.masteryPercent >= 50
                        ? 'bg-indigo-500'
                        : 'bg-amber-500',
                  )}
                  style={{ width: `${item.masteryPercent}%` }}
                />
              </div>
            </div>
          ))}
        </div>
      </div>
    </motion.section>
  );
}
