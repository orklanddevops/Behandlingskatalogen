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
  Textarea,
} from '@navikt/ds-react'
import axios from 'axios'
import { useRouter } from 'next/navigation'
import { FormEvent, useContext, useEffect, useState } from 'react'
import {
  IConcept,
  IConceptData,
  TConceptStatus,
  conceptStatuses,
  emptyConcept,
  getConcept,
  saveConcept,
} from '@/api/ConceptApi'
import { UserContext } from '@/provider/userProvider'
import RouteLink from '../common/RouteLink'
import ConceptRelations from './ConceptRelations'

const dateLabel = (value: string | null) =>
  value
    ? new Intl.DateTimeFormat('nb-NO', { dateStyle: 'long' }).format(new Date(`${value}T12:00:00`))
    : 'Ikke angitt'

export default function ConceptDetail({ id }: { id: string }) {
  const user = useContext(UserContext)
  const router = useRouter()
  const loaded = user.isLoaded()
  const loggedIn = user.isLoggedIn()
  const [concept, setConcept] = useState<IConcept | null>(null)
  const [draft, setDraft] = useState<IConcept | null>(() => (id === 'ny' ? emptyConcept() : null))
  const [loading, setLoading] = useState(id !== 'ny')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [saved, setSaved] = useState(false)

  useEffect(() => {
    if (!loaded || !loggedIn) return
    if (id === 'ny') return
    let active = true
    getConcept(id)
      .then((result) => {
        if (active) setConcept(result)
      })
      .catch((failure) => {
        if (active)
          setError(
            axios.isAxiosError(failure) && failure.response?.status === 404
              ? 'Begrepet finnes ikke.'
              : 'Kunne ikke hente begrepet. Last siden på nytt for å prøve igjen.'
          )
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [id, loaded, loggedIn])

  const change = <K extends keyof IConceptData>(field: K, value: IConceptData[K]) =>
    setDraft((current) =>
      current ? { ...current, data: { ...current.data, [field]: value } } : current
    )

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (!draft || saving) return
    setSaving(true)
    setError('')
    try {
      const result = await saveConcept(draft)
      setConcept(result)
      setDraft(null)
      setSaved(true)
      if (id === 'ny') router.replace(`/begreper/${result.id}`)
    } catch (failure) {
      const status = axios.isAxiosError(failure) ? failure.response?.status : undefined
      setError(
        status === 409
          ? 'En annen bruker har endret begrepet. Kopier endringene dine før du laster siden på nytt.'
          : status === 400
            ? 'Kontroller feltene. Godkjente begreper må ha fagområde, begrepseier og dato for sist revidert. Relasjoner må vise til andre eksisterende begreper.'
            : status === 401 || status === 403
              ? 'Du mangler tilgang til å lagre. Kontroller innlogging og skrivetilgang.'
              : 'Kunne ikke lagre begrepet. Endringene dine er beholdt. Prøv igjen.'
      )
    } finally {
      setSaving(false)
    }
  }

  if (!loaded) return <Loader title='Henter brukerinformasjon' />
  if (!loggedIn)
    return <Alert variant='info'>Logg inn for å se den interne begrepskatalogen.</Alert>
  if (loading) return <Loader title='Henter begrep' />
  if (id === 'ny' && !user.canWrite())
    return <Alert variant='info'>Du trenger skrivetilgang for å opprette begreper.</Alert>

  const info = concept?.data
  const approved = draft?.data.status === 'APPROVED'

  return (
    <main className='max-w-4xl space-y-6 p-6'>
      <RouteLink href='/begreper'>Til begrepskatalogen</RouteLink>
      <Heading size='xlarge' level='1'>
        {id === 'ny' ? 'Opprett begrep' : concept?.data.name || 'Begrep'}
      </Heading>
      {error && <Alert variant='error'>{error}</Alert>}
      {saved && <Alert variant='success'>Begrepet er lagret.</Alert>}
      {draft && user.canWrite() ? (
        <form onSubmit={submit} className='space-y-5' aria-label='Rediger begrep'>
          <TextField
            label='Navn på begrepet'
            value={draft.data.name}
            required
            maxLength={250}
            onChange={(event) => change('name', event.target.value)}
          />
          <Textarea
            label='Definisjon på begrepet'
            value={draft.data.definition}
            required
            maxLength={10000}
            onChange={(event) => change('definition', event.target.value)}
          />
          <Textarea
            label='Begrepsforklaring'
            value={draft.data.explanation}
            maxLength={20000}
            onChange={(event) => change('explanation', event.target.value)}
          />
          <Textarea
            label='Eksempler'
            value={draft.data.examples}
            maxLength={10000}
            onChange={(event) => change('examples', event.target.value)}
          />
          <Textarea
            label='Kilder'
            description='Oppgi kildenavn, henvisninger og eventuelle nettadresser.'
            value={draft.data.sources}
            maxLength={10000}
            onChange={(event) => change('sources', event.target.value)}
          />
          <TextField
            label='Fagområde'
            value={draft.data.domain}
            required={approved}
            maxLength={250}
            onChange={(event) => change('domain', event.target.value)}
          />
          <TextField
            label='Begrepseier'
            description='Navn på ansvarlig person eller enhet.'
            value={draft.data.owner}
            required={approved}
            maxLength={250}
            onChange={(event) => change('owner', event.target.value)}
          />
          <div className='space-y-2'>
            <label htmlFor='concept-last-revised' className='block font-semibold'>
              Dato sist revidert
            </label>
            <input
              id='concept-last-revised'
              type='date'
              className='rounded border border-solid border-gray-500 p-2'
              value={draft.data.lastRevised || ''}
              required={approved}
              onChange={(event) => change('lastRevised', event.target.value || null)}
            />
          </div>
          <Select
            label='Begrepsstatus'
            value={draft.data.status}
            onChange={(event) => change('status', event.target.value as TConceptStatus)}
          >
            {Object.entries(conceptStatuses).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </Select>
          <BodyShort>
            Bare godkjente begreper kan velges på nye opplysningstyper. Bruk «Utgått» når et begrep
            ikke lenger skal brukes.
          </BodyShort>
          <fieldset className='space-y-3 rounded border border-solid border-gray-400 p-4'>
            <legend>Relasjoner til andre begreper</legend>
            <ConceptRelations
              id={draft.id}
              value={draft.data.relations}
              onChange={(relations) => change('relations', relations)}
            />
          </fieldset>
          <div className='flex gap-3'>
            <Button type='submit' loading={saving}>
              Lagre begrep
            </Button>
            <Button
              type='button'
              variant='secondary'
              disabled={saving}
              onClick={() => {
                if (id === 'ny') router.push('/begreper')
                else {
                  setDraft(null)
                  setError('')
                }
              }}
            >
              Avbryt
            </Button>
          </div>
        </form>
      ) : (
        info && (
          <>
            <div className='flex flex-wrap items-center gap-4'>
              <BodyShort>{conceptStatuses[info.status]}</BodyShort>
              {user.canWrite() && (
                <Button
                  variant='secondary'
                  onClick={() => {
                    setDraft(
                      concept
                        ? {
                            ...concept,
                            data: { ...concept.data, relations: [...concept.data.relations] },
                          }
                        : null
                    )
                    setSaved(false)
                    setError('')
                  }}
                >
                  Rediger begrep
                </Button>
              )}
            </div>
            {info.status === 'DEPRECATED' && (
              <Alert variant='warning'>
                Dette begrepet er utgått. Eksisterende koblinger beholdes, men nye opplysningstyper
                kan ikke velge det.
              </Alert>
            )}
            <dl className='space-y-5'>
              {(
                [
                  ['Definisjon på begrepet', info.definition],
                  ['Begrepsforklaring', info.explanation],
                  ['Eksempler', info.examples],
                  ['Kilder', info.sources],
                  ['Dato sist revidert', dateLabel(info.lastRevised)],
                  ['Fagområde', info.domain],
                  ['Begrepseier', info.owner],
                ] as const
              ).map(([label, value]) => (
                <div key={label}>
                  <dt className='font-semibold'>{label}</dt>
                  <dd className='m-0'>
                    <BodyLong className='whitespace-pre-wrap'>{value || 'Ikke angitt'}</BodyLong>
                  </dd>
                </div>
              ))}
            </dl>
            <section aria-labelledby='concept-relations-heading' className='space-y-3'>
              <Heading id='concept-relations-heading' level='2' size='medium'>
                Relasjoner til andre begreper
              </Heading>
              <ConceptRelations id={id} value={info.relations} />
            </section>
            {concept?.origin && (
              <section aria-label='Opprinnelig begrepskilde' className='space-y-2'>
                <Heading level='2' size='medium'>
                  Opprinnelig kilde
                </Heading>
                <BodyShort>Utgiver: {concept.origin.publisher || 'Ikke oppgitt'}</BodyShort>
                <Link href={concept.origin.sourceUrl} target='_blank' rel='noopener noreferrer'>
                  Se originalbegrepet på data.norge.no
                </Link>
                <BodyShort>
                  Hentet{' '}
                  {new Intl.DateTimeFormat('nb-NO', { dateStyle: 'long' }).format(
                    new Date(concept.origin.importedAt)
                  )}
                </BodyShort>
                {concept.origin.sourceModified && (
                  <BodyShort>Kildens endringsdato: {concept.origin.sourceModified}</BodyShort>
                )}
                {concept.origin.relations.length > 0 && (
                  <>
                    <BodyShort>Referanser til andre begreper hos kilden:</BodyShort>
                    <ul>
                      {concept.origin.relations.map((relation) => (
                        <li key={`${relation.type}-${relation.uri}`}>
                          <Link href={relation.uri} target='_blank' rel='noopener noreferrer'>
                            {relation.uri}
                          </Link>
                        </li>
                      ))}
                    </ul>
                  </>
                )}
              </section>
            )}
            {concept?.updatedAt && (
              <BodyShort size='small'>
                Sist lagret{' '}
                {new Intl.DateTimeFormat('nb-NO', { dateStyle: 'long', timeStyle: 'short' }).format(
                  new Date(concept.updatedAt)
                )}
                {concept.updatedBy ? ` av ${concept.updatedBy}` : ''}
              </BodyShort>
            )}
          </>
        )
      )}
    </main>
  )
}
