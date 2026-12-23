'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { Moon, Sun } from 'lucide-react';

const NAV_ITEMS = [
  { href: '#studio', label: 'Studio' },
  { href: '#features', label: 'Features' },
  { href: '#template', label: 'Template' },
  { href: '#stats', label: 'Stats' },
  { href: '#benchmark', label: 'Benchmark' },
  { href: '#install', label: 'Install' },
];

const THEME_STORAGE_KEY = 'minetuner-site-theme';
const THEME_TRANSITION_MS = 380;

export function SiteHeader() {
  const pathname = usePathname();
  const isDocs = pathname.startsWith('/docs');
  const [theme, setTheme] = useState<'dark' | 'light'>('dark');
  const transitionTimerRef = useRef<number | null>(null);

  // Sync saved theme preference on mount
  useEffect(() => {
    try {
      const saved = window.localStorage.getItem(THEME_STORAGE_KEY);
      if (saved === 'light' || saved === 'dark') {
        document.documentElement.classList.toggle('light', saved === 'light');
        // Defer state update to next animation frame to avoid synchronous effect setState
        const raf = window.requestAnimationFrame(() => setTheme(saved));
        return () => window.cancelAnimationFrame(raf);
      }
    } catch {
      // Ignore storage access errors
    }
  }, []);

  useEffect(() => {
    return () => {
      if (transitionTimerRef.current !== null) {
        window.clearTimeout(transitionTimerRef.current);
      }
    };
  }, []);

  const toggleTheme = () => {
    const next = theme === 'dark' ? 'light' : 'dark';
    const root = document.documentElement;

    root.classList.add('theme-transitioning');
    if (transitionTimerRef.current !== null) {
      window.clearTimeout(transitionTimerRef.current);
    }

    setTheme(next);
    root.classList.toggle('light', next === 'light');

    transitionTimerRef.current = window.setTimeout(() => {
      root.classList.remove('theme-transitioning');
      transitionTimerRef.current = null;
    }, THEME_TRANSITION_MS);

    try {
      window.localStorage.setItem(THEME_STORAGE_KEY, next);
    } catch {
      // Ignore storage access errors
    }
  };

  return (
    <header
      style={{ backgroundColor: 'var(--mt-header-bg)' }}
      className="sticky top-0 z-40 border-b border-hairline backdrop-blur-md"
    >
      <div className="mx-auto flex h-14 max-w-[1200px] items-center justify-between gap-4 px-6">
        <Link
          href={isDocs ? '/' : '#top'}
          className="font-display text-sm font-bold tracking-tight text-ink whitespace-nowrap shrink-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
        >
          MineTuner HUD
        </Link>

        <nav
          aria-label="Page sections"
          className="hidden md:flex items-center gap-6 text-sm text-ink-muted"
        >
          {NAV_ITEMS.map((item) => (
            <Link
              key={item.href}
              href={isDocs ? `/${item.href}` : item.href}
              className="whitespace-nowrap shrink-0 transition-colors duration-150 hover:text-ink focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
            >
              {item.label}
            </Link>
          ))}
          <Link
            href="/docs"
            className={`whitespace-nowrap shrink-0 transition-colors duration-150 hover:text-ink focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent ${
              isDocs ? 'font-medium text-ink' : ''
            }`}
          >
            Docs
          </Link>
        </nav>

        <button
          type="button"
          data-testid="site-theme-toggle"
          onClick={toggleTheme}
          aria-label={`Switch to ${theme === 'dark' ? 'light' : 'dark'} theme`}
          aria-pressed={theme === 'light'}
          className="inline-flex h-8 shrink-0 items-center gap-1.5 rounded-md border border-hairline-strong bg-surface px-2.5 text-xs font-medium text-ink-secondary whitespace-nowrap transition-colors duration-200 hover:bg-hover-wash hover:text-ink focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
        >
          <span className="relative h-3.5 w-3.5">
            <Sun
              aria-hidden="true"
              className={`absolute inset-0 h-3.5 w-3.5 transition-all duration-300 ease-out ${
                theme === 'dark'
                  ? 'rotate-0 scale-100 opacity-100'
                  : 'rotate-90 scale-0 opacity-0'
              }`}
            />
            <Moon
              aria-hidden="true"
              className={`absolute inset-0 h-3.5 w-3.5 transition-all duration-300 ease-out ${
                theme === 'light'
                  ? 'rotate-0 scale-100 opacity-100'
                  : '-rotate-90 scale-0 opacity-0'
              }`}
            />
          </span>
          <span>{theme === 'dark' ? 'Light' : 'Dark'}</span>
        </button>
      </div>
    </header>
  );
}
