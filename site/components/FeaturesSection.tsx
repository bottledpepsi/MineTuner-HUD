'use client';

import Link from 'next/link';
import { motion } from 'motion/react';
import { REPO_LINKS } from '@/lib/minetuner-data';

const CAPABILITIES = [
  {
    title: 'Drag lists anywhere',
    body: 'Press H to open the editor. Drag stat lists to any corner and align them with center snap guides.',
  },
  {
    title: 'Reusable themes',
    body: 'Switch between Classic, Minimal, and High Contrast, or save a custom theme to apply globally.',
  },
  {
    title: 'Live graphs and colors',
    body: 'Plot FPS, frametime, TPS, ping, or memory as sparklines colored by your own threshold values.',
  },
  {
    title: 'Optional GPU stats',
    body: 'Read temperature, clock, usage, and VRAM with no extra software, or fall back to LibreHardwareMonitor. This feature is off by default.',
  },
];

export function FeaturesSection() {
  return (
    <section
      id="features"
      className="scroll-mt-16 border-b border-hairline py-12 md:py-14"
    >
      <div className="mx-auto max-w-[1200px] px-6">
        <div className="flex flex-col gap-2 sm:flex-row sm:items-baseline sm:justify-between">
          <h2
            className="font-display font-bold text-ink"
            style={{ fontSize: 'clamp(1.5rem, 2.5vw, 2rem)', textWrap: 'balance' }}
          >
            Features
          </h2>
          <Link
            href={REPO_LINKS.docsArchitecture}
            className="text-sm font-medium text-accent whitespace-nowrap hover:underline"
          >
            How it works
          </Link>
        </div>

        <div className="mt-7 grid grid-cols-1 gap-x-8 gap-y-6 border-t border-hairline pt-6 sm:grid-cols-2 lg:grid-cols-4">
          {CAPABILITIES.map((item, idx) => (
            <motion.div
              key={item.title}
              initial={{ opacity: 0, y: 8 }}
              whileInView={{ opacity: 1, y: 0 }}
              viewport={{ once: true, amount: 0.2 }}
              transition={{ duration: 0.28, delay: idx * 0.04, ease: [0.16, 1, 0.3, 1] }}
            >
              <h3 className="font-display text-base font-semibold text-ink">
                {item.title}
              </h3>
              <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">
                {item.body}
              </p>
            </motion.div>
          ))}
        </div>
      </div>
    </section>
  );
}
