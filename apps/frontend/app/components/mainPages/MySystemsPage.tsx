'use client'

import {
  Alert,
  BodyLong,
  BodyShort,
  Button,
  Heading,
  Loader,
  Select,
  Tabs,
  Tag,
} from '@navikt/ds-react'
import axios from 'axios'
import { Fragment, useContext, useEffect, useState } from 'react'
import {
  IMySystemRef,
  IMySystemsOverview,
  TMySystemRole,
  getMySystems,
  mySystemRoles,
} from '@/api/MySystemsApi'
import { ITaskOverview, getMyTasks } from '@/api/TaskApi'
import { EProcessStatus } from '@/constants'
import { UserContext } from '@/provider/userProvider'
import RouteLink from '../common/RouteLink'
import MyTasksPanel from './MyTasksPanel'

function SystemLinks({ systems }: { systems: IMySystemRef[] }) {
  return (
    <>
      {systems.map((system, index) => (
        <Fragment key={system.code}>
          {index > 0 && ', '}
          <RouteLink href={`/system/${encodeURIComponent(system.code)}`}>{system.name}</RouteLink>
        </Fragment>
      ))}
    </>
  )
}

function MySystemsContent() {
  const [role, setRole] = useState<TMySystemRole>('ALL')
  const [tab, setTab] = useState('tasks')
  const [retry, setRetry] = useState(0)
  const key = `${role}:${retry}`
  const [result, setResult] = useState<{
    key: string
    data: IMySystemsOverview | null
    error: string
    tasks: ITaskOverview | null
    tasksError: string
  } | null>(null)
  useEffect(() => {
    let mounted = true
    Promise.allSettled([getMySystems(role), getMyTasks(role)]).then(([systems, tasks]) => {
      if (!mounted) return
      const failure = systems.status === 'rejected' ? systems.reason : null
      const status = axios.isAxiosError(failure) ? failure.response?.status : undefined
      setResult({
        key,
        data: systems.status === 'fulfilled' ? systems.value : null,
        error:
          systems.status === 'fulfilled'
            ? ''
            : status === 403
              ? 'Innloggingen kunne ikke knyttes til en gyldig Entra-ID. Logg inn på nytt eller kontakt administrator.'
              : status === 401
                ? 'Innloggingen er utløpt. Logg inn på nytt for å se Min side.'
                : 'Kunne ikke hente Min side. Prøv igjen senere.',
        tasks: tasks.status === 'fulfilled' ? tasks.value : null,
        tasksError:
          tasks.status === 'rejected'
            ? 'Kunne ikke hente oppgavene. De andre fanene kan fortsatt brukes.'
            : '',
      })
    })
    return () => {
      mounted = false
    }
  }, [key, role])
  const current = result?.key === key ? result : null
  const data = current?.data

  return (
    <>
      <Select
        label='Min rolle'
        value={role}
        onChange={(event) => setRole(event.target.value as TMySystemRole)}
        className='my-6 max-w-md'
      >
        {Object.entries(mySystemRoles).map(([value, label]) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </Select>
      {!current && <Loader title='Henter Min side' />}
      {current?.error && (
        <Alert variant='error'>
          {current.error}
          <div className='mt-3'>
            <Button variant='secondary' size='small' onClick={() => setRetry((value) => value + 1)}>
              Prøv igjen
            </Button>
          </div>
        </Alert>
      )}
      {data && (
        <>
          {data.systems.length === 0 && (
            <Alert variant='info' className='my-4'>
              {role === 'ALL'
                ? 'Du er ikke registrert med en personrolle på noen systemer. Kontroller registreringene under Systemansvar hvis du mener noe mangler.'
                : 'Ingen systemer samsvarer med den valgte rollen. Velg «Alle mine roller» for å se hele utvalget ditt.'}
            </Alert>
          )}
          <Tabs value={tab} onChange={setTab}>
            <Tabs.List className='flex-wrap'>
              <Tabs.Tab
                value='tasks'
                label={`Mine oppgaver (${current?.tasks?.tasks.length ?? '–'})`}
              />
              <Tabs.Tab value='systems' label={`Systemer (${data.systems.length})`} />
              <Tabs.Tab value='processes' label={`Behandlinger (${data.processes.length})`} />
              <Tabs.Tab
                value='parties'
                label={`Databehandlere og leverandører (${data.parties.length})`}
              />
            </Tabs.List>
            <Tabs.Panel value='tasks'>
              {tab === 'tasks' && (
                <MyTasksPanel
                  overview={current?.tasks ?? null}
                  systems={data.systems}
                  error={current?.tasksError ?? ''}
                  onRetry={() => setRetry((value) => value + 1)}
                />
              )}
            </Tabs.Panel>
            <Tabs.Panel value='systems'>
              {tab === 'systems' && (
                <ul className='m-0 list-none divide-y divide-[var(--ax-border-neutral-subtle)] p-0'>
                  {data.systems.map((system) => (
                    <li key={system.code} className='space-y-3 py-5'>
                      <Heading level='2' size='small'>
                        <RouteLink href={`/system/${encodeURIComponent(system.code)}`}>
                          {system.name}
                        </RouteLink>
                      </Heading>
                      <div className='flex flex-wrap items-center gap-2'>
                        <BodyShort>Dine roller:</BodyShort>
                        {system.roles.map((value) => (
                          <Tag key={value} variant='neutral' size='small'>
                            {mySystemRoles[value]}
                          </Tag>
                        ))}
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </Tabs.Panel>
            <Tabs.Panel value='processes'>
              {tab === 'processes' && (
                <>
                  {data.processes.length === 0 && (
                    <BodyShort className='py-5'>
                      Ingen behandlinger er koblet til systemene i dette utvalget.
                    </BodyShort>
                  )}
                  <ul className='m-0 list-none divide-y divide-[var(--ax-border-neutral-subtle)] p-0'>
                    {data.processes.map((process) => (
                      <li key={process.id} className='space-y-3 py-5'>
                        <div className='flex flex-wrap items-center gap-3'>
                          <Heading level='2' size='small'>
                            <RouteLink href={`/process/${encodeURIComponent(process.id)}`}>
                              B{process.number} – {process.name}
                            </RouteLink>
                          </Heading>
                          {process.status === EProcessStatus.NEEDS_REVISION && (
                            <Tag variant='warning' size='small'>
                              Trenger revidering
                            </Tag>
                          )}
                        </div>
                        <BodyShort>
                          Bruker system: <SystemLinks systems={process.systems} />
                        </BodyShort>
                      </li>
                    ))}
                  </ul>
                </>
              )}
            </Tabs.Panel>
            <Tabs.Panel value='parties'>
              {tab === 'parties' && (
                <>
                  {data.parties.length === 0 && (
                    <BodyShort className='py-5'>
                      Ingen databehandlere eller leverandører er koblet til systemene og
                      behandlingene i dette utvalget.
                    </BodyShort>
                  )}
                  <ul className='m-0 list-none divide-y divide-[var(--ax-border-neutral-subtle)] p-0'>
                    {data.parties.map((party) => (
                      <li key={party.id} className='space-y-3 py-5'>
                        <Heading level='2' size='small'>
                          <RouteLink href={`/processor/${encodeURIComponent(party.id)}`}>
                            {party.name}
                          </RouteLink>
                        </Heading>
                        {party.supplierFor.length > 0 && (
                          <BodyShort>
                            Leverandør til: <SystemLinks systems={party.supplierFor} />
                          </BodyShort>
                        )}
                        {party.dataProcessorFor.length > 0 && (
                          <BodyShort>
                            Databehandler for:{' '}
                            {party.dataProcessorFor.map((process, index) => (
                              <Fragment key={process.id}>
                                {index > 0 && ', '}
                                <RouteLink href={`/process/${encodeURIComponent(process.id)}`}>
                                  B{process.number} – {process.name}
                                </RouteLink>
                              </Fragment>
                            ))}
                          </BodyShort>
                        )}
                      </li>
                    ))}
                  </ul>
                </>
              )}
            </Tabs.Panel>
          </Tabs>
        </>
      )}
    </>
  )
}

export default function MySystemsPage() {
  const user = useContext(UserContext)
  return (
    <main className='max-w-6xl space-y-4 p-6'>
      <Heading level='1' size='xlarge'>
        Min side
      </Heading>
      <BodyLong>
        Systemer der du er registrert som systemeier, systemadministrator, superbruker eller
        ressursperson på IT, med tilhørende behandlinger, databehandlere og leverandører.
      </BodyLong>
      {!user.isLoaded() ? (
        <Loader title='Henter brukerinformasjon' />
      ) : !user.isLoggedIn() ? (
        <Alert variant='info'>Logg inn for å se Min side.</Alert>
      ) : (
        <MySystemsContent key={`${user.getIdent()}:${user.getEmail()}`} />
      )}
    </main>
  )
}
