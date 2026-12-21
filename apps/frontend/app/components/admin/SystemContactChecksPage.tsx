'use client'

import {
  Alert,
  BodyLong,
  BodyShort,
  Button,
  Heading,
  Loader,
  Select,
  Table,
  TextField,
} from '@navikt/ds-react'
import { useContext, useEffect, useState } from 'react'
import {
  IContactCheckResponse,
  checksAreStale,
  contactDateText,
  contactStatusText,
  getContactChecks,
  runContactChecks,
} from '@/api/SystemContactCheckApi'
import { UserContext } from '@/provider/userProvider'
import RouteLink from '../common/RouteLink'

export default function SystemContactChecksPage() {
  const user = useContext(UserContext)
  const admin = user.isAdmin()
  const [response, setResponse] = useState<IContactCheckResponse | null>(null)
  const [error, setError] = useState('')
  const [starting, setStarting] = useState(false)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('ALL')
  const active = !!(response?.queued || response?.overview.run.running)
  useEffect(() => {
    if (!admin) return
    let mounted = true
    const load = async () => {
      try {
        const value = await getContactChecks()
        if (mounted) {
          setResponse(value)
          setError('')
        }
      } catch {
        if (mounted)
          setError(
            'Kunne ikke hente kontrolloversikten. Kontroller innlogging og administratortilgang.'
          )
      }
    }
    void load()
    const timer = active ? setInterval(() => void load(), 5000) : undefined
    return () => {
      mounted = false
      if (timer) clearInterval(timer)
    }
  }, [admin, active])
  const start = async () => {
    setStarting(true)
    setError('')
    try {
      setResponse(await runContactChecks())
    } catch {
      setError('Kunne ikke starte kontrollen. Prøv igjen senere.')
    } finally {
      setStarting(false)
    }
  }
  if (!user.isLoaded()) return <Loader title='Henter brukerinformasjon' />
  if (!admin)
    return <Alert variant='info'>Denne siden er bare tilgjengelig for administratorer.</Alert>
  const overview = response?.overview
  const findings =
    overview?.findings.filter(
      (finding) =>
        (status === 'ALL' ||
          (status === 'ERROR' ? finding.lookupFailed : finding.status === status)) &&
        [finding.systemCode, finding.systemName, finding.name, finding.email, finding.role]
          .join(' ')
          .toLocaleLowerCase('nb-NO')
          .includes(query.trim().toLocaleLowerCase('nb-NO'))
    ) ?? []

  return (
    <main className='space-y-6 p-6'>
      <Heading level='1' size='xlarge'>
        Personkoblinger på systemer
      </Heading>
      <BodyLong>
        Nattlig kontroll av systemeiere, systemadministratorer, superbrukere og ressurspersoner på
        IT mot Entra ID. Eldre registreringer av teknisk drifter kontrolleres også. Navn,
        kontaktopplysninger og ansvar endres ikke automatisk.
      </BodyLong>
      {error && <Alert variant='error'>{error}</Alert>}
      {!overview && !error && <Loader title='Henter personkoblinger' />}
      {overview && (
        <>
          <BodyShort>
            Siste fullførte kontroll uten oppslagsfeil: {contactDateText(overview.run.lastSuccess)}.
          </BodyShort>
          <BodyShort>
            Siste forsøk: {contactDateText(overview.run.lastAttempt)}. {overview.totalBindings}{' '}
            personkoblinger registrert.
          </BodyShort>
          {!overview.enabled && (
            <Alert variant='info'>
              Automatisk kontroll er deaktivert. Entra-integrasjonen og kontokontrollen må være
              aktivert på serveren.
            </Alert>
          )}
          {(overview.run.failed || checksAreStale(overview)) && (
            <Alert variant='warning'>
              Kontrollen er ufullstendig eller utdatert. Tidligere kontostatus er beholdt. En
              oppslagsfeil betyr ikke at kontoen er slettet.
            </Alert>
          )}
          {active && <BodyShort role='status'>Kontroll mot Entra ID pågår.</BodyShort>}
          <Button
            variant='secondary'
            loading={starting}
            disabled={active || !overview.enabled}
            onClick={() => void start()}
          >
            Kontroller nå
          </Button>
          <BodyShort>
            En konto som ikke finnes, bekreftes ved to oppslag med minst 12 timers mellomrom.
            Kontroller som feiler, gir ikke bekreftelse på at kontoen mangler.
          </BodyShort>
          <div className='flex flex-wrap items-end gap-4'>
            <TextField
              label='Søk i personkoblinger'
              value={query}
              onChange={(event) => setQuery(event.target.value)}
            />
            <Select
              label='Kontostatus'
              value={status}
              onChange={(event) => setStatus(event.target.value)}
            >
              <option value='ALL'>Alle som må følges opp</option>
              <option value='DISABLED'>Deaktivert</option>
              <option value='MISSING'>Finnes ikke i Entra ID</option>
              <option value='PENDING_MISSING'>Avventer bekreftelse</option>
              <option value='UNVERIFIABLE'>Kan ikke kontrolleres automatisk</option>
              <option value='NOT_CHECKED'>Ikke kontrollert</option>
              <option value='ERROR'>Oppslagsfeil</option>
            </Select>
          </div>
          <BodyShort role='status'>{findings.length} personkoblinger i visningen.</BodyShort>
          <div className='overflow-x-auto'>
            <Table>
              <Table.Header>
                <Table.Row>
                  {['System', 'Rolle', 'Person', 'Kontostatus', 'Siste vellykkede oppslag'].map(
                    (label) => (
                      <Table.HeaderCell key={label} scope='col'>
                        {label}
                      </Table.HeaderCell>
                    )
                  )}
                </Table.Row>
              </Table.Header>
              <Table.Body>
                {findings.map((finding, index) => (
                  <Table.Row
                    key={`${finding.systemCode}-${finding.role}-${finding.personId}-${index}`}
                  >
                    <Table.DataCell>
                      <RouteLink href={`/system/${encodeURIComponent(finding.systemCode)}`}>
                        {finding.systemName || finding.systemCode} ({finding.systemCode})
                      </RouteLink>
                    </Table.DataCell>
                    <Table.DataCell>{finding.role}</Table.DataCell>
                    <Table.DataCell>
                      {finding.name || finding.personId || 'Ukjent person'}
                      {finding.email && <BodyShort>{finding.email}</BodyShort>}
                    </Table.DataCell>
                    <Table.DataCell>{contactStatusText(finding)}</Table.DataCell>
                    <Table.DataCell>{contactDateText(finding.lastSuccess)}</Table.DataCell>
                  </Table.Row>
                ))}
              </Table.Body>
            </Table>
          </div>
        </>
      )}
    </main>
  )
}
