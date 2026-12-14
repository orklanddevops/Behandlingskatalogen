'use client'

import { PlusIcon } from '@navikt/aksel-icons'
import { Alert, Button, Heading, Loader, Select } from '@navikt/ds-react'
import Link from 'next/link'
import { useParams } from 'next/navigation'
import { ChangeEvent, useContext, useEffect, useState } from 'react'
import {
  EListName,
  ICode,
  IMakeIdLabelForAllCodeListsProps,
  isOrganisationList,
} from '@/constants/codelistConstant'
import { CodelistContext } from '@/provider/kodeverkProvider'
import { IUserContext, UserContext } from '@/provider/userProvider'
import { TNavigateFunction, useNavigate } from '@/util/router'
import { createCodelist } from '../../../api/GetAllApi'
import { ICodeListFormValues } from '../../../constants'
import CodeListTable from './CodeListStyledTable'
import CreateCodeListModal from './ModalCreateCodeList'
import UnusedLawsCleanup from './UnusedLawsCleanup'

const CodeListPage = () => {
  const params: Readonly<
    Partial<{
      listname?: string
    }>
  > = useParams<{ listname?: string }>()
  const navigate: TNavigateFunction = useNavigate()
  const codelist = useContext(CodelistContext)
  const user: IUserContext = useContext(UserContext)

  const [loading, setLoading] = useState(true)
  const [listname, setListname] = useState(params.listname)
  const [createCodeListModal, setCreateCodeListModal] = useState(false)
  const [errorOnResponse, setErrorOnResponse] = useState(null)
  const isSupportedList = Object.values(EListName).includes(listname as EListName)

  const currentCodelist: ICode[] | undefined =
    codelist.lists && listname ? codelist.lists?.codelist[listname] : undefined

  const handleCreateCodelist = async (values: ICodeListFormValues): Promise<void> => {
    setLoading(true)
    try {
      await createCodelist({ ...values } as ICode)
      await codelist.utils.fetchData(true)
      setCreateCodeListModal(false)
    } catch (error: any) {
      setCreateCodeListModal(true)
      setErrorOnResponse(error.message)
    }
    setLoading(false)
  }

  const update = async (): Promise<void> => {
    await codelist.utils.fetchData(true)
  }

  useEffect(() => {
    if (listname && listname !== params.listname) {
      navigate(`/admin/codelist/${listname}`, { replace: true })
    }
  }, [listname, codelist.lists])

  useEffect(() => {
    ;(async () => {
      setLoading(!codelist.utils.isLoaded())
    })()
  }, [codelist.lists])

  return (
    <>
      {!codelist.lists && (
        <div role='main' className='flex w-full justify-center'>
          <Loader size='3xlarge' title='Venter...' />
        </div>
      )}
      {user.isAdmin() && codelist.lists && (
        <div role='main'>
          <Heading size='large' level='1'>
            Administrering av kodeverk
          </Heading>
          {loading && (
            <div className='flex w-full justify-center'>
              <Loader size='3xlarge' />
            </div>
          )}
          {!loading && (
            <div className='flex flex-wrap items-start justify-between gap-4 w-full'>
              <Select
                label='Velg kodeverk'
                value={listname || ''}
                hideLabel
                onChange={(event: ChangeEvent<HTMLSelectElement>) => {
                  if (event.target.value === 'CONCEPT_IMPORT')
                    navigate('/admin/codelist/concept-import')
                  else if (event.target.value === 'LAW_IMPORT')
                    navigate('/admin/codelist/law-import')
                  else setListname(event.target.value)
                }}
              >
                <option value=''>Velg kodeverk</option>
                <option value='LAW_IMPORT'>Importer lover og forskrifter fra Lovdata</option>
                <option value='CONCEPT_IMPORT'>Importer begreper fra data.norge.no</option>
                {codelist.utils
                  .makeIdLabelForAllCodeLists()
                  .map((value: IMakeIdLabelForAllCodeListsProps) => (
                    <option key={value.id} value={value.id}>
                      {value.label}
                    </option>
                  ))}
              </Select>
              {isSupportedList && !isOrganisationList(listname) && (
                <div className='flex flex-wrap items-center justify-end gap-2'>
                  <Button
                    icon={<PlusIcon aria-hidden />}
                    variant='tertiary'
                    onClick={() => setCreateCodeListModal(!createCodeListModal)}
                  >
                    Legg til ny
                  </Button>
                  {listname === EListName.NATIONAL_LAW && <UnusedLawsCleanup refresh={update} />}
                </div>
              )}
            </div>
          )}
          {listname && !isSupportedList && (
            <Alert variant='info' className='mt-4'>
              {listname === 'DATA_PROCESSOR' ? (
                <>
                  Databehandlere og leverandører administreres under{' '}
                  <Link href='/processor'>Databehandlere og leverandører</Link>.
                </>
              ) : (
                'Ukjent kodeverk. Velg et kodeverk fra listen.'
              )}
            </Alert>
          )}
          {isOrganisationList(listname) && (
            <Alert variant='info' className='mt-4'>
              Enhet, Avdeling og Underavdeling hentes automatisk fra organisasjonskartet i eADM.
              Oppretting, redigering og sletting gjøres i eADM. Team administreres separat.
            </Alert>
          )}
          {!loading && isSupportedList && (
            <div className='mt-4'>
              <CodeListTable tableData={currentCodelist || []} refresh={update} />
            </div>
          )}
          {listname && isSupportedList && !isOrganisationList(listname) && (
            <CreateCodeListModal
              title='Ny oppføring'
              list={listname}
              isOpen={createCodeListModal}
              errorOnCreate={errorOnResponse}
              onClose={() => {
                setCreateCodeListModal(false)
                setErrorOnResponse(null)
              }}
              submit={handleCreateCodelist}
            />
          )}
        </div>
      )}
    </>
  )
}

export default CodeListPage
