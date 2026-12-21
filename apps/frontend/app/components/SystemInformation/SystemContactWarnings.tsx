'use client'

import { Alert, BodyShort } from '@navikt/ds-react'
import { useEffect, useState } from 'react'
import {
  IContactOverview,
  checksAreStale,
  contactDateText,
  contactStatusText,
  getSystemContactChecks,
} from '@/api/SystemContactCheckApi'

export default function SystemContactWarnings({
  systemCode,
  version,
}: {
  systemCode: string
  version?: number | null
}) {
  const [result, setResult] = useState<{
    code: string
    version?: number | null
    overview: IContactOverview | null
    failed: boolean
  } | null>(null)
  useEffect(() => {
    let mounted = true
    getSystemContactChecks(systemCode)
      .then((overview) => {
        if (mounted) setResult({ code: systemCode, version, overview, failed: false })
      })
      .catch(() => {
        if (mounted) setResult({ code: systemCode, version, overview: null, failed: true })
      })
    return () => {
      mounted = false
    }
  }, [systemCode, version])
  const current = result?.code === systemCode && result.version === version ? result : null
  const overview = current?.overview
  const failed = current?.failed

  if (failed)
    return (
      <Alert variant='info' className='mb-6'>
        Kontostatus kunne ikke hentes. Lagrede personopplysninger er beholdt.
      </Alert>
    )
  if (!overview) return null
  if (!overview.enabled)
    return (
      <Alert variant='info' className='mb-6'>
        Automatisk kontroll av personkoblinger mot Entra ID er deaktivert.
      </Alert>
    )
  const findings = overview.findings.filter((finding) => finding.status !== 'NOT_CHECKED')
  return (
    <div className='mb-6 space-y-3'>
      {(overview.run.failed || checksAreStale(overview)) && (
        <Alert variant='warning'>
          Kontrollen mot Entra ID er ufullstendig eller utdatert. Siste fullførte kontroll uten
          oppslagsfeil: {contactDateText(overview.run.lastSuccess)}.
        </Alert>
      )}
      {findings.length > 0 && (
        <Alert variant='warning'>
          <BodyShort weight='semibold'>Personkoblinger må følges opp</BodyShort>
          <ul className='my-2 list-disc pl-6'>
            {findings.map((finding, index) => (
              <li key={`${finding.role}-${finding.personId}-${index}`}>
                {finding.role}: {finding.name || finding.personId || 'Ukjent person'} –{' '}
                {contactStatusText(finding)}.
              </li>
            ))}
          </ul>
          <BodyShort>
            Kontroller ansvarsfordelingen og oppdater personkoblingene ved behov. Lagrede
            opplysninger er beholdt.
          </BodyShort>
        </Alert>
      )}
      {overview.findings.some((finding) => finding.status === 'NOT_CHECKED') && (
        <Alert variant='info'>
          En eller flere personkoblinger er ikke kontrollert mot Entra ID ennå.
        </Alert>
      )}
    </div>
  )
}
