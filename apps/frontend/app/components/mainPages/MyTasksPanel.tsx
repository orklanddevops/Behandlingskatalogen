'use client'

import { InformationSquareIcon } from '@navikt/aksel-icons'
import {
  Alert,
  BodyShort,
  Button,
  Checkbox,
  Heading,
  Link,
  Loader,
  Select,
  Tag,
  Tooltip,
} from '@navikt/ds-react'
import { useEffect, useState } from 'react'
import { IMySystemsOverview, mySystemRoles } from '@/api/MySystemsApi'
import {
  INotificationPreference,
  ITaskOverview,
  getNotificationPreference,
  setNotificationPreference,
} from '@/api/TaskApi'
import RouteLink from '../common/RouteLink'

export default function MyTasksPanel({
  overview,
  systems,
  error,
  onRetry,
}: {
  overview: ITaskOverview | null
  systems: IMySystemsOverview['systems']
  error: string
  onRetry: () => void
}) {
  const [preference, setPreference] = useState<INotificationPreference | null>(null)
  const [preferenceError, setPreferenceError] = useState('')
  const [saving, setSaving] = useState(false)
  const [helpOpen, setHelpOpen] = useState(false)
  const [retry, setRetry] = useState(0)
  const [type, setType] = useState('ALL')
  useEffect(() => {
    let mounted = true
    getNotificationPreference()
      .then((value) => {
        if (mounted) {
          setPreference(value)
          setPreferenceError('')
        }
      })
      .catch(() => {
        if (mounted) setPreferenceError('Kunne ikke hente varslingsvalget. Prøv igjen.')
      })
    return () => {
      mounted = false
    }
  }, [retry])
  const change = async (subscribed: boolean) => {
    setSaving(true)
    setPreferenceError('')
    try {
      setPreference(await setNotificationPreference(subscribed))
    } catch {
      setPreferenceError(
        'Kunne ikke lagre varslingsvalget. Det forrige valget er beholdt. Kontroller innlogging og e-postoppsett.'
      )
    } finally {
      setSaving(false)
    }
  }
  const notificationHelp = [
    'Ukentlig oppsummering av alle åpne oppgaver du har oppfølgingsansvar for, uavhengig av rollefilteret.',
    preference?.message,
    preference?.email
      ? `E-postadresse: ${preference.email}. Adressen kontrolleres i Entra ID ved påmelding og utsending.`
      : '',
    preference?.subscribed && !preference.available
      ? 'Valget ditt er beholdt. Du kan fortsatt melde deg av.'
      : '',
  ]
    .filter(Boolean)
    .join('\n\n')
  const tasks = overview?.tasks.filter((task) => type === 'ALL' || task.type === type) ?? []
  return (
    <section className='space-y-5 py-5'>
      <div className='flex flex-wrap items-start justify-between gap-5'>
        <Heading level='2' size='medium'>
          Mine oppgaver
        </Heading>
        <div className='max-w-lg'>
          <div className='flex items-center gap-1'>
            <Checkbox
              checked={!!preference?.subscribed}
              disabled={saving || !preference || (!preference.available && !preference.subscribed)}
              onChange={(event) => void change(event.target.checked)}
            >
              Ønsker e-postvarsling
            </Checkbox>
            <Tooltip
              content={notificationHelp}
              maxChar={1000}
              placement='bottom'
              describesChild
              open={helpOpen}
              onOpenChange={setHelpOpen}
              className='max-w-sm whitespace-pre-line break-words'
            >
              <Button
                type='button'
                variant='tertiary-neutral'
                size='small'
                aria-label='Informasjon om e-postvarsling'
                icon={<InformationSquareIcon aria-hidden />}
                onClick={() => setHelpOpen(true)}
              />
            </Tooltip>
          </div>
          {!preference && !preferenceError && <Loader size='small' title='Henter varslingsvalg' />}
          {saving && (
            <BodyShort size='small' role='status'>
              Lagrer varslingsvalg…
            </BodyShort>
          )}
          {preferenceError && (
            <Alert variant='error' size='small'>
              {preferenceError}
              {!preference && (
                <Button
                  size='small'
                  variant='tertiary'
                  onClick={() => setRetry((value) => value + 1)}
                >
                  Prøv varslingsvalget igjen
                </Button>
              )}
            </Alert>
          )}
        </div>
      </div>
      <BodyShort>
        Oppgavene følger registrerte roller og kan være felles for flere ansvarlige. De forsvinner
        når forholdet er rettet i registreringen. Dagens skrivetilganger gjelder fortsatt.
      </BodyShort>
      {error && (
        <Alert variant='error'>
          {error}
          <Button className='ml-3' size='small' variant='secondary' onClick={onRetry}>
            Hent oppgavene igjen
          </Button>
        </Alert>
      )}
      {overview && (
        <>
          <Select
            label='Oppgavetype'
            value={type}
            onChange={(event) => setType(event.target.value)}
            className='max-w-md'
          >
            <option value='ALL'>Alle oppgaver</option>
            <option value='REVIEW'>Revider behandling</option>
            <option value='REVIEW_SOON'>Revisjonsfrist nærmer seg</option>
            <option value='INVALID_CONTACT'>Oppdater personkobling</option>
            <option value='MISSING_OWNER'>Registrer systemeier</option>
            <option value='MISSING_ADMINISTRATOR'>Registrer systemadministrator</option>
          </Select>
          <BodyShort role='status'>{tasks.length} oppgaver i visningen.</BodyShort>
          {tasks.length === 0 && (
            <Alert variant='info'>Ingen åpne oppgaver samsvarer med utvalget.</Alert>
          )}
          <ul className='m-0 list-none divide-y p-0'>
            {tasks.map((task) => {
              const roles = [
                ...new Set(
                  task.systems.flatMap(
                    (ref) => systems.find((system) => system.code === ref.code)?.roles ?? []
                  )
                ),
              ]
              return (
                <li key={task.key} className='space-y-3 py-5'>
                  <div className='flex flex-wrap items-center gap-3'>
                    <Heading level='3' size='small'>
                      <RouteLink href={task.href}>{task.title}</RouteLink>
                    </Heading>
                    <Tag size='small' variant={task.priority === 'HIGH' ? 'warning' : 'neutral'}>
                      {task.priority === 'HIGH' ? 'Høy prioritet' : 'Middels prioritet'}
                    </Tag>
                    {task.overdue && (
                      <Tag size='small' variant='error'>
                        Forfalt
                      </Tag>
                    )}
                  </div>
                  <BodyShort>{task.target}</BodyShort>
                  {task.dueDate && (
                    <BodyShort>
                      Frist:{' '}
                      {new Intl.DateTimeFormat('nb-NO', { dateStyle: 'long' }).format(
                        new Date(`${task.dueDate}T12:00:00`)
                      )}
                    </BodyShort>
                  )}
                  <BodyShort>
                    Din rolle: {roles.map((role) => mySystemRoles[role]).join(', ')}
                  </BodyShort>
                  <BodyShort>
                    {task.responsible
                      ? 'Du har oppfølgingsansvar på et tilknyttet system.'
                      : 'Dette berører ditt system. Systemeier eller systemadministrator har oppfølgingsansvaret.'}
                  </BodyShort>
                  <BodyShort>System: {task.systems.map((ref) => ref.name).join(', ')}</BodyShort>
                </li>
              )
            })}
          </ul>
          {overview.privacyAddress && (
            <Link href={`mailto:${encodeURIComponent(overview.privacyAddress)}`}>
              Kontakt personvernombudet
            </Link>
          )}
        </>
      )}
    </section>
  )
}
