'use client'

import { Alert, BodyShort, Button, Select, TextField } from '@navikt/ds-react'
import { useEffect, useState } from 'react'
import {
  IConceptData,
  TConceptRelationType,
  conceptRelationTypes,
  getConcept,
  searchConcepts,
} from '@/api/ConceptApi'
import RouteLink from '../common/RouteLink'

export default function ConceptRelations({
  id,
  value,
  onChange,
}: {
  id: string
  value: IConceptData['relations']
  onChange?: (relations: IConceptData['relations']) => void
}) {
  const [names, setNames] = useState<Record<string, string>>({})
  const [query, setQuery] = useState('')
  const [type, setType] = useState<TConceptRelationType>('RELATED')
  const [results, setResults] = useState<{ id: string; name: string }[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    let active = true
    Promise.all(
      value.map(async (relation) => {
        try {
          const term = await getConcept(relation.targetId)
          return [term.id, term.data.name] as const
        } catch {
          return [relation.targetId, `Ukjent begrep (${relation.targetId})`] as const
        }
      })
    ).then((entries) => {
      if (active) setNames(Object.fromEntries(entries))
    })
    return () => {
      active = false
    }
  }, [value])

  const search = async () => {
    setLoading(true)
    setError('')
    setResults([])
    try {
      const result = await searchConcepts(query)
      setResults(
        result.content
          .filter((term) => term.id !== id)
          .map((term) => ({ id: term.id, name: term.data.name }))
      )
      if (result.content.filter((term) => term.id !== id).length === 0)
        setError('Ingen andre begreper funnet.')
    } catch {
      setError('Kunne ikke søke etter relaterte begreper. Prøv igjen.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className='space-y-3'>
      {value.length === 0 && <BodyShort>Ingen relasjoner registrert.</BodyShort>}
      <ul className='m-0 list-none space-y-2 p-0'>
        {value.map((relation) => (
          <li
            key={`${relation.targetId}-${relation.type}`}
            className='flex flex-wrap items-center gap-3'
          >
            <span>{conceptRelationTypes[relation.type]}:</span>
            <RouteLink href={`/begreper/${relation.targetId}`}>
              {names[relation.targetId] || relation.targetId}
            </RouteLink>
            {onChange && (
              <Button
                type='button'
                size='small'
                variant='tertiary'
                onClick={() => onChange(value.filter((item) => item !== relation))}
                aria-label={`Fjern relasjon til ${names[relation.targetId] || relation.targetId}`}
              >
                Fjern
              </Button>
            )}
          </li>
        ))}
      </ul>
      {onChange && (
        <>
          <Select
            label='Relasjonstype'
            value={type}
            onChange={(event) => setType(event.target.value as TConceptRelationType)}
          >
            {Object.entries(conceptRelationTypes).map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </Select>
          <BodyShort size='small'>
            Relasjonen beskriver det valgte begrepet i forhold til dette begrepet. Ved lagring
            opprettes også motrelasjonen automatisk. Fjerner du relasjonen, fjernes den begge veier.
          </BodyShort>
          <div className='flex items-end gap-3'>
            <TextField
              label='Søk etter begrep å relatere til'
              value={query}
              maxLength={250}
              onChange={(event) => setQuery(event.target.value)}
            />
            <Button type='button' variant='secondary' onClick={search} loading={loading}>
              Finn begrep
            </Button>
          </div>
          {error && <Alert variant='info'>{error}</Alert>}
          <ul className='m-0 list-none space-y-2 p-0'>
            {results.map((result) => (
              <li key={result.id} className='flex items-center justify-between gap-3'>
                <span>{result.name}</span>
                <Button
                  type='button'
                  size='small'
                  variant='secondary'
                  disabled={value.some((item) => item.targetId === result.id && item.type === type)}
                  onClick={() => {
                    onChange([...value, { targetId: result.id, type }])
                    setResults([])
                  }}
                >
                  Legg til
                </Button>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  )
}
