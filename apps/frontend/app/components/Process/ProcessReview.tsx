import { BodyShort, Checkbox } from '@navikt/ds-react'
import { EProcessStatus } from '@/constants'
import DataText from '../common/DataText'

interface IReviewDates {
  lastReviewedDate?: string | null
  nextReviewDate?: string | null
}
const dateText = (value?: string | null) =>
  value
    ? new Intl.DateTimeFormat('nb-NO', { dateStyle: 'long' }).format(new Date(`${value}T12:00:00`))
    : 'Ikke registrert'

export function ProcessReviewDates({ lastReviewedDate, nextReviewDate }: IReviewDates) {
  return (
    <>
      <DataText label='Sist revidert' text={dateText(lastReviewedDate)} />
      <DataText label='Neste revisjonsfrist' text={dateText(nextReviewDate)} />
    </>
  )
}

export function AnnualReviewConfirmation({
  status,
  checked,
  onChange,
}: {
  status?: EProcessStatus
  checked: boolean
  onChange: (checked: boolean) => void
}) {
  return (
    <div className='mt-4 space-y-3'>
      <BodyShort>
        Når status endres til «Ferdig dokumentert», registreres dagens dato som sist revidert og
        neste revisjonsfrist settes ett år frem. Vanlige endringer flytter ikke revisjonsfristen.
      </BodyShort>
      {status === EProcessStatus.COMPLETED && (
        <Checkbox checked={checked} onChange={(event) => onChange(event.target.checked)}>
          Jeg har gjennomgått behandlingen. Registrer en ny årlig gjennomgang ved lagring.
        </Checkbox>
      )}
    </div>
  )
}
