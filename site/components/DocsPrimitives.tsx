import type { ReactNode } from 'react';

export function DocsHeader({
  title,
  summary,
}: {
  title: string;
  summary: string;
}) {
  return (
    <header className="pb-1">
      <h1
        className="font-display font-bold tracking-tight text-ink"
        style={{ fontSize: 'clamp(1.75rem, 3vw, 2.35rem)', lineHeight: 1.12 }}
      >
        {title}
      </h1>
      <p className="mt-3 max-w-[66ch] text-[15px] leading-relaxed text-ink-muted">
        {summary}
      </p>
    </header>
  );
}

export function DocsSection({
  id,
  title,
  children,
}: {
  id?: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <section id={id} className="scroll-mt-20 border-t border-hairline pt-8">
      <h2 className="font-display text-xl font-semibold tracking-tight text-ink">
        {title}
      </h2>
      <div className="mt-3 space-y-3.5 text-[15px] leading-[1.7] text-ink-secondary">
        {children}
      </div>
    </section>
  );
}

export function DocsCodeBlock({
  code,
  caption,
}: {
  code: string;
  caption?: string;
}) {
  return (
    <figure className="my-4">
      {caption && (
        <figcaption className="mb-1.5 font-mono text-xs text-ink-subtle">
          {caption}
        </figcaption>
      )}
      <pre className="overflow-x-auto rounded-lg border border-hairline bg-surface-well p-4 font-mono text-[13px] leading-relaxed text-ink">
        <code>{code}</code>
      </pre>
    </figure>
  );
}

export function DocsCallout({ children }: { children: ReactNode }) {
  return (
    <aside className="my-4 rounded-lg border border-hairline bg-surface-alt px-4 py-3 text-sm leading-relaxed text-ink-secondary">
      {children}
    </aside>
  );
}

export function DocsInlineCode({ children }: { children: ReactNode }) {
  return (
    <code className="rounded bg-surface-alt px-1.5 py-0.5 font-mono text-[13px] text-ink">
      {children}
    </code>
  );
}

export function DocsTable({
  headers,
  rows,
}: {
  headers: string[];
  rows: ReactNode[][];
}) {
  return (
    <div className="my-4 overflow-x-auto rounded-lg border border-hairline bg-surface">
      <table className="w-full border-collapse text-left text-sm">
        <thead>
          <tr className="border-b border-hairline bg-surface-alt text-xs font-medium text-ink-muted">
            {headers.map((header) => (
              <th key={header} className="px-4 py-2.5 whitespace-nowrap">
                {header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-hairline-soft">
          {rows.map((row, rowIdx) => (
            <tr key={rowIdx} className="align-top">
              {row.map((cell, cellIdx) => (
                <td key={cellIdx} className="px-4 py-2.5 leading-relaxed text-ink-secondary">
                  {cell}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
