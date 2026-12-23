'use client';

import { useEffect } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';

export function StaticRedirect({ to, label }: { to: string; label: string }) {
  const router = useRouter();

  useEffect(() => {
    router.replace(to);
  }, [router, to]);

  return (
    <div className="py-12">
      <h1 className="font-display text-2xl font-bold text-ink">Page moved</h1>
      <p className="mt-3 text-sm leading-relaxed text-ink-muted">
        Redirecting to{' '}
        <Link href={to} className="font-medium text-accent hover:underline">
          {label}
        </Link>
        .
      </p>
    </div>
  );
}
