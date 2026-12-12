/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { BrowserRouter as Router, Routes, Route } from 'react-router-dom';
import { Navbar } from '@/components/Navbar';
import { Footer } from '@/components/Footer';
import { VideoBackground } from '@/components/VideoBackground';

// Pages (to be created)
import Home from '@/pages/Home';
import Login from '@/pages/Login';
import Register from '@/pages/Register';
import Chat from '@/pages/Chat';
import AgentStudio from '@/pages/AgentStudio';
import StudyDashboard from '@/pages/study/Dashboard';
import StudyPlan from '@/pages/study/Plan';
import KnowledgeBase from '@/pages/study/Knowledge';
import Exercise from '@/pages/study/Exercise';
import UserProfile from '@/pages/user/Profile';
import Collection from '@/pages/user/Collection';
import History from '@/pages/user/History';
import ErrorBook from '@/pages/user/ErrorBook';

export default function App() {
  return (
    <Router>
      <div className="min-h-screen flex flex-col relative">
        <VideoBackground />
        <Navbar />
        
        <main className="flex-1 flex flex-col pt-[80px]">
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
        </main>
        
        <Footer />
      </div>
    </Router>
  );
}

