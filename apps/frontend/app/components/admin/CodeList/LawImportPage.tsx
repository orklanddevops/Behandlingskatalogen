'use client'

import {
  Alert,
  BodyLong,
  BodyShort,
  Button,
  Heading,
  Link,
  Loader,
  Select,
  TextField,
} from '@navikt/ds-react'
import axios from 'axios'
import { FormEvent, useContext, useEffect, useRef, useState } from 'react'
import {
  ILawImported,
  ILawPreview,
  ILawSearch,
  ILawStatus,
  getLawImportStatus,
  importLaw,
  previewLaw,
  refreshLawSearch,
  searchLaws,
} from '@/api/LawImportApi'
import { CodelistContext } from '@/provider/kodeverkProvider'
import { UserContext } from '@/provider/userProvider'
import RouteLink from '../../common/RouteLink'

const errorText = (error: unknown) => {
  const status = axios.isAxiosError(error) ? error.response?.status : undefined
  if (status === 401 || status === 403)
    return 'Du trenger administratortilgang. Kontroller innloggingen.'
  if (status === 404) return 'Oppføringen finnes ikke i søkegrunnlaget. Søk på nytt.'
  if (status === 409)
    return 'Oppføringen kan ikke importeres nå. Oppdater forhåndsvisningen og kontroller eksisterende oppføringer.'
  return 'Kunne ikke fullføre handlingen. Prøv igjen eller kontakt systemansvarlig.'
}
const dateText = (text: string | null) =>
  text ? new Date(text).toLocaleString('nb-NO') : 'Ikke oppdatert ennå'

