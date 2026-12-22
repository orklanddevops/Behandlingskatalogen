'use client'

import { DownloadIcon } from '@navikt/aksel-icons'
import {
  Alert,
  BodyLong,
  BodyShort,
  Button,
  Heading,
  Link,
  List,
  Loader,
  Select,
  TextField,
} from '@navikt/ds-react'
import NextLink from 'next/link'
import { useContext, useEffect, useState } from 'react'
import { UserContext } from '@/provider/userProvider'
import { GuidePreferences } from './GuidePreferences'
import {
  IGuideAccess,
  IGuideChapter,
  guideUpdated,
  previousGuideUrl,
  searchGuide,
  visibleGuideChapters,
} from './guideContent'

const previews: Record<string, { label: string; access: IGuideAccess }> = {
  PUBLIC: {
    label: 'Ikke innlogget',
    access: { signedIn: false, write: false, super: false, admin: false },
  },
  READ: {
    label: 'Innlogget med lesetilgang',
    access: { signedIn: true, write: false, super: false, admin: false },
  },
  WRITE: {
    label: 'Bruker med skrivetilgang',
    access: { signedIn: true, write: true, super: false, admin: false },
  },
  SUPER: {
    label: 'Super (tilgangsrolle)',
    access: { signedIn: true, write: true, super: true, admin: false },
  },
  ADMIN: {
    label: 'Administrator',
    access: { signedIn: true, write: true, super: false, admin: true },
  },
}
const formattedDate = (value: string) =>
  new Intl.DateTimeFormat('nb-NO', { dateStyle: 'long' }).format(new Date(value + 'T12:00:00'))

function ChapterLinks({
  chapters,
  selected,
  onSelect,
}: {
  chapters: IGuideChapter[]
  selected?: string
  onSelect: () => void
}) {
  return (
    <ul className='m-0 list-none space-y-3 p-0'>
      <li>
        <Link
          as={NextLink}
          href='/veileder'
          onClick={onSelect}
          aria-current={!selected ? 'page' : undefined}
        >
          Oversikt
        </Link>
      </li>
      {chapters.map((chapter) => (
        <li key={chapter.slug}>
          <Link
            as={NextLink}
            href={'/veileder/' + chapter.slug}
            onClick={onSelect}
            aria-current={selected === chapter.slug ? 'page' : undefined}
          >
            {chapter.title}
          </Link>
        </li>
      ))}
    </ul>
  )
}

