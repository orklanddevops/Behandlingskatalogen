'use client'

import { Alert, BodyShort, Button, Heading, Link, Loader, TextField } from '@navikt/ds-react'
import axios from 'axios'
import { FormEvent, useContext, useEffect, useState } from 'react'
import {
  ITask,
  ITaskConfiguration,
  ITaskSettings,
  confirmTaskMail,
  enableTaskMail,
  getTaskSettings,
  getUnassignedTasks,
  saveTaskSettings,
  testTaskMail,
} from '@/api/TaskApi'
import { UserContext } from '@/provider/userProvider'
import EmployeePicker from '../../SystemInformation/EmployeePicker'
import RouteLink from '../../common/RouteLink'

export default function TaskSettingsPanel() {
  const user = useContext(UserContext)
  const admin = user.isAdmin()
  const [view, setView] = useState<ITaskSettings | null>(null)
  const [draft, setDraft] = useState<ITaskConfiguration | null>(null)
  const [unassigned, setUnassigned] = useState<ITask[] | null>(null)
  const [error, setError] = useState('')
  const [queueError, setQueueError] = useState('')
  const [busy, setBusy] = useState(false)
  const [success, setSuccess] = useState('')
  const [retry, setRetry] = useState(0)
  useEffect(() => {
    if (!admin) return
    let mounted = true
    getTaskSettings()
      .then((data) => {
        if (mounted) {
          setView(data)
          setDraft(data.data)
          setError('')
        }
      })
      .catch(() => {
        if (mounted) setError('Kunne ikke hente de utvidede innstillingene.')
      })
    getUnassignedTasks()
      .then((data) => {
        if (mounted) {
          setUnassigned(data)
          setQueueError('')
        }
      })
      .catch(() => {
        if (mounted) setQueueError('Kunne ikke hente oppgaver uten ansvarlig.')
      })
    return () => {
      mounted = false
    }
  }, [admin, retry])
  const update = <K extends keyof ITaskConfiguration>(key: K, value: ITaskConfiguration[K]) =>
    setDraft((current) => current && { ...current, [key]: value })
  const operate = async (
    action: () => Promise<ITaskSettings>,
    message: string,
    replaceDraft = false
  ) => {
    setBusy(true)
    setError('')
    setSuccess('')
    try {
      const data = await action()
      setView(data)
      if (replaceDraft) setDraft(data.data)
      setSuccess(message)
    } catch (failure) {
      const code = axios.isAxiosError(failure) ? failure.response?.status : undefined
      setError(
        code === 409
          ? 'Oppsettet er endret eller testen er utløpt. Last inn på nytt og test gjeldende oppsett.'
          : code === 400
            ? 'Kontroller feltene, den aktive Entra-brukeren og at avsender er en kommuneadresse.'
            : 'Kunne ikke fullføre handlingen. Kontroller innlogging, Graph-tilgang og oppsett. Innholdet i skjemaet er beholdt.'
      )
    } finally {
      setBusy(false)
    }
  }
  const save = (event: FormEvent) => {
    event.preventDefault()
    if (view && draft)
      void operate(() => saveTaskSettings(draft, view.version), 'Innstillingene er lagret.', true)
  }
  if (!admin)
    return (
      <BodyShort className='mt-8'>
        De utvidede innstillingene krever administratortilgang.
      </BodyShort>
    )
  const dirty = !!view && !!draft && JSON.stringify(view.data) !== JSON.stringify(draft)
  return (
    <section className='mt-10 space-y-6 border-t pt-8'>
      <Heading level='2' size='large'>
        Personvern, revisjon og e-post
      </Heading>
      {error && <Alert variant='error'>{error}</Alert>}
      {success && (
        <Alert variant='success' role='status'>
          {success}
        </Alert>
      )}
      {!view && !error && <Loader title='Henter utvidede innstillinger' />}
      <Button
        variant='tertiary'
        size='small'
        disabled={busy}
        onClick={() => setRetry((value) => value + 1)}
      >
        Last inn utvidede innstillinger på nytt
      </Button>
      {view && draft && (
        <>
          <form onSubmit={save} className='space-y-6'>
            <fieldset disabled={busy} className='m-0 space-y-6 border-0 p-0'>
              <legend className='sr-only'>Felles innstillinger</legend>
              <Heading level='3' size='medium'>
                Personvernombud
              </Heading>
              <EmployeePicker
                id='privacy-officer'
                label='Personvernombud fra Entra ID'
                value={draft.privacyOfficer ? [draft.privacyOfficer] : []}
                onChange={(contacts) => update('privacyOfficer', contacts[0] ?? null)}
              />
              <TextField
                label='Funksjonsadresse til personvernombudet'
                type='email'
                maxLength={254}
                value={draft.privacyAddress}
                onChange={(event) => update('privacyAddress', event.target.value)}
              />
              <BodyShort>
                Funksjonsadressen brukes til «Kontakt personvernombudet». Personvalget gir ingen nye
                tilgangsrettigheter.
              </BodyShort>
              <Heading level='3' size='medium'>
                Revisjon
              </Heading>
              <TextField
                label='Revisjonsintervall i måneder'
                type='number'
                min={1}
                max={60}
                required
                value={draft.revisionIntervalMonths}
                onChange={(event) => update('revisionIntervalMonths', Number(event.target.value))}
              />
              <TextField
                label='Påminnelse før revisjonsfrist, i dager'
                type='number'
                min={0}
                max={365}
                required
                value={draft.reminderDays}
                onChange={(event) => update('reminderDays', Number(event.target.value))}
              />
              <BodyShort>
                Intervallet brukes ved nye behandlinger og bekreftet gjennomgang. Eksisterende
                frister beholdes.
              </BodyShort>
              <Heading level='3' size='medium'>
                Microsoft Graph
              </Heading>
              <BodyShort>
                Server og autentisering: Microsoft Graph med applikasjonstilgang. Hemmeligheter
                konfigureres på serveren.
              </BodyShort>
              <BodyShort>
                Applikasjonsinnlogging:{' '}
                {view.credentialsConfigured
                  ? 'Konfigurert'
                  : 'Ikke konfigurert eller deaktivert på serveren'}
                .
              </BodyShort>
              <TextField
                label='Avsenderadresse'
                type='email'
                maxLength={254}
                value={draft.senderAddress}
                onChange={(event) => update('senderAddress', event.target.value)}
                description='Dedikert postkasse i Orkland kommune.'
              />
              <TextField
                label='Avsendernavn'
                maxLength={160}
                value={draft.senderName}
                onChange={(event) => update('senderName', event.target.value)}
              />
              <TextField
                label='Svaradresse'
                type='email'
                maxLength={254}
                value={draft.replyTo}
                onChange={(event) => update('replyTo', event.target.value)}
              />
              <Button type='submit' loading={busy}>
                Lagre felles oppsett
              </Button>
            </fieldset>
          </form>
          <div className='space-y-4'>
            <Heading level='3' size='medium'>
              Test og aktivering
            </Heading>
            <BodyShort>
              Utsending:{' '}
              {view.available
                ? 'Aktivert og bekreftet'
                : view.failed
                  ? 'Satt på pause etter feil'
                  : view.verified
                    ? 'Bekreftet, men deaktivert'
                    : 'Avventer oppsett og bekreftelse'}
              .
            </BodyShort>
            <BodyShort>
              Et godkjent Graph-svar bekrefter at meldingen er akseptert. Bekreft mottak først når
              testmeldingen er kommet frem til deg.
            </BodyShort>
            {dirty && <Alert variant='info'>Lagre skjemaet før du tester eller aktiverer.</Alert>}
            <div className='flex flex-wrap gap-3'>
              <Button
                variant='secondary'
                disabled={busy || dirty || !view.credentialsConfigured || !view.data.senderAddress}
                onClick={() =>
                  void operate(
                    testTaskMail,
                    'Testmeldingen er akseptert av Graph. Kontroller innboksen og bekreft mottak.'
                  )
                }
              >
                Send testmelding til meg
              </Button>
              <Button
                disabled={busy || dirty || !view.canConfirm || !view.testId}
                onClick={() =>
                  view.testId &&
                  void operate(
                    () => confirmTaskMail(view.testId!),
                    'Mottak bekreftet. Ukentlig oppsummering er aktivert.'
                  )
                }
              >
                Bekreft mottak og aktiver
              </Button>
              <Button
                variant='secondary'
                disabled={busy || dirty || (!view.enabled && !view.verified)}
                onClick={() =>
                  void operate(
                    () => enableTaskMail(!view.enabled),
                    view.enabled ? 'Utsending er deaktivert.' : 'Utsending er aktivert.'
                  )
                }
              >
                {view.enabled ? 'Stans utsending' : 'Aktiver bekreftet oppsett'}
              </Button>
            </div>
            <BodyShort>
              Endring av avsender eller autentisering krever ny test. Ukentlig oppsummering sendes
              normalt mandag kl. 08.00 til brukere som selv har meldt seg på.
            </BodyShort>
            <Link href='/mine-systemer'>Åpne Min side</Link>
          </div>
        </>
      )}
      <Heading level='2' size='medium'>
        Oppgaver uten ansvarlig
      </Heading>
      {queueError && <Alert variant='error'>{queueError}</Alert>}
      {unassigned && (
        <>
          <BodyShort>
            {unassigned.length} systemer har ingen identifiserbar systemeier eller
            systemadministrator som kan følges opp.
          </BodyShort>
          <ul className='space-y-2'>
            {unassigned.map((task) => (
              <li key={task.key}>
                <RouteLink href={task.href}>
                  {task.target}: {task.title}
                </RouteLink>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  )
}