export default function LawImportPage() {
  const user = useContext(UserContext)
  const { utils } = useContext(CodelistContext)
  const admin = user.isAdmin()
  const [status, setStatus] = useState<ILawStatus | null>(null)
  const [statusError, setStatusError] = useState('')
  const [query, setQuery] = useState('')
  const [kind, setKind] = useState('ALL')
  const [lastSearch, setLastSearch] = useState({ query: '', kind: 'ALL' })
  const [results, setResults] = useState<ILawSearch | null>(null)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState('')
  const [preview, setPreview] = useState<ILawPreview | null>(null)
  const [previewLoading, setPreviewLoading] = useState(false)
  const [previewError, setPreviewError] = useState('')
  const [importing, setImporting] = useState(false)
  const [imported, setImported] = useState<ILawImported | null>(null)
  const [refreshing, setRefreshing] = useState(false)
  const [cacheWarning, setCacheWarning] = useState(false)
  const searchGeneration = useRef(0)
  const previewGeneration = useRef(0)
  const active = !!(status?.queued || status?.synchronization.running)

  useEffect(() => {
    if (!admin) return
    let mounted = true
    const load = async () => {
      try {
        const value = await getLawImportStatus()
        if (mounted) {
          setStatus(value)
          setStatusError('')
        }
      } catch (failure) {
        if (mounted) setStatusError(errorText(failure))
      }
    }
    void load()
    const timer = active ? setInterval(() => void load(), 3000) : undefined
    return () => {
      mounted = false
      if (timer) clearInterval(timer)
    }
  }, [admin, active])

  const synchronize = async () => {
    setRefreshing(true)
    setStatusError('')
    try {
      setStatus(await refreshLawSearch())
    } catch (failure) {
      setStatusError(errorText(failure))
    } finally {
      setRefreshing(false)
    }
  }

  const search = async (text: string, type: string, page = 0) => {
    if (importing) return
    if (text.trim().length < 3) {
      setError('Skriv minst tre tegn.')
      return
    }
    const generation = ++searchGeneration.current
    ++previewGeneration.current
    setSearching(true)
    setError('')
    setPreview(null)
    setPreviewError('')
    setPreviewLoading(false)
    setImported(null)
    setCacheWarning(false)
    try {
      const value = await searchLaws(text.trim(), type, page)
      if (generation === searchGeneration.current) {
        setResults(value)
        setLastSearch({ query: text.trim(), kind: type })
      }
    } catch (failure) {
      if (generation === searchGeneration.current) {
        setError(errorText(failure))
        setResults(null)
      }
    } finally {
      if (generation === searchGeneration.current) setSearching(false)
    }
  }
  const submit = (event: FormEvent) => {
    event.preventDefault()
    void search(query, kind)
  }
  const select = async (id: string) => {
    const generation = ++previewGeneration.current
    setPreview(null)
    setPreviewError('')
    setPreviewLoading(true)
    setImported(null)
    setCacheWarning(false)
    try {
      const value = await previewLaw(id)
      if (generation === previewGeneration.current) setPreview(value)
    } catch (failure) {
      if (generation === previewGeneration.current) setPreviewError(errorText(failure))
    } finally {
      if (generation === previewGeneration.current) setPreviewLoading(false)
    }
  }
  const add = async () => {
    if (!preview || importing) return
    setImporting(true)
    setPreviewError('')
    try {
      const result = await importLaw(preview.document.id)
      setImported(result)
      setPreview({ ...preview, existing: [result.entry] })
      setResults(
        (current) =>
          current && {
            ...current,
            hits: current.hits.map((hit) =>
              hit.document.id === preview.document.id ? { ...hit, existing: [result.entry] } : hit
            ),
          }
      )
      try {
        await utils.fetchData(true)
      } catch {
        setCacheWarning(true)
      }
    } catch (failure) {
      setPreviewError(errorText(failure))
      try {
        setPreview(await previewLaw(preview.document.id))
      } catch {
        /* Keep the import error. */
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
      <Heading level='1' size='xlarge'>
        Importer lover og forskrifter fra Lovdata
      </Heading>
      <BodyLong>
        Søk i Lovdatas gjeldende lover og sentrale forskrifter. Forhåndsvis og velg hvilke
        oppføringer som skal legges til i kommunens lovregister. Eksisterende navn, beskrivelser og
        koblinger beholdes.
      </BodyLong>
      <section aria-label='Status for Lovdata-oppdatering' className='space-y-3'>
        {status ? (
          <>
            <BodyShort>
              Siste vellykkede oppdatering: {dateText(status.synchronization.lastSuccess)}
            </BodyShort>
            <BodyShort>
              {status.synchronization.laws} lover og {status.synchronization.regulations}{' '}
              forskrifter i søkegrunnlaget. Oppdateres normalt hver natt.
            </BodyShort>
            {!status.synchronization.lastSuccess && (
              <Alert variant='info'>
                Søkegrunnlaget er ikke klart ennå. Det hentes automatisk etter første oppstart. Du
                kan også starte oppdateringen her.
              </Alert>
            )}
            {status.synchronization.lastError && (
              <Alert variant='warning'>{status.synchronization.lastError}</Alert>
            )}
            {status.synchronization.missing > 0 && (
              <BodyShort>
                {status.synchronization.missing} tidligere oppføringer finnes ikke i siste datasett.
                Lokale oppføringer er beholdt; fravær betyr ikke nødvendigvis at regelverket er
                opphevet.
              </BodyShort>
            )}
            {active && (
              <BodyShort role='status'>
                Oppdatering fra Lovdata pågår. Du kan søke i siste fungerende søkegrunnlag mens du
                venter.
              </BodyShort>
            )}
            <Button
              variant='secondary'
              disabled={active || !status.enabled || importing}
              loading={refreshing}
              onClick={synchronize}
            >
              Oppdater søkegrunnlag nå
            </Button>
            {!status.enabled && (
              <BodyShort>
                Henting fra Lovdata er deaktivert. Lagret søkegrunnlag kan fortsatt brukes.
              </BodyShort>
            )}
          </>
        ) : (
          !statusError && <Loader title='Henter oppdateringsstatus' />
        )}
        {statusError && <Alert variant='error'>{statusError}</Alert>}
      </section>
      <form onSubmit={submit} aria-label='Søk i Lovdata' className='flex flex-wrap items-end gap-4'>
        <TextField
          label='Søkeord'
          description='Minst tre tegn. Søk i tittel, korttittel, ID, departement og rettsområde.'
          value={query}
          maxLength={250}
          onChange={(event) => setQuery(event.target.value)}
          disabled={importing}
        />
        <Select
          label='Dokumenttype'
          value={kind}
          onChange={(event) => setKind(event.target.value)}
          disabled={importing}
        >
          <option value='ALL'>Lover og forskrifter</option>
          <option value='LAW'>Lover</option>
          <option value='REGULATION'>Sentrale forskrifter</option>
        </Select>
        <Button type='submit' loading={searching} disabled={importing}>
          Søk
        </Button>
      </form>
      {error && <Alert variant='error'>{error}</Alert>}
      {!searching && results && (
        <section aria-label='Søkeresultater fra Lovdata' className='space-y-4'>
          <BodyShort role='status'>{results.total} treff.</BodyShort>
          <ul className='m-0 list-none divide-y p-0'>
            {results.hits.map((hit) => (
              <li key={hit.document.id} className='space-y-2 py-4'>
                <Heading level='2' size='small'>
                  {hit.document.shortTitle || hit.document.title}
                </Heading>
                <BodyShort>
                  {hit.document.id} · {hit.document.kind === 'LAW' ? 'Lov' : 'Sentral forskrift'}
                </BodyShort>
                <BodyLong>{hit.document.title}</BodyLong>
                {hit.existing.length > 0 && (
                  <BodyShort>Finnes allerede i kommunens lovregister.</BodyShort>
                )}
                <Button
                  variant='secondary'
                  size='small'
                  disabled={importing}
                  onClick={() => void select(hit.document.id)}
                  aria-label={`Forhåndsvis ${hit.document.title}`}
                >
                  Forhåndsvis
                </Button>
              </li>
            ))}
          </ul>
          {results.pages > 1 && (
            <nav aria-label='Sider i lovsøk' className='flex items-center gap-4'>
              <Button
                variant='secondary'
                disabled={importing || results.page === 0}
                onClick={() => void search(lastSearch.query, lastSearch.kind, results.page - 1)}
              >
                Forrige
              </Button>
              <span>
                Side {results.page + 1} av {results.pages}
              </span>
              <Button
                variant='secondary'
                disabled={importing || results.page + 1 >= results.pages}
                onClick={() => void search(lastSearch.query, lastSearch.kind, results.page + 1)}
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
          aria-label='Forhåndsvisning av regelverk'
          className='space-y-4 rounded border border-solid border-gray-400 p-5'
        >
          <Heading level='2' size='large'>
            {preview.document.title}
          </Heading>
          <Link href={preview.document.url} target='_blank' rel='noopener noreferrer'>
            Åpne regelverket hos Lovdata
          </Link>
          <dl className='space-y-3'>
            {[
              ['Lovdata-ID', preview.document.id],
              ['Dokumenttype', preview.document.kind === 'LAW' ? 'Lov' : 'Sentral forskrift'],
              ['Korttittel', preview.document.shortTitle],
              ['Departement', preview.document.ministry],
              ['Rettsområde', preview.document.legalArea],
              ['I kraft fra (kildens opplysning)', preview.document.dateInForce],
              ['Sist endret ved (kildens opplysning)', preview.document.lastChanged],
              ['Siste rettelse', preview.document.lastCorrected],
            ].map(([label, value]) => (
              <div key={label}>
                <dt className='font-semibold'>{label}</dt>
                <dd className='m-0'>{value || 'Ikke oppgitt'}</dd>
              </div>
            ))}
          </dl>
          {!preview.document.available && (
            <Alert variant='warning'>
              Oppføringen finnes ikke i siste datasett og kan ikke importeres nå. Kontroller kilden
              hos Lovdata.
            </Alert>
          )}
          {preview.existing.length > 0 && (
            <Alert variant='info'>
              {preview.existing.length > 1
                ? 'Flere eksisterende oppføringer samsvarer. Ingen oppføringer er endret.'
                : 'Oppføringen finnes allerede. Eksisterende innhold og koblinger beholdes.'}
              <ul>
                {preview.existing.map((entry) => (
                  <li key={entry.code}>
                    {entry.shortName} ({entry.code})<BodyLong>{entry.description}</BodyLong>
                  </li>
                ))}
              </ul>
              <RouteLink href='/admin/codelist/NATIONAL_LAW'>Åpne nasjonalt lovverk</RouteLink>
            </Alert>
          )}
          {imported && (
            <Alert variant='success'>
              {imported.created
                ? 'Oppføringen er lagt til i kommunens lovregister.'
                : 'Oppføringen finnes allerede. Eksisterende innhold er beholdt.'}
            </Alert>
          )}
          {cacheWarning && (
            <Alert variant='warning'>
              Importen er lagret. Last siden på nytt for å oppdatere de lokale listene.
            </Alert>
          )}
          <Button
            onClick={() => void add()}
            loading={importing}
            disabled={!preview.document.available || preview.existing.length > 0}
          >
            Legg til i kommunens lovregister
          </Button>
        </section>
      )}
      <BodyShort>
        Kilde:{' '}
        <Link href='https://api.lovdata.no/' target='_blank' rel='noopener noreferrer'>
          Lovdatas åpne datasett
        </Link>{' '}
        (NLOD 2.0). Lokale forskrifter er ikke inkludert i dette søkegrunnlaget.
      </BodyShort>
    </main>
  )
}