export default function Guide({ chapterSlug }: { chapterSlug?: string }) {
  const user = useContext(UserContext)
  const loaded = user.isLoaded()
  const signedIn = loaded && user.isLoggedIn()
  const actual: IGuideAccess = {
    signedIn,
    write: signedIn && user.canWrite(),
    super: signedIn && user.isSuperUser(),
    admin: signedIn && user.isAdmin(),
  }
  const { preview, setPreview } = useContext(GuidePreferences)
  const [query, setQuery] = useState('')
  const [pdfBusy, setPdfBusy] = useState(false)
  const [pdfError, setPdfError] = useState('')
  const selectedPreview = actual.admin && preview !== 'OWN' ? previews[preview] : undefined
  const access = selectedPreview?.access ?? actual
  const accessLabel =
    selectedPreview?.label ??
    (access.admin
      ? 'Administrator'
      : access.super
        ? 'Super (tilgangsrolle)'
        : access.write
          ? 'Bruker med skrivetilgang'
          : access.signedIn
            ? 'Innlogget med lesetilgang'
            : 'Ikke innlogget')
  const chapters = visibleGuideChapters(access)
  const chapter = chapters.find((item) => item.slug === chapterSlug)
  const searching = !!query.trim()
  const hits = searchGuide(chapters, query)
  useEffect(() => {
    if (!loaded || searching) return
    const scrollToArticle = () => {
      let id: string
      try {
        id = decodeURIComponent(window.location.hash.slice(1))
      } catch {
        return
      }
      if (id) document.getElementById(id)?.scrollIntoView?.({ block: 'start' })
    }
    scrollToArticle()
    window.addEventListener('hashchange', scrollToArticle)
    return () => window.removeEventListener('hashchange', scrollToArticle)
  }, [loaded, searching, chapterSlug, access.signedIn, access.write, access.super, access.admin])
  const download = async () => {
    setPdfBusy(true)
    setPdfError('')
    try {
      const { createGuidePdf } = await import('./guidePdf')
      const bytes = await createGuidePdf(chapters, accessLabel, window.location.origin)
      const blob = new Blob([new Uint8Array(bytes)], { type: 'application/pdf' })
      const url = URL.createObjectURL(blob)
      try {
        const anchor = document.createElement('a')
        anchor.href = url
        anchor.download = 'behandlingskatalogen-brukerveiledning.pdf'
        document.body.appendChild(anchor)
        try {
          anchor.click()
        } finally {
          anchor.remove()
        }
      } finally {
        window.setTimeout(() => URL.revokeObjectURL(url), 60000)
      }
    } catch {
      setPdfError('Kunne ikke lage PDF-en. Prøv å laste ned på nytt.')
    } finally {
      setPdfBusy(false)
    }
  }
  return (
    <main className='max-w-6xl space-y-6'>
      <Heading level='1' size='xlarge'>
        Brukerveileder for Behandlingskatalogen
      </Heading>
      <BodyLong>
        Hjelp til å finne, registrere og holde informasjonen oppdatert i Orkland kommune.
      </BodyLong>
      {!loaded && <Loader size='small' title='Henter tilgang for veilederen' />}
      <BodyShort>
        Veiledningen er tilpasset din nåværende tilgang: <strong>{accessLabel}</strong>.
      </BodyShort>
      {actual.admin && (
        <Select
          label='Forhåndsvis veiledning som'
          value={preview}
          onChange={(event) => setPreview(event.target.value)}
          className='max-w-md'
        >
          <option value='OWN'>Min nåværende tilgang</option>
          {Object.entries(previews).map(([key, value]) => (
            <option key={key} value={key}>
              {value.label}
            </option>
          ))}
        </Select>
      )}
      {selectedPreview && (
        <Alert variant='info'>
          Forhåndsvisningen endrer bare veiledningen og PDF-en. Din faktiske tilgang og arbeidsmodus
          er uendret.
        </Alert>
      )}
      <div className='flex flex-wrap items-end gap-4'>
        <div className='min-w-0 flex-1'>
          <TextField
            type='text'
            role='searchbox'
            label='Hva trenger du hjelp med?'
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            description='Søk i kapitler og oppgaver som er tilgjengelige for valgt tilgang.'
          />
        </div>
        {searching && (
          <Button variant='secondary' onClick={() => setQuery('')}>
            Nullstill søk
          </Button>
        )}
        <Button
          variant='secondary'
          icon={<DownloadIcon aria-hidden />}
          loading={pdfBusy}
          disabled={!loaded}
          onClick={() => void download()}
        >
          Last ned som PDF
        </Button>
      </div>
      <BodyShort size='small'>
        PDF-en inneholder hele veiledningen for valgt tilgang, uavhengig av kapittel og søkeord.
      </BodyShort>
      {pdfError && <Alert variant='error'>{pdfError}</Alert>}
      <div className='grid items-start gap-8 lg:grid-cols-[15rem_minmax(0,1fr)]'>
        <aside className='min-w-0 lg:sticky lg:top-24'>
          <nav
            aria-label='Kapitler i brukerveilederen'
            className='hidden lg:block lg:max-h-[calc(100dvh-7rem)] lg:overflow-y-auto'
          >
            <Heading level='2' size='small' className='mb-4'>
              Innhold
            </Heading>
            <ChapterLinks
              chapters={chapters}
              selected={chapterSlug}
              onSelect={() => setQuery('')}
            />
          </nav>
          <details className='rounded-lg border border-[var(--ax-border-neutral-subtle)] p-4 lg:hidden'>
            <summary className='cursor-pointer font-semibold'>Innhold i brukerveilederen</summary>
            <nav aria-label='Kapitler i brukerveilederen på mobil' className='mt-4'>
              <ChapterLinks
                chapters={chapters}
                selected={chapterSlug}
                onSelect={() => setQuery('')}
              />
            </nav>
          </details>
        </aside>
        <div className='min-w-0 space-y-6'>
          {searching ? (
            <section aria-labelledby='guide-search-heading' className='space-y-4'>
              <Heading level='2' size='large' id='guide-search-heading'>
                Søkeresultater
              </Heading>
              <BodyShort role='status'>{hits.length} treff i veiledningen.</BodyShort>
              {!hits.length && (
                <Alert variant='info'>
                  Ingen treff. Prøv et annet søkeord eller nullstill søket.
                </Alert>
              )}
              <ul className='m-0 list-none space-y-6 p-0'>
                {hits.map(({ chapter: found, article }) => (
                  <li key={found.slug + article.id} className='space-y-2'>
                    <Heading level='3' size='small'>
                      <Link
                        as={NextLink}
                        href={'/veileder/' + found.slug + '#' + article.id}
                        onClick={() => setQuery('')}
                      >
                        {article.title}
                      </Link>
                    </Heading>
                    <BodyShort size='small'>{found.title}</BodyShort>
                    <BodyLong>{article.introduction}</BodyLong>
                  </li>
                ))}
              </ul>
            </section>
          ) : chapterSlug ? (
            chapter ? (
              <>
                <section className='space-y-4'>
                  <Heading level='2' size='large'>
                    {chapter.title}
                  </Heading>
                  <BodyLong>{chapter.summary}</BodyLong>
                  <BodyShort size='small'>
                    Sist oppdatert:{' '}
                    <time dateTime={chapter.updated}>{formattedDate(chapter.updated)}</time>
                  </BodyShort>
                  <nav aria-label='På denne siden'>
                    <List>
                      {chapter.articles.map((article) => (
                        <List.Item key={article.id}>
                          <Link href={'#' + article.id}>{article.title}</Link>
                        </List.Item>
                      ))}
                    </List>
                  </nav>
                </section>
                {chapter.articles.map((article) => (
                  <section
                    key={article.id}
                    id={article.id}
                    aria-labelledby={article.id + '-heading'}
                    className='scroll-mt-24 space-y-4 border-t border-[var(--ax-border-neutral-subtle)] pt-6'
                  >
                    <Heading level='3' size='medium' id={article.id + '-heading'}>
                      {article.title}
                    </Heading>
                    <BodyLong>{article.introduction}</BodyLong>
                    <List as='ol'>
                      {article.steps.map((step) => (
                        <List.Item key={step}>{step}</List.Item>
                      ))}
                    </List>
                    <BodyLong>
                      <strong>Etterpå: </strong>
                      {article.result}
                    </BodyLong>
                    {article.notes && (
                      <div className='space-y-3 rounded-lg bg-[var(--ax-bg-neutral-soft)] p-4'>
                        {article.notes.map((note) => (
                          <BodyLong key={note}>{note}</BodyLong>
                        ))}
                      </div>
                    )}
                  </section>
                ))}
                <Link as={NextLink} href='/veileder'>
                  Tilbake til oversikten
                </Link>
              </>
            ) : (
              <Alert variant='info'>
                Dette kapittelet er ikke tilgjengelig for valgt tilgang. Logg inn hvis du trenger
                personlig veiledning, eller velg en annen forhåndsvisning hvis du er administrator.{' '}
                <Link as={NextLink} href='/veileder'>
                  Åpne oversikten
                </Link>
              </Alert>
            )
          ) : (
            <>
              <Heading level='2' size='large'>
                Hva vil du gjøre?
              </Heading>
              <ul className='m-0 grid list-none gap-4 p-0 sm:grid-cols-2'>
                {chapters.map((item) => (
                  <li
                    key={item.slug}
                    className='space-y-3 rounded-lg border border-[var(--ax-border-neutral-subtle)] p-5'
                  >
                    <Heading level='3' size='medium'>
                      <Link as={NextLink} href={'/veileder/' + item.slug}>
                        {item.title}
                      </Link>
                    </Heading>
                    <BodyLong>{item.summary}</BodyLong>
                    <BodyShort size='small'>
                      {item.articles.length} emner · Oppdatert {formattedDate(item.updated)}
                    </BodyShort>
                  </li>
                ))}
              </ul>
              {!access.signedIn && (
                <Alert variant='info'>
                  Logg inn for veiledning om Min side, Mine oppgaver og informasjon som krever
                  innlogging.
                </Alert>
              )}
              <BodyShort size='small'>
                Sist oppdatert: <time dateTime={guideUpdated}>{formattedDate(guideUpdated)}</time>
              </BodyShort>
            </>
          )}
          <section
            className='space-y-3 border-t border-[var(--ax-border-neutral-subtle)] pt-6'
            aria-labelledby='previous-guide-heading'
          >
            <Heading level='2' size='medium' id='previous-guide-heading'>
              Tidligere veiledning og hjelp
            </Heading>
            <BodyLong>
              Den tidligere veiledningen er fortsatt tilgjengelig. Innhold og skjermbilder kan
              avvike fra dagens løsning.
            </BodyLong>
            <Link href={previousGuideUrl} target='_blank' rel='noopener noreferrer'>
              Fullstendig veiledning til Behandlingskatalogen (tidligere veiledning, åpnes i ny
              fane)
            </Link>
            <BodyLong>
              Kontakt systemansvarlig i Orkland kommune hvis du trenger hjelp med tilgang eller
              registreringer.
            </BodyLong>
          </section>
        </div>
      </div>
    </main>
  )
}
