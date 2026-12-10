'use client'

import { BodyShort, TextField } from '@navikt/ds-react'
import { KeyboardEvent, useEffect, useId, useState } from 'react'

interface IProps {
  label: string
  description: string
  value: string
  onChange: (value: string) => void
  loadSuggestions: (query: string) => Promise<string[]>
  contextKey: string
}

export default function ConceptAutocomplete({
  label,
  description,
  value,
  onChange,
  loadSuggestions,
  contextKey,
}: IProps) {
  const id = useId()
  const [open, setOpen] = useState(false)
  const [highlighted, setHighlighted] = useState(-1)
  const [result, setResult] = useState<{
    key: string
    options: string[]
    loading?: boolean
    error?: boolean
  } | null>(null)
  const query = value.trim()
  const key = JSON.stringify([query, contextKey])
  const current = result?.key === key ? result : null
  const options = current?.options ?? []
  const expanded = open && query.length >= 3 && options.length > 0
  const activeIndex = highlighted < options.length ? highlighted : -1

  useEffect(() => {
    if (!open || query.length < 3) return
    let active = true
    const timer = setTimeout(() => {
      setResult({ key, options: [], loading: true })
      loadSuggestions(query)
        .then((suggestions) => {
          if (active) setResult({ key, options: suggestions })
        })
        .catch(() => {
          if (active) setResult({ key, options: [], error: true })
        })
    }, 300)
    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [open, query, key, loadSuggestions])

  const choose = (option: string) => {
    onChange(option)
    setOpen(false)
    setHighlighted(-1)
  }

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Escape') {
      event.preventDefault()
      setOpen(false)
      setHighlighted(-1)
    } else if (options.length && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
      event.preventDefault()
      setOpen(true)
      setHighlighted((index) =>
        event.key === 'ArrowDown'
          ? (index + 1) % options.length
          : (index <= 0 ? options.length : index) - 1
      )
    } else if (event.key === 'Enter' && expanded && activeIndex >= 0) {
      event.preventDefault()
      choose(options[activeIndex])
    }
  }

  return (
    <div className='relative'>
      <TextField
        id={id}
        label={label}
        description={description}
        value={value}
        maxLength={250}
        autoComplete='off'
        role='combobox'
        aria-autocomplete='list'
        aria-expanded={expanded}
        aria-controls={expanded ? `${id}-suggestions` : undefined}
        aria-activedescendant={
          expanded && activeIndex >= 0 ? `${id}-option-${activeIndex}` : undefined
        }
        onChange={(event) => {
          onChange(event.target.value)
          setHighlighted(-1)
          setOpen(true)
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => {
          setOpen(false)
          setHighlighted(-1)
        }}
        onKeyDown={onKeyDown}
      />
      {expanded && (
        <ul
          id={`${id}-suggestions`}
          role='listbox'
          aria-label={`Forslag til ${label.toLowerCase()}`}
          className='absolute z-20 m-0 max-h-64 w-full overflow-y-auto rounded border border-solid p-1 shadow-lg'
          style={{
            backgroundColor: 'var(--ax-bg-default, var(--a-bg-default))',
            borderColor: 'var(--ax-border-neutral, var(--a-border-default))',
          }}
        >
          {options.map((option, index) => (
            <li
              key={option}
              id={`${id}-option-${index}`}
              role='option'
              aria-selected={activeIndex === index}
              className='cursor-pointer list-none rounded px-3 py-2'
              style={
                activeIndex === index
                  ? {
                      backgroundColor:
                        'var(--ax-bg-neutral-moderate-hover, var(--a-surface-hover))',
                    }
                  : undefined
              }
              onMouseEnter={() => setHighlighted(index)}
              onMouseDown={(event) => {
                event.preventDefault()
                choose(option)
              }}
            >
              {option}
            </li>
          ))}
        </ul>
      )}
      {open && query.length >= 3 && (
        <BodyShort size='small' role='status' className='mt-1'>
          {current?.loading
            ? 'Henter forslag…'
            : current?.error
              ? 'Kunne ikke hente forslag. Du kan fortsatt skrive og trykke Søk.'
              : current && options.length === 0
                ? 'Ingen forslag funnet.'
                : options.length
                  ? `${options.length} forslag. Bruk piltastene og Enter for å velge.`
                  : ''}
        </BodyShort>
      )}
    </div>
  )
}
