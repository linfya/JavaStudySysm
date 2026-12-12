import React, { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ChevronDown, Moon, Sun } from 'lucide-react';
import { cn } from '@/lib/utils';
import {
  AUTH_CHANGE_EVENT,
  getCurrentUser,
  isAuthenticated,
  logout,
  type UserProfile,
} from '@/lib/api';

const THEME_STORAGE_KEY = 'theme';

type ThemeMode = 'light' | 'dark';

function getInitialTheme(): ThemeMode {
  if (typeof window === 'undefined') {
    return 'light';
  }

  const savedTheme = window.localStorage.getItem(THEME_STORAGE_KEY);
  if (savedTheme === 'dark' || savedTheme === 'light') {
    return savedTheme;
  }

  return document.documentElement.classList.contains('dark') ? 'dark' : 'light';
}

function getDisplayName(user: UserProfile | null) {
  return user?.nickname?.trim() || '用户';
}

export function Navbar() {
  const [scrolled, setScrolled] = useState(false);
  const [theme, setTheme] = useState<ThemeMode>(() => getInitialTheme());
  const [authVersion, setAuthVersion] = useState(0);
  const [user, setUser] = useState<UserProfile | null>(null);
  const [isUserLoading, setIsUserLoading] = useState(false);
  const location = useLocation();
  const navigate = useNavigate();

  const loggedIn = isAuthenticated();

  useEffect(() => {
    const handleScroll = () => {
      setScrolled(window.scrollY > 20);
    };

    handleScroll();
    window.addEventListener('scroll', handleScroll);

    return () => window.removeEventListener('scroll', handleScroll);
  }, []);

  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle('dark', theme === 'dark');
    window.localStorage.setItem(THEME_STORAGE_KEY, theme);
  }, [theme]);

  useEffect(() => {
    if (typeof window === 'undefined') {
      return;
    }

    const handleAuthChange = () => setAuthVersion((prev) => prev + 1);
    const handleStorage = (event: StorageEvent) => {
      if (event.key?.includes('java-study')) {
        setAuthVersion((prev) => prev + 1);
      }
    };

    window.addEventListener(AUTH_CHANGE_EVENT, handleAuthChange);
    window.addEventListener('storage', handleStorage);

    return () => {
      window.removeEventListener(AUTH_CHANGE_EVENT, handleAuthChange);
      window.removeEventListener('storage', handleStorage);
    };
  }, []);

  useEffect(() => {
    if (!loggedIn) {
      setUser(null);
      setIsUserLoading(false);
      return;
    }

    let cancelled = false;
    setIsUserLoading(true);

    void getCurrentUser()
      .then((result) => {
        if (!cancelled) {
          setUser(result);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setUser(null);
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsUserLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [loggedIn, authVersion]);

  const toggleTheme = () => {
    setTheme((prevTheme) => (prevTheme === 'dark' ? 'light' : 'dark'));
  };

  const handleLogout = async () => {
    await logout();
    setUser(null);
    navigate('/login', { replace: true });
  };

  const isDark = theme === 'dark';
  const navLinks = [
    { name: 'AI 对话', path: '/chat' },
    { name: '编排中心', path: '/agent/studio' },
    { name: '学习中心', path: '/study', hasDropdown: true },
    { name: '学习计划', path: '/study/plan' },
    { name: '练习题', path: '/study/exercise' },
    { name: '个人中心', path: '/user' },
  ];

  return (
    <header
      className={cn(
        'fixed top-0 left-0 right-0 z-50 transition-all duration-500 ease-smooth px-4 md:px-[120px] py-4',
        scrolled
          ? 'bg-white/70 dark:bg-black/45 backdrop-blur-xl border-b border-white/20 dark:border-white/10 shadow-sm dark:shadow-[0_10px_30px_rgba(0,0,0,0.2)]'
          : 'bg-transparent',
      )}
    >
      <div className="max-w-7xl mx-auto flex items-center justify-between gap-4">
        <Link
          to="/"
          className="font-ui font-semibold text-[24px] tracking-[-1.44px] text-black dark:text-white hover:opacity-80 transition-opacity"
        >
          JavaAgent
        </Link>

        <nav className="hidden md:flex items-center gap-8">
          {navLinks.map((link) => (
            <div key={link.path} className="relative group">
              <Link
                to={link.path}
                className={cn(
                  'flex items-center gap-1 font-ui font-medium text-[16px] tracking-[-0.2px] transition-all duration-300 ease-smooth',
                  location.pathname === link.path || location.pathname.startsWith(`${link.path}/`)
                    ? 'text-black dark:text-white'
                    : 'text-gray-text dark:text-white/65 hover:text-black dark:hover:text-white',
                )}
              >
                {link.name}
                {link.hasDropdown && (
                  <ChevronDown className="w-4 h-4 opacity-50 group-hover:opacity-100 transition-opacity" />
                )}
              </Link>
            </div>
          ))}
        </nav>

        <div className="flex items-center gap-3 md:gap-4">
          <button
            onClick={toggleTheme}
            className="w-10 h-10 rounded-full bg-black/5 dark:bg-white/10 hover:bg-black/10 dark:hover:bg-white/20 border border-black/5 dark:border-white/10 flex items-center justify-center text-black dark:text-white transition-colors duration-300"
            aria-label={isDark ? '切换为白天模式' : '切换为夜晚模式'}
            title={isDark ? '切换为白天模式' : '切换为夜晚模式'}
          >
            {isDark ? <Sun className="w-5 h-5" /> : <Moon className="w-5 h-5" />}
          </button>

          {!loggedIn ? (
            <>
              <Link
                to="/register"
                className="hidden sm:flex w-[82px] h-10 items-center justify-center font-ui font-medium text-[15px] text-black dark:text-white hover:bg-black/5 dark:hover:bg-white/10 rounded-md transition-colors duration-300"
              >
                Sign Up
              </Link>
              <Link
                to="/login"
                className="w-[101px] h-10 flex items-center justify-center font-ui font-medium text-[15px] text-white dark:text-black bg-black dark:bg-white rounded-md hover:bg-black/90 dark:hover:bg-white/90 hover:shadow-md hover:-translate-y-[1px] transition-all duration-300 ease-smooth"
              >
                Log In
              </Link>
            </>
          ) : (
            <div className="flex items-center gap-3 md:gap-4">
              <Link to="/user" className="flex items-center gap-2 hover:opacity-80 transition-opacity min-w-0">
                <div className="w-8 h-8 rounded-full bg-gray-200 dark:bg-white/15 overflow-hidden flex items-center justify-center shrink-0">
                  {user?.avatarUrl ? (
                    <img
                      src={user.avatarUrl}
                      alt={getDisplayName(user)}
                      className="w-full h-full object-cover"
                      referrerPolicy="no-referrer"
                    />
                  ) : (
                    <span className="font-ui text-[13px] font-semibold text-black dark:text-white">
                      {getDisplayName(user).slice(0, 1).toUpperCase()}
                    </span>
                  )}
                </div>
                <span className="hidden sm:inline font-ui font-medium text-[15px] text-black dark:text-white truncate max-w-[120px]">
                  {isUserLoading && !user ? '加载中...' : getDisplayName(user)}
                </span>
              </Link>
            </div>
          )}
        </div>
      </div>
    </header>
  );
}
