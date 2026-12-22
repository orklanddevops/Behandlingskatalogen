'use client'

import { Alert, BodyShort, Button, Heading, Loader, Select } from '@navikt/ds-react'
import { useContext, useEffect, useState } from 'react'
import {
  ISystemResponsibilityStatus,
  getSystemResponsibilityStatus,
} from '@/api/SystemResponsibilityApi'
import { EListName } from '@/constants/codelistConstant'
import { CodelistContext } from '@/provider/kodeverkProvider'
import { UserContext } from '@/provider/userProvider'
import AlphabeticList from '../common/AlphabeticList'

type TFilter = 'ALL' | 'WITHOUT_OWNER' | 'WITHOUT_ADMINISTRATOR' | 'OWNER_FOLLOW_UP'

export default function SystemListPage() {
  const { utils } = useContext(CodelistContext)
  const user = useContext(UserContext)
  const loggedIn = user.isLoggedIn()
  const userLoaded = user.isLoaded()
  const identity = user.getIdent()
  const canFilter = userLoaded && loggedIn
  const [filter, setFilter] = useState<TFilter>('ALL')
  const [retry, setRetry] = useState(0)
  const requestKey = `${identity}:${retry}`
  const [result, setResult] = useState<{
    key: string
    data: ISystemResponsibilityStatus | null
    failed: boolean
    loadedAt: number
  } | null>(null)

  useEffect(() => {
    if (!canFilter) return
    let mounted = true
    getSystemResponsibilityStatus()
      .then((data) => {
        if (mounted) setResult({ key: requestKey, data, failed: false, loadedAt: Date.now() })
      })
      .catch(() => {
        if (mounted) setResult({ key: requestKey, data: null, failed: true, loadedAt: Date.now() })
      })
    return () => {
      mounted = false
    }
  }, [canFilter, requestKey])

  const current = canFilter && result?.key === requestKey ? result : null
  const status = current?.data
  const activeFilter = canFilter ? filter : 'ALL'
  const codes = utils.getCodes(EListName.SYSTEM)
  const selectedCodes =
    status &&
    (activeFilter === 'WITHOUT_OWNER'
      ? status.withoutOwner
      : activeFilter === 'WITHOUT_ADMINISTRATOR'
        ? status.withoutAdministrator
        : status.ownerNeedsFollowUp)
  const allowedCodes = new Set(selectedCodes || [])
  const visible =
    activeFilter === 'ALL' ? codes : codes.filter((code) => allowedCodes.has(code.code))
  const ready = utils.isLoaded() && (activeFilter === 'ALL' || !!status)
  const stale =
    !!status?.run.lastSuccess &&
    (current?.loadedAt || 0) - new Date(status.run.lastSuccess).getTime() > 48 * 60 * 60 * 1000

  return (
    <>
      <Heading size='large'>Systemer</Heading>
      {canFilter && (
        <div className='my-6 space-y-3'>
          <Select
            label='Filtrer systemer'
            value={filter}
            onChange={(event) => setFilter(event.target.value as TFilter)}
            className='max-w-lg'
          >
            <option value='ALL'>Alle systemer</option>
            <option value='WITHOUT_OWNER'>Uten systemeier</option>
            <option value='WITHOUT_ADMINISTRATOR'>Uten systemadministrator</option>
            <option value='OWNER_FOLLOW_UP'>Systemeier må følges opp</option>
          </Select>
          {!current && <Loader title='Henter filtergrunnlag for systemansvar' />}
          {current?.failed && (
            <Alert variant='error'>
              Kunne ikke hente filtergrunnlaget for systemansvar. Velg «Alle systemer» for å se hele
              listen, eller prøv igjen.
              <div className='mt-3'>
                <Button
                  variant='secondary'
                  size='small'
                  onClick={() => setRetry((value) => value + 1)}
                >
                  Prøv igjen
                </Button>
              </div>
            </Alert>
          )}
          {activeFilter === 'WITHOUT_OWNER' && (
            <BodyShort>
              Viser systemer uten registrert systemeier, inkludert systemer uten systeminformasjon.
            </BodyShort>
          )}
          {activeFilter === 'WITHOUT_ADMINISTRATOR' && (
            <BodyShort>
              Viser systemer uten registrert systemadministrator, inkludert systemer uten
              systeminformasjon.
            </BodyShort>
          )}
          {activeFilter === 'OWNER_FOLLOW_UP' && status && (
            <>
              <BodyShort>
                Viser systemer der registrert systemeier er deaktivert eller bekreftet ikke finnes i
                Entra ID, basert på sist lagrede kontostatus.
              </BodyShort>
              {!status.enabled && (
                <Alert variant='info'>
                  Entra-kontrollen er deaktivert. Eventuelle treff bygger på tidligere lagret
                  kontostatus.
                </Alert>
              )}
              {(status.run.failed || stale) && (
                <Alert variant='warning'>
                  Kontrollen mot Entra ID er ufullstendig eller utdatert. Resultatene kan være
                  ufullstendige og bygger på sist kjente kontostatus.
                </Alert>
              )}
              {!status.run.lastSuccess && (
                <Alert variant='info'>
                  Ingen fullført Entra-kontroll uten oppslagsfeil er registrert ennå. Resultatene
                  kan være ufullstendige.
                </Alert>
              )}
            </>
          )}
        </div>
      )}
      {userLoaded && !loggedIn && (
        <BodyShort className='my-4'>
          Logg inn for å filtrere på systemeier og systemadministrator.
        </BodyShort>
      )}
      {!utils.isLoaded() && <Loader title='Henter systemer' />}
      {ready && (
        <>
          <BodyShort className='my-4' role='status'>
            Viser {visible.length} av {codes.length} systemer.
          </BodyShort>
          {visible.length > 0 ? (
            <AlphabeticList
              items={visible.map((code) => ({ id: code.code, label: code.shortName }))}
              baseUrl='/system/'
              columns={1}
            />
          ) : (
            <BodyShort>Ingen systemer samsvarer med valget.</BodyShort>
          )}
        </>
      )}
    </>
  )
}
