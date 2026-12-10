'use client'

import {
  Alert,
  BodyLong,
  BodyShort,
  Button,
  Heading,
  Link,
  Loader,
  TextField,
} from '@navikt/ds-react'
import axios from 'axios'
import { FormEvent, useContext, useEffect, useRef, useState } from 'react'
import { IConcept } from '@/api/ConceptApi'
import {
  IRemoteConcept,
  IRemoteConceptSearch,
  importRemoteConcept,
  previewRemoteConcept,
  searchRemoteConcepts,
} from '@/api/ConceptImportApi'
import { UserContext } from '@/provider/userProvider'
import RouteLink from '../../common/RouteLink'

const failureMessage = (failure: unknown) => {
  const status = axios.isAxiosError(failure) ? failure.response?.status : undefined
  if (status === 429)
    return 'Data.norge.no har begrenset antall oppslag. Vent et minutt før du prøver igjen.'
  if (status === 401 || status === 403)
    return 'Du trenger administratortilgang. Kontroller innloggingen.'
  if (status === 404) return 'Begrepet finnes ikke lenger hos data.norge.no.'
  if (status === 409) return 'Begrepet er allerede importert. Eksisterende innhold er beholdt.'
  return 'Kunne ikke fullføre oppslaget mot data.norge.no. Prøv igjen senere.'
}

