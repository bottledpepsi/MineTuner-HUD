'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';

export const DOCS_NAV_ITEMS = [
  { href: '/docs', label: 'Overview' },
  { href: '/docs/usage', label: 'Usage' },
  { href: '/docs/stats', label: 'Stats' },
  { href: '/docs/template', label: 'Template mode' },
  { href: '/docs/config', label: 'Config schema' },
  { href: '/docs/sensors', label: 'Hardware sensors' },
  { href: '/docs/architecture', label: 'Architecture' },
  { href: '/docs/building', label: 'Building' },
] as const;

export function DocsSidebar() {
  const pathname = usePathname();

  return (
    <>
      {/* Mobile horizontal link bar */}
      <nav
        aria-label="Documentation"
        className="mb-6 flex gap-4 overflow-x-auto border-b border-hairline pb-3 lg:hidden"
      >
        {DOCS_NAV_ITEMS.map((item) => {
          const active = pathname === item.href;
          return (
            <Link
              key={item.href}
              href={item.href}
              aria-current={active ? 'page' : undefined}
              className={`shrink-0 whitespace-nowrap text-sm transition-colors ${
                active
                  ? 'font-medium text-accent'
                  : 'text-ink-muted hover:text-ink'
              }`}
            >
              {item.label}
            </Link>
          );
        })}
      </nav>

      {/* Desktop sticky sidebar */}
      <aside className="hidden lg:block lg:w-52 lg:shrink-0">
        <nav aria-label="Documentation" className="sticky top-22 space-y-0.5">
          <p className="mb-2.5 px-2.5 font-display text-xs font-semibold tracking-wide text-ink-subtle uppercase">
            Documentation
          </p>
          {DOCS_NAV_ITEMS.map((item) => {
            const active = pathname === item.href;
            return (
              <Link
                key={item.href}
                href={item.href}
                aria-current={active ? 'page' : undefined}
                className={`block rounded-md px-2.5 py-1.5 text-sm transition-colors ${
                  active
                    ? 'bg-surface-alt font-medium text-accent'
                    : 'text-ink-muted hover:bg-hover-wash hover:text-ink'
                }`}
              >
                {item.label}
              </Link>
            );
          })}
          <div className="mt-5 border-t border-hairline pt-4">
            <Link
              href="/"
              className="block rounded-md px-2.5 py-1.5 text-xs text-ink-subtle transition-colors hover:text-ink"
            >
              Back to MineTuner
            </Link>
          </div>
        </nav>
      </aside>
    </>
  );
}
