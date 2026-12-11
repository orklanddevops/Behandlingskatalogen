import { Select } from '@navikt/ds-react'
import { Field, FieldProps } from 'formik'
import { ESystemType, systemTypeLabels } from '@/constants/codelistConstant'

const SystemTypeField = () => (
  <Field name='systemType'>
    {({ field, meta }: FieldProps) => (
      <Select {...field} value={field.value || ''} label='Type' className='mt-4' error={meta.error}>
        <option value='' disabled>
          Ikke angitt
        </option>
        {Object.values(ESystemType).map((type) => (
          <option key={type} value={type}>
            {systemTypeLabels[type]}
          </option>
        ))}
      </Select>
    )}
  </Field>
)

export default SystemTypeField
