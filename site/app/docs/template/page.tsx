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
  title: 'Template mode | MineTuner HUD',
  description: 'Parser grammar, modifiers, escaping, and caching rules for TemplateEngine.java.',
};

const GRAMMAR = `line      := (literal | token)*
token     := "{" body "}"
body      := name (":" modifiers)?
modifiers := modifier ("," modifier)*
modifier  := decimals | "graph=" bool | "color=" hexcolor
decimals  := [0-9]+                  (0 to 6 inclusive)
hexcolor  := "#" (hex{3} | hex{6})
bool      := "true" | "false"`;

export default function TemplateDocsPage() {
  return (
    <>
      <DocsHeader
        title="Template mode"
        summary="TemplateEngine.java parses custom text lines with interpolated stat tokens. Each list caches its parsed tokens and renders them every frame."
      />

      <DocsSection id="grammar" title="Token grammar">
        <DocsCodeBlock code={GRAMMAR} caption="hud/TemplateEngine.java" />
        <p>
          Token names match case-insensitively against{' '}
          <DocsInlineCode>StatRegistry.byToken()</DocsInlineCode> after lowercasing with{' '}
          <DocsInlineCode>Locale.ROOT</DocsInlineCode>. Spaces around modifiers are trimmed before
          parsing. Find every token name on the{' '}
          <Link href="/docs/stats" className="text-accent hover:underline">
            Stats
          </Link>{' '}
          page.
        </p>
      </DocsSection>

      <DocsSection id="escaping" title="Escaping braces">
        <DocsTable
          headers={['Input', 'Output']}
          rows={[
            [<DocsInlineCode key="o">{'{{'}</DocsInlineCode>, 'Literal opening brace {.'],
            [<DocsInlineCode key="c">{'}}'}</DocsInlineCode>, 'Literal closing brace }.'],
            ['Lone closing brace }', 'Passed through as literal }.'],
            ['Opening brace { with no closing }', 'The rest of the line prints as literal text.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="modifiers" title="Modifiers">
        <DocsTable
          headers={['Modifier', 'Behavior', 'Example']}
          rows={[
            [
              <DocsInlineCode key="d">:N</DocsInlineCode>,
              'Sets decimal places as a bare integer from 0 to 6. Valid only on stats where supportsDecimals() returns true.',
              <DocsInlineCode key="de">{'{tps:2}'}</DocsInlineCode>,
            ],
            [
              <DocsInlineCode key="g">graph=true</DocsInlineCode>,
              'Renders a rolling graph instead of text. Valid only on stats where supportsGraph() returns true. Put this token on its own line.',
              <DocsInlineCode key="ge">{'{fps:graph=true}'}</DocsInlineCode>,
            ],
            [
              <DocsInlineCode key="col">color=#RRGGBB</DocsInlineCode>,
              'Sets the text color for this token only. Three-digit hex expands automatically, so #5F5 becomes #55FF55.',
              <DocsInlineCode key="ce">{'{tps:color=#55FF55}'}</DocsInlineCode>,
            ],
          ]}
        />
        <p>
          Separate multiple modifiers with commas, such as{' '}
          <DocsInlineCode>{'{cpu:0,color=#FF5555}'}</DocsInlineCode>. Combining{' '}
          <DocsInlineCode>color=</DocsInlineCode> and <DocsInlineCode>graph=true</DocsInlineCode> is
          valid syntax, though the graph uses its own color mode.
        </p>
      </DocsSection>

      <DocsSection id="errors" title="Invalid tokens">
        <p>
          The parser never drops a bad token silently. When{' '}
          <DocsInlineCode>tryParseTokenBody</DocsInlineCode> returns null, the raw token text
          including braces stays in the line as literal text. The engine logs one warning per list
          and bad token body using <DocsInlineCode>WARNED_BAD_TOKENS</DocsInlineCode> so frames do
          not spam the log.
        </p>
        <DocsTable
          headers={['Input', 'Reason it fails']}
          rows={[
            [<DocsInlineCode key="e1">{'{}'}</DocsInlineCode>, 'Body is empty.'],
            [<DocsInlineCode key="e2">{'{tpss}'}</DocsInlineCode>, 'Token name is not in StatRegistry.byToken().'],
            [<DocsInlineCode key="e3">{'{tps:}'}</DocsInlineCode>, 'Colon has no modifiers after it.'],
            [<DocsInlineCode key="e4">{'{tps:1,,graph=true}'}</DocsInlineCode>, 'Empty modifier between commas.'],
            [<DocsInlineCode key="e5">{'{tps:abc}'}</DocsInlineCode>, 'Bare modifier is not an integer.'],
            [<DocsInlineCode key="e6">{'{tps:99}'}</DocsInlineCode>, 'Decimal count is outside 0 to 6.'],
            [<DocsInlineCode key="e7">{'{entities:2}'}</DocsInlineCode>, 'Stat does not support decimals.'],
            [<DocsInlineCode key="e8">{'{biome:graph=true}'}</DocsInlineCode>, 'Stat does not support graphs.'],
            [<DocsInlineCode key="e9">{'{tps:graph=maybe}'}</DocsInlineCode>, 'graph= requires true or false.'],
            [<DocsInlineCode key="e10">{'{tps:color=notahex}'}</DocsInlineCode>, 'Color does not match 3 or 6 hex digits.'],
            [<DocsInlineCode key="e11">{'{tps:unknownkey=1}'}</DocsInlineCode>, 'Modifier key is not graph or color.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="rendering" title="Rendering and caching">
        <p>
          The HUD calls <DocsInlineCode>renderRuns(tokens, baseColor)</DocsInlineCode>. It walks the
          token list and joins adjacent text that shares a color into one{' '}
          <DocsInlineCode>ColoredRun</DocsInlineCode>. A line with no color overrides renders as a
          single run.
        </p>
        <p>
          Stat tokens call <DocsInlineCode>rawValue(decimals)</DocsInlineCode> rather than{' '}
          <DocsInlineCode>format()</DocsInlineCode> because template lines supply their own
          labels. If a stat returns a leading label prefix, the renderer strips it.
        </p>
        <p>
          <DocsInlineCode>getParsedLines(cfg)</DocsInlineCode> joins{' '}
          <DocsInlineCode>cfg.templateLines</DocsInlineCode> with a NUL separator and compares the
          string to the cached value for that list ID. Parsing runs only when the text changes.
          Deleting a list calls <DocsInlineCode>invalidate(listId)</DocsInlineCode> to remove both
          the parse cache and the warned token set.
        </p>
      </DocsSection>
    </>
  );
}
