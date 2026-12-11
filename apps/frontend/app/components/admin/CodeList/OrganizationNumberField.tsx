import { TextField } from '@navikt/ds-react'
import { Field, FieldProps } from 'formik'

const OrganizationNumberField = () => (
  <Field name='organizationNumber'>
    {({ field, meta }: FieldProps) => (
      <TextField
        {...field}
        value={field.value || ''}
        label='Organisasjonsnummer (valgfritt)'
        description='9 sifre. Mellomrom fjernes ved lagring.'
        inputMode='numeric'
        className='mt-4'
        error={meta.error}
      />
    )}
  </Field>
)

export default OrganizationNumberField
