import React, { useState, useRef, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { ChevronDown } from 'lucide-react';
import { cn } from '@/lib/utils';

interface CustomSelectProps {
  value: string;
  onChange: (value: string) => void;
  options: string[];
  className?: string;
  dropdownClassName?: string;
}

export function CustomSelect({ value, onChange, options, className, dropdownClassName }: CustomSelectProps) {
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setIsOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  return (
    <div className="relative z-[80]" ref={containerRef}>
      <button
        type="button"
        onClick={() => setIsOpen(!isOpen)}
        className={cn(
          "flex items-center justify-between w-full bg-white/40 dark:bg-black/40 backdrop-blur-md border border-white/40 dark:border-white/10 shadow-sm rounded-[10px] px-3 py-2.5 font-sans text-[14px] text-black dark:text-white outline-none transition-all duration-300 ease-smooth hover:bg-white/50 dark:hover:bg-black/60",
          isOpen && "bg-white/60 dark:bg-black/60 border-white/60 dark:border-white/20 shadow-md",
          className
        )}
      >
        <span className="truncate">{value}</span>
        <ChevronDown className={cn("w-4 h-4 text-gray-text dark:text-white/60 transition-transform duration-300", isOpen && "rotate-180")} />
      </button>

      <AnimatePresence>
        {isOpen && (
          <motion.div
            initial={{ opacity: 0, y: 4, filter: 'blur(4px)' }}
            animate={{ opacity: 1, y: 0, filter: 'blur(0px)' }}
            exit={{ opacity: 0, y: 4, filter: 'blur(4px)' }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            className={cn(
              "absolute z-[90] top-full left-0 right-0 mt-1 glass-panel rounded-[12px] p-1 overflow-hidden shadow-xl border-white/40 dark:border-white/10",
              dropdownClassName
            )}
          >
            <div className="max-h-[240px] overflow-y-auto custom-scrollbar flex flex-col gap-0.5">
              {options.map((option) => (
                <button
                  key={option}
                  type="button"
                  onClick={() => {
                    onChange(option);
                    setIsOpen(false);
                  }}
                  className={cn(
                    "w-full text-left px-3 py-2 rounded-[8px] font-sans text-[14px] transition-colors duration-200",
                    value === option 
                      ? "bg-black/5 dark:bg-white/10 text-black dark:text-white font-medium" 
                      : "text-gray-text dark:text-white/60 hover:bg-black/5 dark:hover:bg-white/10 hover:text-black dark:hover:text-white"
                  )}
                >
                  {option}
                </button>
              ))}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
