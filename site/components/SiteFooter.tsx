import Link from 'next/link';
import { MOD_META, REPO_LINKS } from '@/lib/minetuner-data';

export function SiteFooter() {
  return (
    <footer className="border-t border-hairline bg-footer">
      <div className="mx-auto flex max-w-[1200px] flex-col gap-6 px-6 py-10 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="font-display text-sm font-semibold text-ink">{MOD_META.name}</p>
          <p className="text-xs text-ink-subtle">By {MOD_META.author}</p>
        </div>

        <nav aria-label="Footer" className="flex flex-wrap items-center gap-x-6 gap-y-2 text-sm text-ink-muted">
          <a
            href={REPO_LINKS.homepage}
            target="_blank"
            rel="noreferrer"
            className="whitespace-nowrap transition-colors hover:text-ink"
          >
            Homepage
          </a>
          <a
            href={REPO_LINKS.github}
            target="_blank"
            rel="noreferrer"
            className="whitespace-nowrap transition-colors hover:text-ink"
          >
            GitHub
          </a>
          <Link
            href={REPO_LINKS.docs}
            className="whitespace-nowrap transition-colors hover:text-ink"
          >
            Documentation
          </Link>
          <a
            href={REPO_LINKS.modrinth}
            target="_blank"
            rel="noreferrer"
            className="whitespace-nowrap transition-colors hover:text-ink"
          >
            Modrinth
          </a>
          <a
            href={REPO_LINKS.curseforge}
            target="_blank"
            rel="noreferrer"
            className="whitespace-nowrap transition-colors hover:text-ink"
          >
            CurseForge
          </a>
          <a
            href={REPO_LINKS.license}
            target="_blank"
            rel="noreferrer"
            className="whitespace-nowrap transition-colors hover:text-ink"
          >
            License
          </a>
        </nav>
      </div>
    </footer>
  );
}
