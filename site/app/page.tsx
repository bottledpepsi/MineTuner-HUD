import { SiteHeader } from '@/components/SiteHeader';
import { HeroStudio } from '@/components/HeroStudio';
import { FeaturesSection } from '@/components/FeaturesSection';
import { TemplatePlayground } from '@/components/TemplatePlayground';
import { StatCatalog } from '@/components/StatCatalog';
import { BenchmarkAndInstall } from '@/components/BenchmarkAndInstall';
import { SiteFooter } from '@/components/SiteFooter';

export default function HomePage() {
  return (
    <div className="min-h-screen bg-canvas text-ink">
      <SiteHeader />
      <main>
        <HeroStudio />
        <FeaturesSection />
        <TemplatePlayground />
        <StatCatalog />
        <BenchmarkAndInstall />
      </main>
      <SiteFooter />
    </div>
  );
}
