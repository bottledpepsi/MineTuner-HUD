import type { ReactNode } from 'react';
import { SiteHeader } from '@/components/SiteHeader';
import { SiteFooter } from '@/components/SiteFooter';
import { DocsSidebar } from '@/components/DocsSidebar';

export default function DocsLayout({ children }: { children: ReactNode }) {
  return (
    <div className="min-h-screen bg-canvas text-ink">
      <SiteHeader />
      <div className="mx-auto flex max-w-[1200px] flex-col px-6 py-10 lg:flex-row lg:gap-12 lg:py-12">
        <DocsSidebar />
        <main className="min-w-0 flex-1">
          <article className="max-w-[78ch] space-y-9">{children}</article>
        </main>
      </div>
      <SiteFooter />
    </div>
  );
}
