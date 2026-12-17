/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import React, { Suspense, lazy } from 'react';
import { BrowserRouter as Router, Routes, Route } from 'react-router-dom';
import { Navbar } from '@/components/Navbar';
import { Footer } from '@/components/Footer';
import { VideoBackground } from '@/components/VideoBackground';

// 路由按需懒加载，显著减小首屏 JS 体积
const Home = lazy(() => import('@/pages/Home'));
const Login = lazy(() => import('@/pages/Login'));
const Register = lazy(() => import('@/pages/Register'));
const Chat = lazy(() => import('@/pages/Chat'));
const AgentStudio = lazy(() => import('@/pages/AgentStudio'));
const StudyDashboard = lazy(() => import('@/pages/study/Dashboard'));
const StudyPlan = lazy(() => import('@/pages/study/Plan'));
const KnowledgeBase = lazy(() => import('@/pages/study/Knowledge'));
const Exercise = lazy(() => import('@/pages/study/Exercise'));
const UserProfile = lazy(() => import('@/pages/user/Profile'));
const Collection = lazy(() => import('@/pages/user/Collection'));
const History = lazy(() => import('@/pages/user/History'));
const ErrorBook = lazy(() => import('@/pages/user/ErrorBook'));

function PageFallback() {
  return (
    <div className="flex-1 flex items-center justify-center min-h-[60vh]">
      <div className="w-6 h-6 border-2 border-black/20 dark:border-white/25 border-t-black dark:border-t-white rounded-full animate-spin" />
    </div>
  );
}

export default function App() {
  return (
    <Router>
      <div className="min-h-screen flex flex-col relative">
        <VideoBackground />
        <Navbar />

        <main className="flex-1 flex flex-col pt-[80px]">
          <Suspense fallback={<PageFallback />}>
            <Routes>
              <Route path="/" element={<Home />} />
              <Route path="/login" element={<Login />} />
              <Route path="/register" element={<Register />} />
              <Route path="/chat" element={<Chat />} />
              <Route path="/agent/studio" element={<AgentStudio />} />

              <Route path="/study" element={<StudyDashboard />} />
              <Route path="/study/plan" element={<StudyPlan />} />
              <Route path="/study/knowledge" element={<KnowledgeBase />} />
              <Route path="/study/exercise" element={<Exercise />} />

              <Route path="/user" element={<UserProfile />} />
              <Route path="/user/collection" element={<Collection />} />
              <Route path="/user/history" element={<History />} />
              <Route path="/user/errorbook" element={<ErrorBook />} />
            </Routes>
          </Suspense>
        </main>

        <Footer />
      </div>
    </Router>
  );
}
