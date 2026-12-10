'use client'

import { Alert, BodyShort, Button, Heading, Loader, Select } from '@navikt/ds-react'
import { FormEvent, useCallback, useContext, useEffect, useState } from 'react'
import {
  IConcept,
  TConceptStatus,
  conceptStatuses,
  getConceptSuggestions,
  searchConcepts,
} from '@/api/ConceptApi'
import { UserContext } from '@/provider/userProvider'
import RouteLink from '../common/RouteLink'
import ConceptAutocomplete from './ConceptAutocomplete'

export default function ConceptList() {
  const user = useContext(UserContext)
  const loaded = user.isLoaded()
  const loggedIn = user.isLoggedIn()
  const [query, setQuery] = useState('')
  const [domain, setDomain] = useState('')
  const [status, setStatus] = useState<TConceptStatus | ''>('')
  const [search, setSearch] = useState({
    query: '',
    domain: '',
    status: '' as TConceptStatus | '',
    page: 0,
  })
  const [terms, setTerms] = useState<IConcept[]>([])
  const [pages, setPages] = useState(0)
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!loaded || !loggedIn) return
    let active = true
    searchConcepts(search.query, search.status, search.page, search.domain)
      .then((result) => {
        if (!active) return
        setTerms(result.content)
        setPages(result.pages)
        setTotal(result.totalElements)
      })
      .catch(() => {
        if (active) setError('Kunne ikke hente begrepene. Prøv søket på nytt.')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [loaded, loggedIn, search])

  const suggestNames = useCallback(
    (value: string) => getConceptSuggestions(value, 'NAME', status, domain.trim()),
    [status, domain]
  )
  const suggestDomains = useCallback(
    (value: string) => getConceptSuggestions(value, 'DOMAIN', status),
    [status]
  )

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setLoading(true)
    setError('')
    setSearch({ query: query.trim(), domain: domain.trim(), status, page: 0 })
  }

  const resetSearch = () => {
    setQuery('')
    setDomain('')
    setStatus('')
    setLoading(true)
    setError('')
    setSearch({ query: '', domain: '', status: '', page: 0 })
  }

  const goToPage = (page: number) => {
    setLoading(true)
    setError('')
    setSearch({ ...search, page })
  }

  if (!loaded) return <Loader title='Henter brukerinformasjon' />
  if (!loggedIn)
    return <Alert variant='info'>Logg inn for å se den interne begrepskatalogen.</Alert>

  return (
    <main className='max-w-5xl space-y-6 p-6'>
      <div className='flex flex-wrap items-start justify-between gap-4'>
        <div>
          <Heading size='xlarge' level='1'>
            Begrepskatalog
          </Heading>
          <BodyShort className='mt-2'>
            Felles begreper, definisjoner og forklaringer i Orkland kommune.
          </BodyShort>
        </div>
        {user.canWrite() && <RouteLink href='/begreper/ny'>Opprett begrep</RouteLink>}
      </div>
      <form
        onSubmit={submit}
        className='flex flex-wrap items-end gap-4'
        aria-label='Søk i begrepskatalogen'
      >
        <ConceptAutocomplete
          label='Søk etter begrep'
          description='Søk i navn, definisjon og øvrig tekst. Forslag etter tre tegn.'
          value={query}
          onChange={setQuery}
          loadSuggestions={suggestNames}
          contextKey={JSON.stringify([status, domain.trim()])}
        />
        <ConceptAutocomplete
          label='Fagområde'
          description='Velg et forslag etter tre tegn, eller skriv hele navnet.'
          value={domain}
          onChange={setDomain}
          loadSuggestions={suggestDomains}
          contextKey={status}
        />
        <Select
          label='Begrepsstatus'
          value={status}
          onChange={(event) => setStatus(event.target.value as TConceptStatus | '')}
        >
          <option value=''>Alle statuser</option>
          {Object.entries(conceptStatuses).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </Select>
        <Button type='submit' loading={loading}>
          Søk
        </Button>
        <Button type='button' variant='tertiary' onClick={resetSearch}>
          Nullstill søk
        </Button>
      </form>
      {error && <Alert variant='error'>{error}</Alert>}
      {loading && <Loader title='Søker etter begreper' />}
      {!loading && !error && (
        <>
          <BodyShort role='status'>
            {total === 0 ? 'Ingen begreper funnet.' : `${total} begreper funnet.`}
          </BodyShort>
          <ul className='m-0 list-none divide-y p-0'>
            {terms.map((term) => (
              <li key={term.id} className='space-y-2 py-5'>
                <Heading level='2' size='small'>
                  <RouteLink href={`/begreper/${term.id}`}>{term.data.name}</RouteLink>
                </Heading>
                <BodyShort className='whitespace-pre-wrap'>{term.data.definition}</BodyShort>
                <BodyShort size='small'>
                  {conceptStatuses[term.data.status]} ·{' '}
                  {term.data.domain || 'Fagområde ikke angitt'} ·{' '}
                  {term.data.owner || 'Begrepseier ikke angitt'}
                </BodyShort>
              </li>
            ))}
          </ul>
          {pages > 1 && (
            <nav aria-label='Sider i begrepssøket' className='flex items-center gap-4'>
              <Button
                variant='secondary'
                disabled={search.page === 0}
                onClick={() => goToPage(search.page - 1)}
              >
                Forrige
              </Button>
              <span>
                Side {search.page + 1} av {pages}
              </span>
              <Button
                variant='secondary'
                disabled={search.page + 1 >= pages}
                onClick={() => goToPage(search.page + 1)}
              >
                Neste
              </Button>
            </nav>
          )}
        </>
      )}
    </main>
  )
}
