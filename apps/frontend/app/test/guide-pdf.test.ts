/** @jest-environment node */
import { PDFDocument } from 'pdf-lib'
import { IGuideAccess, guideChapters, visibleGuideChapters } from '../components/Guide/guideContent'
import { createGuidePdf } from '../components/Guide/guidePdf'

const admin: IGuideAccess = { signedIn: true, write: true, super: false, admin: true }
test('chapter and article addresses are unique and every article has usable instructions', () => {
  expect(new Set(guideChapters.map((chapter) => chapter.slug)).size).toBe(guideChapters.length)
  for (const chapter of guideChapters) {
    expect(new Set(chapter.articles.map((article) => article.id)).size).toBe(
      chapter.articles.length
    )
    expect(chapter.articles.every((article) => article.steps.length > 0 && !!article.result)).toBe(
      true
    )
  }
})
test('all access variants generate readable multipage PDFs including Norwegian characters', async () => {
  for (const [label, access] of [
    ['Ikke innlogget', { signedIn: false, write: false, super: false, admin: false }],
    ['Innlogget med lesetilgang', { ...admin, write: false, admin: false }],
    ['Bruker med skrivetilgang', { ...admin, admin: false }],
    ['Super (tilgangsrolle)', { ...admin, admin: false, super: true }],
    ['Administrator', admin],
  ] as [string, IGuideAccess][]) {
    const bytes = await createGuidePdf(
      visibleGuideChapters(access),
      label,
      'https://catalog.example.invalid'
    )
    const document = await PDFDocument.load(bytes)
    expect(document.getPageCount()).toBeGreaterThanOrEqual(5)
    expect(document.getTitle()).toBe('Brukerveiledning - Behandlingskatalogen')
    expect(document.getSubject()).toContain(label)
    expect(document.getPages().every((page) => page.getWidth() === 595.28)).toBe(true)
    if (process.env.BK_GUIDE_PDF_OUTPUT) {
      const { mkdir, writeFile } = await import('node:fs/promises')
      const { join } = await import('node:path')
      await mkdir(process.env.BK_GUIDE_PDF_OUTPUT, { recursive: true })
      await writeFile(
        join(
          process.env.BK_GUIDE_PDF_OUTPUT,
          label === 'Administrator'
            ? 'veileder-admin.pdf'
            : label === 'Ikke innlogget'
              ? 'veileder-offentlig.pdf'
              : 'veileder-' + label.split(' ')[0] + '.pdf'
        ),
        bytes
      )
    }
  }
})

test('guide covers the main menu and keeps administration out of reader exports', () => {
  expect(guideChapters.map((chapter) => chapter.slug)).toEqual([
    'kom-i-gang',
    'min-side',
    'systemer',
    'behandlinger',
    'opplysninger-og-dokumenter',
    'eksterne-virksomheter',
    'kommunen-som-databehandler',
    'begrepskatalogen',
    'oversikt-og-kvalitet',
    'administrasjon',
    'begreper-og-sporsmal',
  ])
  const reader = visibleGuideChapters({ ...admin, write: false, admin: false })
  expect(reader.some((chapter) => chapter.slug === 'administrasjon')).toBe(false)
  expect(
    reader
      .flatMap((chapter) => chapter.articles)
      .every((article) => ['public', 'signedIn'].includes(article.access))
  ).toBe(true)
})
test('PDF supports a table of contents spanning several pages', async () => {
  const chapters = Array.from({ length: 80 }, (_, index) => ({
    slug: 'chapter-' + index,
    title: 'Kapittel ' + index + ' med utfyllende overskrift',
    summary: 'Et kapittel for å kontrollere sideinndeling.',
    updated: '2026-12-22',
    access: 'public' as const,
    articles: [],
  }))
  const bytes = await createGuidePdf(
    chapters,
    'Kontroll av lang innholdsfortegnelse',
    'https://catalog.example.invalid'
  )
  const pdf = await PDFDocument.load(bytes)
  expect(pdf.getPageCount()).toBeGreaterThan(83)
  if (process.env.BK_GUIDE_PDF_OUTPUT) {
    const { writeFile } = await import('node:fs/promises')
    const { join } = await import('node:path')
    await writeFile(
      join(process.env.BK_GUIDE_PDF_OUTPUT, 'veileder-lang-innholdsfortegnelse.pdf'),
      bytes
    )
  }
})
