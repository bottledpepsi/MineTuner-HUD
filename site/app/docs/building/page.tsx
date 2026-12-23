import type { Metadata } from 'next';
import Link from 'next/link';
import {
  DocsCodeBlock,
  DocsHeader,
  DocsInlineCode,
  DocsSection,
  DocsTable,
} from '@/components/DocsPrimitives';

export const metadata: Metadata = {
  title: 'Building | MineTuner HUD',
  description: 'Build MineTuner HUD locally, inspect pinned versions, and review CI checks.',
};

const BUILD_COMMANDS = `git clone https://github.com/bottledpepsi/MineTuner-HUD.git
cd MineTuner-HUD
./gradlew test
./gradlew build`;

export default function BuildingDocsPage() {
  return (
    <>
      <DocsHeader
        title="Building from source"
        summary="MineTuner HUD builds with Gradle and Fabric Loom using JDK 25. Compiled jars land in build/libs/."
      />

      <DocsSection id="local" title="Local build">
        <DocsCodeBlock code={BUILD_COMMANDS} caption="Shell" />
        <p>
          Gradle targets Java 25 and enables toolchain auto-detection and auto-download in{' '}
          <DocsInlineCode>gradle.properties</DocsInlineCode>. If Gradle starts on an older JDK, it
          can download JDK 25 automatically on the first build. A sources jar builds alongside the
          main mod jar.
        </p>
      </DocsSection>

      <DocsSection id="versions" title="Pinned versions">
        <p>
          These values come directly from <DocsInlineCode>gradle.properties</DocsInlineCode> for
          version 1.5.0.
        </p>
        <DocsTable
          headers={['Property', 'Value', 'Notes']}
          rows={[
            [<DocsInlineCode key="v1">mod_version</DocsInlineCode>, <DocsInlineCode key="vv1">1.5.0</DocsInlineCode>, 'Expanded into fabric.mod.json during processResources.'],
            [<DocsInlineCode key="v2">minecraft_version</DocsInlineCode>, <DocsInlineCode key="vv2">26.4.1</DocsInlineCode>, 'Compile and test target. fabric.mod.json allows >=26.3.'],
            [<DocsInlineCode key="v3">loader_version</DocsInlineCode>, <DocsInlineCode key="vv3">0.20.1</DocsInlineCode>, 'Compile target. fabric.mod.json requires >=0.19.5.'],
            [<DocsInlineCode key="v4">loom_version</DocsInlineCode>, <DocsInlineCode key="vv4">1.19-SNAPSHOT</DocsInlineCode>, 'Fabric Loom Gradle plugin.'],
            [<DocsInlineCode key="v5">fabric_api_version</DocsInlineCode>, <DocsInlineCode key="vv5">0.170.0+26.4.1</DocsInlineCode>, 'Fabric API dependency.'],
            [<DocsInlineCode key="v6">cloth_config_version</DocsInlineCode>, <DocsInlineCode key="vv6">26.1.170</DocsInlineCode>, 'Client implementation dependency. fabric.mod.json requires >=26.3.158.'],
            [<DocsInlineCode key="v7">modmenu_version</DocsInlineCode>, <DocsInlineCode key="vv7">22.0.0-rc.3</DocsInlineCode>, 'Compile-only dependency. Not bundled and not required at runtime.'],
          ]}
        />
        <p>
          Extra Maven repositories declared in <DocsInlineCode>build.gradle</DocsInlineCode> are{' '}
          <DocsInlineCode>https://maven.shedaniel.me/</DocsInlineCode> for Cloth Config and{' '}
          <DocsInlineCode>https://maven.terraformersmc.com/</DocsInlineCode> for ModMenu.
        </p>
      </DocsSection>

      <DocsSection id="ci" title="Continuous integration">
        <p>
          <DocsInlineCode>.github/workflows/build.yml</DocsInlineCode> runs on pushes to{' '}
          <DocsInlineCode>main</DocsInlineCode> or <DocsInlineCode>master</DocsInlineCode>, on pull
          requests into those branches, and on published releases. It defines three jobs:
        </p>
        <ul className="list-disc space-y-2 pl-5">
          <li>
            <strong>build.</strong> Validates the Gradle wrapper, sets up Microsoft JDK 25, runs{' '}
            <DocsInlineCode>./gradlew test</DocsInlineCode>, runs{' '}
            <DocsInlineCode>./gradlew build</DocsInlineCode>, runs the lizard complexity check
            capped at cyclomatic complexity 40 across <DocsInlineCode>src/main</DocsInlineCode> and{' '}
            <DocsInlineCode>src/client</DocsInlineCode>, and uploads the jar artifact.
          </li>
          <li>
            <strong>release.</strong> On tag pushes, downloads the built jar artifact and attaches
            it to the GitHub release.
          </li>
          <li>
            <strong>dependency-submission.</strong> Submits the Gradle dependency graph to GitHub.
          </li>
        </ul>
      </DocsSection>

      <DocsSection id="contributing" title="Contributing">
        <p>
          For a new stat, follow the checklist in{' '}
          <Link href="/docs/architecture#adding-a-stat" className="text-accent hover:underline">
            Architecture
          </Link>
          . For other changes, open an issue in the repository before sending a pull request.
        </p>
      </DocsSection>
    </>
  );
}
