import { BodyShort, Button, Modal, TextField, Textarea } from '@navikt/ds-react'
import { ErrorMessage, Field, FieldProps, Form, Formik } from 'formik'
import { EListName, ESystemType, automaticCodePrefixes } from '@/constants/codelistConstant'
import { ICodeListFormValues } from '../../../constants'
import { codeListSchema } from '../../common/schemaValidation'
import OrganizationNumberField from './OrganizationNumberField'
import SystemTypeField from './SystemTypeField'

type TModalCreateProps = {
  title: string
  list: string
  isOpen: boolean
  errorOnCreate: any | undefined
  submit: (code: ICodeListFormValues) => Promise<void>
  onClose: () => void
}

interface ISubmitValues {
  list: string
  code: string
  shortName: string
  description: string
  organizationNumber?: string | null
  systemType?: ESystemType | null
}

const CreateCodeListModal = ({
  isOpen,
  title,
  list,
  errorOnCreate,
  onClose,
  submit,
}: TModalCreateProps) => (
  <Modal
    className='px-8'
    width='medium'
    open={isOpen}
    header={{ heading: title, closeButton: false }}
    onClose={() => onClose()}
  >
    <div>
      <Formik
        key={list + String(isOpen)}
        validateOnChange={false}
        validateOnBlur={false}
        onSubmit={async (values: ISubmitValues) => {
          await submit(values)
        }}
        initialValues={{
          list: list,
          code: '',
          shortName: '',
          description: '',
          organizationNumber: list === EListName.THIRD_PARTY ? '' : undefined,
          systemType: list === EListName.SYSTEM ? ESystemType.SYSTEM : undefined,
        }}
        validationSchema={codeListSchema(true)}
      >
        {({ errors, submitForm, isSubmitting }) => (
          <Form>
            <Modal.Body>
              {automaticCodePrefixes[list as EListName] ? (
                <BodyShort>
                  ID tildeles automatisk ved lagring, for eksempel{' '}
                  {automaticCodePrefixes[list as EListName]}-123.
                </BodyShort>
              ) : (
                <Field name='code'>
                  {({ field }: FieldProps) => (
                    <TextField
                      type='text'
                      className='w-full'
                      {...field}
                      label='Kode'
                      description={
                        list === EListName.NATIONAL_LAW
                          ? 'Bruk Lovdata-ID som kode, for eksempel LOV_2025_06_20_107.'
                          : 'Bruk store bokstaver (A–Z), tall (0–9) og understrek (_).'
                      }
                      error={errors.code && <ErrorMessage name='code' />}
                    />
                  )}
                </Field>
              )}
              {list === EListName.SYSTEM && <SystemTypeField />}
              {list === EListName.THIRD_PARTY && <OrganizationNumberField />}
              <Field name='shortName'>
                {({ field }: FieldProps) => (
                  <TextField
                    type='text'
                    className='w-full mt-4'
                    {...field}
                    label='Navn'
                    error={errors.shortName && <ErrorMessage name='shortName' />}
                  />
                )}
              </Field>
              <Field name='description'>
                {({ field }: FieldProps) => (
                  <Textarea
                    className='w-full mt-4'
                    {...field}
                    label='Beskrivelse'
                    description={
                      list === EListName.NATIONAL_LAW
                        ? 'Beskriv kort hva loven regulerer og dens relevans for kommunen.'
                        : undefined
                    }
                    minRows={6}
                    error={errors.description && <ErrorMessage name='description' />}
                  />
                )}
              </Field>
            </Modal.Body>
            <Modal.Footer>
              {errorOnCreate && <BodyShort>{errorOnCreate}</BodyShort>}
              <div className='flex justify-end mt-6 gap-2'>
                <Button variant='secondary' type='button' onClick={() => onClose()}>
                  Avbryt
                </Button>
                <Button variant='primary' type='button' onClick={submitForm} loading={isSubmitting}>
                  Lagre
                </Button>
              </div>
            </Modal.Footer>
          </Form>
        )}
      </Formik>
    </div>
  </Modal>
)

export default CreateCodeListModal
