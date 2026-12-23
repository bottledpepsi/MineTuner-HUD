import type { Metadata } from 'next';
import localFont from 'next/font/local';
import { Chakra_Petch, Manrope, JetBrains_Mono } from 'next/font/google';
import './globals.css';

const chakraPetch = Chakra_Petch({
  subsets: ['latin'],
  weight: ['500', '600', '700'],
  variable: '--font-chakra-petch',
  display: 'swap',
});

const manrope = Manrope({
  subsets: ['latin'],
  weight: ['400', '500', '600', '700'],
  variable: '--font-manrope',
  display: 'swap',
});

const jetbrainsMono = JetBrains_Mono({
  subsets: ['latin'],
  weight: ['400', '500', '600'],
  variable: '--font-jetbrains-mono',
  display: 'swap',
});

const mojang = localFont({
  src: [
    {
      path: '../public/fonts/Mojang-Regular.ttf',
      weight: '400',
      style: 'normal',
    },
    {
      path: '../public/fonts/Mojang-Bold.ttf',
      weight: '700',
      style: 'normal',
    },
  ],
  variable: '--font-mc',
  display: 'swap',
});

export const metadata: Metadata = {
  title: 'MineTuner HUD',
  description:
    'Client-side HUD mod for Minecraft Fabric. Displays 52 stats in draggable lists with themes, custom template lines, and frame benchmarks.',
  openGraph: {
    title: 'MineTuner HUD',
    description:
      'Client-side HUD mod for Minecraft Fabric. Displays 52 stats in draggable lists with themes, custom template lines, and frame benchmarks.',
    type: 'website',
  },
  twitter: {
    card: 'summary_large_image',
    title: 'MineTuner HUD',
    description:
      'Client-side HUD mod for Minecraft Fabric. Displays 52 stats in draggable lists with themes, custom template lines, and frame benchmarks.',
  },
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html
      lang="en"
      suppressHydrationWarning
      className={`${chakraPetch.variable} ${manrope.variable} ${jetbrainsMono.variable} ${mojang.variable}`}
    >
      <body className="font-sans antialiased bg-canvas text-ink" suppressHydrationWarning>
        {children}
      </body>
    </html>
  );
}
