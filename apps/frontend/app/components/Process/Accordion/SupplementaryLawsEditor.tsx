import { DocPencilIcon, PlusIcon, TrashIcon } from '@navikt/aksel-icons'
import { Alert, Button, TextField, UNSAFE_Combobox } from '@navikt/ds-react'
import { useState } from 'react'
import { EListName } from '@/constants/codelistConstant'
import { ICodelistProps } from '@/provider/kodeverkProvider'
import { ISupplementaryLawFormValues } from '../../../constants'
import { LegalBasisView } from '../../common/LegalBasis'

interface ISupplementaryLawsEditorProps {
  laws: ISupplementaryLawFormValues[]
  onChange: (laws: ISupplementaryLawFormValues[]) => void
  onDraftChange: (open: boolean) => void
  codelistUtils: ICodelistProps
}

const SupplementaryLawsEditor = ({
  laws,
  onChange,
  onDraftChange,
  codelistUtils,
}: ISupplementaryLawsEditorProps) => {
  const [draft, setDraft] = useState<ISupplementaryLawFormValues | null>(null)
  const [editing, setEditing] = useState<number>()
  const [attempted, setAttempted] = useState(false)
  const lawOptions = codelistUtils.getParsedOptions(EListName.NATIONAL_LAW).map((law) => ({
    label: law.label,
    value: law.id,
  }))

  const start = (index?: number) => {
    setEditing(index)
    setDraft(index === undefined ? { nationalLaw: '', description: '' } : { ...laws[index] })
    setAttempted(false)
    onDraftChange(true)
  }
  const close = () => {
    setDraft(null)
    setEditing(undefined)
    setAttempted(false)
    onDraftChange(false)
  }
  const save = () => {
    setAttempted(true)
    if (!draft?.nationalLaw || !draft.description?.trim()) return
    onChange(
      editing === undefined ? [...laws, draft] : laws.map((law, i) => (i === editing ? draft : law))
    )
    close()
  }

  return (
    <div className='mt-4 w-full'>
      <div className='flex flex-col gap-4'>
        {laws.map((law, index) => (
          <div key={index} className='flex w-full items-start justify-between gap-2'>
            <LegalBasisView
              legalBasisForm={{ supplementaryLaws: [law] }}
              codelistUtils={codelistUtils}
            />
            <div className='flex shrink-0'>
              <Button
                type='button'
                variant='tertiary'
                size='small'
                aria-label={`Rediger hjemmel ${index + 1}`}
                disabled={draft !== null}
                onClick={() => start(index)}
              >
                <DocPencilIcon aria-hidden />
              </Button>
              <Button
                type='button'
                variant='tertiary'
                size='small'
                aria-label={`Fjern hjemmel ${index + 1}`}
                disabled={draft !== null}
                onClick={() => onChange(laws.filter((_, i) => i !== index))}
              >
                <TrashIcon aria-hidden />
              </Button>
            </div>
          </div>
        ))}
      </div>
      {draft ? (
        <div className='mt-4 flex flex-col gap-4'>
          <UNSAFE_Combobox
            label='Lov eller forskrift'
            description='Skriv for å søke i lover og forskrifter.'
            options={lawOptions}
            allowNewValues={false}
            selectedOptions={
              draft.nationalLaw
                ? [
                    {
                      value: draft.nationalLaw,
                      label:
                        lawOptions.find((law) => law.value === draft.nationalLaw)?.label ||
                        codelistUtils.getShortname(EListName.NATIONAL_LAW, draft.nationalLaw),
                    },
                  ]
                : []
            }
            error={attempted && !draft.nationalLaw ? 'Velg lov eller forskrift' : undefined}
            onToggleSelected={(value, selected) =>
              setDraft({ ...draft, nationalLaw: selected ? value : '' })
            }
          />
          <TextField
            label='Paragraf og forklaring'
            description='Angi paragraf (§) eller kapittel og eventuelt en forklaring.'
            value={draft.description || ''}
            error={
              attempted && !draft.description?.trim() ? 'Angi paragraf og forklaring' : undefined
            }
            onChange={(event) => setDraft({ ...draft, description: event.target.value })}
          />
          <div className='flex justify-end gap-2'>
            <Button type='button' variant='tertiary' size='small' onClick={close}>
              Avbryt hjemmel
            </Button>
            <Button type='button' variant='secondary' size='small' onClick={save}>
              {editing === undefined ? 'Legg til hjemmel' : 'Oppdater hjemmel'}
            </Button>
          </div>
          <Alert variant='info' size='small'>
            Fullfør eller avbryt hjemmelen før du lagrer behandlingsgrunnlaget.
          </Alert>
        </div>
      ) : (
        <Button
          className='mt-4'
          type='button'
          variant='tertiary'
          size='small'
          icon={<PlusIcon aria-hidden />}
          onClick={() => start()}
        >
          Legg til lov eller forskrift
        </Button>
      )}
    </div>
  )
}

export default SupplementaryLawsEditor
