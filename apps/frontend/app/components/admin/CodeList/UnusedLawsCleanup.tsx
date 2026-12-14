'use client'

import { TrashIcon } from '@navikt/aksel-icons'
import { Alert, BodyShort, Button, Modal } from '@navikt/ds-react'
import { isAxiosError } from 'axios'
import { useState } from 'react'
import { IUnusedLawsPreview, deleteUnusedLaws, previewUnusedLaws } from '@/api/LawCleanupApi'

const UnusedLawsCleanup = ({ refresh }: { refresh: () => Promise<void> }) => {
  const [open, setOpen] = useState(false)
  const [preview, setPreview] = useState<IUnusedLawsPreview>()
  const [busy, setBusy] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  const loadPreview = async () => {
    setOpen(true)
    setBusy(true)
    setError('')
    setMessage('')
    setPreview(undefined)
    try {
      setPreview(await previewUnusedLaws())
    } catch {
      setError('Kunne ikke kontrollere hvilke lover som er i bruk. Prøv igjen.')
    } finally {
      setBusy(false)
    }
  }

  const remove = async () => {
    if (!preview || deleting) return
    setDeleting(true)
    setError('')
    try {
      const result = await deleteUnusedLaws(preview.token)
      setOpen(false)
      setPreview(undefined)
      setMessage(
        `${result.deleted} ${result.deleted === 1 ? 'ubrukt lovoppføring' : 'ubrukte lovoppføringer'} er fjernet.`
      )
      try {
        await refresh()
      } catch {
        setMessage(
          `${result.deleted} ${result.deleted === 1 ? 'ubrukt lovoppføring' : 'ubrukte lovoppføringer'} er fjernet. Last siden på nytt for å oppdatere listen.`
        )
      }
    } catch (e) {
      setPreview(undefined)
      setError(
        isAxiosError(e) && e.response?.status === 409
          ? 'Lovene eller bruken er endret. Kontroller på nytt før du sletter.'
          : 'Slettingen ble ikke bekreftet. Kontroller listen på nytt før du prøver igjen.'
      )
    } finally {
      setDeleting(false)
    }
  }

  return (
    <>
      <Button
        icon={<TrashIcon aria-hidden />}
        variant='tertiary'
        onClick={loadPreview}
        disabled={busy || deleting}
      >
        Fjern ubrukte lover
      </Button>
      {message && (
        <Alert variant='success' className='basis-full mt-4'>
          {message}
        </Alert>
      )}
      <Modal
        open={open}
        onClose={() => {
          if (!deleting) setOpen(false)
        }}
        header={{ heading: 'Fjern ubrukte lover', closeButton: !deleting }}
        width='medium'
      >
        <Modal.Body>
          <BodyShort spacing>
            Dette gjelder lover og forskrifter under Nasjonale lover. Oppføringer som brukes i
            behandlinger, opplysningskoblinger eller utleveringer, også avsluttede oppføringer,
            beholdes. Lovdatas søkeregister beholdes, og lover kan importeres på nytt senere.
          </BodyShort>
          {busy && <BodyShort>Kontrollerer bruk …</BodyShort>}
          {error && <Alert variant='error'>{error}</Alert>}
          {preview && (
            <>
              <BodyShort>
                {preview.candidates.length} av {preview.total} lovoppføringer kan fjernes.
              </BodyShort>
              {preview.candidates.length > 0 ? (
                <>
                  <BodyShort spacing>
                    Disse oppføringene slettes fra kodeverket når du bekrefter:
                  </BodyShort>
                  <ul
                    className='list-disc pl-6 max-h-64 overflow-auto'
                    aria-label='Lovoppføringer som fjernes'
                  >
                    {preview.candidates.map((entry) => (
                      <li key={entry.code}>
                        {entry.shortName} ({entry.code})
                      </li>
                    ))}
                  </ul>
                </>
              ) : (
                <BodyShort>Ingen ubrukte lover å fjerne.</BodyShort>
              )}
            </>
          )}
        </Modal.Body>
        <Modal.Footer>
          {preview ? (
            <Button
              variant='danger'
              loading={deleting}
              disabled={busy || deleting || !preview.candidates.length}
              aria-label='Bekreft sletting av ubrukte lover'
              onClick={remove}
            >
              Bekreft sletting
            </Button>
          ) : (
            <Button onClick={loadPreview} loading={busy}>
              Kontroller på nytt
            </Button>
          )}
          <Button variant='secondary' disabled={deleting} onClick={() => setOpen(false)}>
            Avbryt
          </Button>
        </Modal.Footer>
      </Modal>
    </>
  )
}

export default UnusedLawsCleanup
