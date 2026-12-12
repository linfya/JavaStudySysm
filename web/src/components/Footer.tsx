import React from 'react';
import { Link, useLocation } from 'react-router-dom';
import { motion } from 'framer-motion';

export function Footer() {
  const location = useLocation();
  const hiddenFooterRoutes = [
    '/chat',
    '/study',
    '/study/plan',
    '/study/knowledge',
    '/study/exercise',
    '/user',
    '/user/collection',
    '/user/history',
    '/user/errorbook',
  ];

  if (hiddenFooterRoutes.some((route) => location.pathname === route || location.pathname.startsWith(`${route}/`))) {
    return null;
  }

  return (
    <motion.footer
      initial={{ opacity: 0 }}
      whileInView={{ opacity: 1 }}
      viewport={{ once: true }}
      transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
      className="w-full px-[120px] py-8 mt-auto"
    >
      <div className="max-w-7xl mx-auto flex items-center justify-center border-t border-black/5 dark:border-white/10 pt-8 transition-colors duration-500">
        <div className="text-[14px] text-gray-text dark:text-white/60 font-sans transition-colors duration-500">
          © {new Date().getFullYear()} JavaAgent. All rights reserved.
        </div>
      </div>
    </motion.footer>
  );
}