export default function ConceptImportPage() {
  const user = useContext(UserContext)
  const admin = user.isAdmin()
  const [query, setQuery] = useState('')
  const [lastQuery, setLastQuery] = useState('')
  const [results, setResults] = useState<IRemoteConceptSearch | null>(null)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState('')
  const [selectedId, setSelectedId] = useState('')
  const [previewAttempt, setPreviewAttempt] = useState(0)
  const [preview, setPreview] = useState<IRemoteConcept | null>(null)
  const [previewLoading, setPreviewLoading] = useState(false)
  const [previewError, setPreviewError] = useState('')
  const [importing, setImporting] = useState(false)
  const [imported, setImported] = useState<IConcept | null>(null)
  const searchGeneration = useRef(0)

  useEffect(() => {
    if (!admin || !selectedId) return
    let active = true
    previewRemoteConcept(selectedId)
      .then((concept) => {
        if (active) setPreview(concept)
      })
      .catch((failure) => {
        if (active) setPreviewError(failureMessage(failure))
      })
      .finally(() => {
        if (active) setPreviewLoading(false)
      })
    return () => {
      active = false
    }
  }, [admin, selectedId, previewAttempt])

  const search = async (text: string, page = 0) => {
    if (!admin || importing) return
    if (text.trim().length < 3) {
      setError('Skriv minst tre tegn.')
      return
    }
    const generation = ++searchGeneration.current
    setSearching(true)
    setError('')
    setSelectedId('')
    setPreviewError('')
    setPreviewLoading(false)
    setPreview(null)
    setImported(null)
    try {
      const result = await searchRemoteConcepts(text.trim(), page)
      if (generation === searchGeneration.current) {
        setResults(result)
        setLastQuery(text.trim())
      }
    } catch (failure) {
      if (generation === searchGeneration.current) {
        setError(failureMessage(failure))
        setResults(null)
      }
    } finally {
      if (generation === searchGeneration.current) setSearching(false)
    }
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    void search(query)
  }
  const select = (id: string) => {
    setPreview(null)
    setPreviewError('')
    setImported(null)
    setPreviewLoading(true)
    setSelectedId(id)
    setPreviewAttempt((attempt) => attempt + 1)
  }
  const importDraft = async () => {
    if (!admin || !preview || importing) return
    setImporting(true)
    setPreviewError('')
    try {
      setImported(await importRemoteConcept(preview.id))
    } catch (failure) {
      setPreviewError(failureMessage(failure))
      if (axios.isAxiosError(failure) && failure.response?.status === 409) {
        try {
          setPreview(await previewRemoteConcept(preview.id))
        } catch {
          /* Keep the conflict message. */
        }
      }
    } finally {
      setImporting(false)
    }
  }

  if (!user.isLoaded()) return <Loader title='Henter brukerinformasjon' />
  if (!admin)
    return <Alert variant='info'>Denne siden er bare tilgjengelig for administratorer.</Alert>

  return (
    <main className='max-w-5xl space-y-6 p-6'>
      <RouteLink href='/admin/codelist'>Til administrering av kodeverk</RouteLink>
      <Heading size='xlarge' level='1'>
        Importer begreper fra data.norge.no
      </Heading>
      <BodyLong>
        Søk etter offentlige begreper, kontroller definisjon og utgiver, og importer ett begrep om
        gangen som utkast. Lokal begrepseier og revisjonsdato fylles inn ved gjennomgang.
      </BodyLong>
      <form
        onSubmit={submit}
        className='flex flex-wrap items-end gap-4'
        aria-label='Søk på data.norge.no'
      >
        <TextField
          label='Søkeord'
          description='Minst tre tegn. Bruk generelle fagord uten personopplysninger.'
          value={query}
          maxLength={250}
          onChange={(event) => setQuery(event.target.value)}
        />
        <Button type='submit' loading={searching} disabled={importing}>
          Søk på data.norge.no
        </Button>
      </form>
      {error && <Alert variant='error'>{error}</Alert>}
      {!searching && results && (
        <section aria-label='Søkeresultater fra data.norge.no' className='space-y-4'>
          <BodyShort role='status'>
            {results.total ? `${results.total} treff.` : 'Ingen begreper funnet.'}
          </BodyShort>
          <ul className='m-0 list-none divide-y p-0'>
            {results.hits.map((hit) => (
              <li key={hit.id} className='space-y-2 py-4'>
                <Heading level='2' size='small'>
                  {hit.name || 'Navn ikke oppgitt'}
                </Heading>
                <BodyShort>{hit.publisher || 'Utgiver ikke oppgitt'}</BodyShort>
                <BodyLong className='whitespace-pre-wrap'>
                  {hit.definition || 'Definisjon ikke oppgitt'}
                </BodyLong>
                <Button
                  variant='secondary'
                  size='small'
                  disabled={importing || (selectedId === hit.id && !previewError)}
                  onClick={() => select(hit.id)}
                  aria-label={`Forhåndsvis ${hit.name} fra ${hit.publisher}`}
                >
                  Forhåndsvis
                </Button>
              </li>
            ))}
          </ul>
          {results.pages > 1 && (
            <nav aria-label='Sider i eksternt begrepssøk' className='flex items-center gap-4'>
              <Button
                variant='secondary'
                disabled={importing || results.page === 0}
                onClick={() => search(lastQuery, results.page - 1)}
              >
                Forrige
              </Button>
              <span>
                Side {results.page + 1} av {results.pages}
              </span>
              <Button
                variant='secondary'
                disabled={importing || results.page + 1 >= results.pages}
                onClick={() => search(lastQuery, results.page + 1)}
              >
                Neste
              </Button>
            </nav>
          )}
        </section>
      )}
      {previewLoading && <Loader title='Henter forhåndsvisning' />}
      {previewError && <Alert variant='error'>{previewError}</Alert>}
      {preview && (
        <section
          className='space-y-5 rounded border border-solid border-gray-400 p-5'
          aria-label='Forhåndsvisning av begrep'
        >
          <Heading level='2' size='large'>
            {preview.data.name || 'Begrep uten navn'}
          </Heading>
          <Link href={preview.url} target='_blank' rel='noopener noreferrer'>
            Åpne originalen på data.norge.no
          </Link>
          <dl className='space-y-4'>
            {[
              ['Opprinnelig utgiver', preview.publisher],
              ['Definisjon', preview.data.definition],
              ['Begrepsforklaring', preview.data.explanation],
              ['Eksempler', preview.data.examples],
              ['Kilder', preview.data.sources],
              ['Fagområde fra kilden', preview.data.domain],
              ['Kildens status', preview.sourceStatus],
              ['Kildens endringsdato', preview.modified],
              ['Språk', preview.language],
            ].map(([label, value]) => (
              <div key={label}>
                <dt className='font-semibold'>{label}</dt>
                <dd className='m-0 whitespace-pre-wrap'>{value || 'Ikke oppgitt'}</dd>
              </div>
            ))}
          </dl>
          {preview.relations.length > 0 && (
            <div className='space-y-2'>
              <Heading level='3' size='small'>
                Referanser til andre begreper hos kilden
              </Heading>
              <BodyShort>Referansene bevares. Andre begreper importeres ikke automatisk.</BodyShort>
              <ul>
                {preview.relations.map((relation) => (
                  <li key={`${relation.type}-${relation.uri}`}>
                    <Link href={relation.uri} target='_blank' rel='noopener noreferrer'>
                      {relation.uri}
                    </Link>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {preview.problems.map((problem) => (
            <Alert key={problem} variant='warning'>
              {problem}
            </Alert>
          ))}
          {preview.existingConceptId && (
            <Alert variant='info'>
              Begrepet er allerede importert.{' '}
              <RouteLink href={`/begreper/${preview.existingConceptId}`}>
                Åpne begrepet i intern katalog
              </RouteLink>
            </Alert>
          )}
          {imported ? (
            <Alert variant='success'>
              Importert som utkast.{' '}
              <RouteLink href={`/begreper/${imported.id}`}>Åpne og rediger begrepet</RouteLink>
            </Alert>
          ) : (
            <Button
              onClick={importDraft}
              loading={importing}
              disabled={!!preview.existingConceptId || preview.problems.length > 0}
            >
              Importer som utkast
            </Button>
          )}
        </section>
      )}
    </main>
  )
}
