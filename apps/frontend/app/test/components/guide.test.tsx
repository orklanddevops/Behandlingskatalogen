/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import Guide from '../../components/Guide/Guide'
import { GuidePreferencesProvider } from '../../components/Guide/GuidePreferences'
import { previousGuideUrl } from '../../components/Guide/guideContent'
import { createGuidePdf } from '../../components/Guide/guidePdf'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('next/link', () => ({ __esModule: true, default: 'a' }))
jest.mock('../../components/Guide/guidePdf', () => ({ createGuidePdf: jest.fn() }))
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  jest.useFakeTimers()
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  Object.assign(URL, { createObjectURL: jest.fn(() => 'blob:guide'), revokeObjectURL: jest.fn() })
  jest.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  jest.mocked(createGuidePdf).mockResolvedValue(new Uint8Array([37, 80, 68, 70]))
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.runOnlyPendingTimers()
  jest.useRealTimers()
  jest.restoreAllMocks()
  jest.resetAllMocks()
})
type TAccess = {
  signedIn?: boolean
  write?: boolean
  super?: boolean
  admin?: boolean
  loaded?: boolean
}
async function render(access: TAccess = {}, chapter?: string) {
  const user = {
    isLoaded: () => access.loaded !== false,
    isLoggedIn: () => !!access.signedIn,
    canWrite: () => !!access.write,
    isSuperUser: () => !!access.super,
    isAdmin: () => !!access.admin,
  } as IUserContext
  await act(async () =>
    root.render(
      <UserContext.Provider value={user}>
        <GuidePreferencesProvider>
          <Guide chapterSlug={chapter} />
        </GuidePreferencesProvider>
      </UserContext.Provider>
    )
  )
}
async function search(query: string) {
  const input = container.querySelector<HTMLInputElement>('input[role="searchbox"]')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, query)
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
}
async function preview(value: string) {
  await act(async () => {
    const select = container.querySelector('select')!
    select.value = value
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
}
function downloadButton() {
  return Array.from(container.querySelectorAll('button')).find((item) =>
    item.textContent?.includes('Last ned som PDF')
  )!
}
test('anonymous overview has public chapters, old guide link and no personal chapter', async () => {
  await render()
  expect(container.querySelector('h1')?.textContent).toBe('Brukerveileder for Behandlingskatalogen')
  for (const slug of ['kom-i-gang', 'systemer', 'behandlinger'])
    expect(container.querySelector('a[href="/veileder/' + slug + '"]')).not.toBeNull()
  expect(container.querySelector('a[href="/veileder/min-side"]')).toBeNull()
  const legacy = container.querySelector<HTMLAnchorElement>('a[href="' + previousGuideUrl + '"]')!
  expect(legacy.target).toBe('_blank')
  expect(legacy.rel).toContain('noopener')
  expect(container.textContent).toContain('kan avvike fra dagens løsning')
  expect(container.querySelector('select')).toBeNull()
})
test('loading or anonymous users never get privileged sections even with stale capability flags', async () => {
  await render({ loaded: false, signedIn: true, write: true, admin: true }, 'systemer')
  expect(container.querySelector('#redigere-systemansvar')).toBeNull()
  expect(downloadButton()).toHaveProperty('disabled', true)
  await render({ write: true, admin: true }, 'min-side')
  expect(container.textContent).toContain('ikke tilgjengelig for valgt tilgang')
  expect(container.querySelector('#epostvarsling')).toBeNull()
})
test('signed-in readers get personal help without editor or admin instructions', async () => {
  await render({ signedIn: true }, 'min-side')
  expect(container.querySelector('#epostvarsling')).not.toBeNull()
  expect(container.querySelector('#felles-epostoppsett')).toBeNull()
  await render({ signedIn: true }, 'systemer')
  expect(container.querySelector('#lese-systeminformasjon')).not.toBeNull()
  expect(container.querySelector('#finne-mangler')).not.toBeNull()
  expect(container.querySelector('#redigere-systemansvar')).toBeNull()
})
test('changing to read mode immediately removes editing guidance and matching search hits', async () => {
  await render({ signedIn: true, write: true }, 'behandlinger')
  expect(container.querySelector('#hjemler')).not.toBeNull()
  expect(container.querySelector('#be-om-revisjon')).toBeNull()
  await search('hjemler')
  expect(container.querySelector('a[href="/veileder/behandlinger#hjemler"]')).not.toBeNull()
  await render({ signedIn: true }, 'behandlinger')
  expect(container.querySelector('a[href="/veileder/behandlinger#hjemler"]')).toBeNull()
  expect(container.textContent).toContain('0 treff')
})
test('super gets revision instructions but no admin-only system creation or role preview', async () => {
  await render({ signedIn: true, write: true, super: true }, 'behandlinger')
  expect(container.querySelector('#be-om-revisjon')).not.toBeNull()
  expect(container.querySelector('select')).toBeNull()
  await render({ signedIn: true, write: true, super: true }, 'systemer')
  expect(container.querySelector('#opprette-system')).toBeNull()
})
test('admin preview filters chapters, articles and search without changing actual permissions', async () => {
  await render({ signedIn: true, write: true, admin: true }, 'systemer')
  expect(container.querySelector('#opprette-system')).not.toBeNull()
  await preview('READ')
  expect(container.querySelector('#opprette-system')).toBeNull()
  expect(container.textContent).toContain('Din faktiske tilgang og arbeidsmodus er uendret')
  await search('system-ID')
  expect(container.textContent).toContain('0 treff')
  await preview('ADMIN')
  expect(container.querySelector('a[href="/veileder/systemer#opprette-system"]')).not.toBeNull()
  await render({ signedIn: true }, 'systemer')
  expect(container.querySelector('select')).toBeNull()
  expect(container.textContent).toContain('0 treff')
})
test('selecting a search result reveals the article even when already in that chapter', async () => {
  await render({ signedIn: true, write: true }, 'behandlinger')
  await search('forskrifter')
  expect(container.querySelector('#hjemler')).toBeNull()
  const link = container.querySelector<HTMLAnchorElement>(
    'a[href="/veileder/behandlinger#hjemler"]'
  )!
  link.addEventListener('click', (event) => event.preventDefault(), { once: true })
  await act(async () => {
    link.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }))
  })
  expect(container.querySelector('#hjemler')).not.toBeNull()
  expect(container.querySelector<HTMLInputElement>('[role="searchbox"]')!.value).toBe('')
})
test('PDF includes all allowed chapters and articles regardless of current chapter and search', async () => {
  await render({ signedIn: true, write: true, admin: true }, 'systemer')
  await preview('READ')
  await search('kritikalitet')
  await act(async () => downloadButton().click())
  const [chapters, label] = jest.mocked(createGuidePdf).mock.calls[0]
  expect(chapters.map((chapter) => chapter.slug)).toEqual([
    'kom-i-gang',
    'min-side',
    'systemer',
    'behandlinger',
    'opplysninger-og-dokumenter',
    'eksterne-virksomheter',
    'kommunen-som-databehandler',
    'begrepskatalogen',
    'oversikt-og-kvalitet',
    'begreper-og-sporsmal',
  ])
  expect(label).toBe('Innlogget med lesetilgang')
  expect(
    chapters
      .flatMap((chapter) => chapter.articles)
      .some((article) => article.id === 'opprette-system')
  ).toBe(false)
  expect(URL.createObjectURL).toHaveBeenCalledWith(expect.any(Blob))
  expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledTimes(1)
})
test('failed PDF generation gives a visible error and allows retry', async () => {
  jest.mocked(createGuidePdf).mockRejectedValueOnce(new Error('offline'))
  await render()
  await act(async () => downloadButton().click())
  expect(container.textContent).toContain('Kunne ikke lage PDF-en')
  await act(async () => downloadButton().click())
  expect(createGuidePdf).toHaveBeenCalledTimes(2)
  expect(container.textContent).not.toContain('Kunne ikke lage PDF-en')
})

test('new chapters follow access and editing capabilities', async () => {
  await render({}, 'opplysninger-og-dokumenter')
  expect(container.querySelector('#finne-dokument')).not.toBeNull()
  expect(container.querySelector('#registrere-dokument')).toBeNull()
  await render({ signedIn: true }, 'begrepskatalogen')
  expect(container.querySelector('#soke-begrep')).not.toBeNull()
  expect(container.querySelector('#begrepsstatus')).toBeNull()
  await render({ signedIn: true, write: true }, 'begrepskatalogen')
  expect(container.querySelector('#relatere-begreper')).not.toBeNull()
  await render({ signedIn: true, write: true, super: true }, 'administrasjon')
  expect(container.querySelector('#importere-lover')).toBeNull()
  expect(container.textContent).toContain('ikke tilgjengelig for valgt tilgang')
  await render({ signedIn: true, write: true, admin: true }, 'administrasjon')
  expect(container.querySelector('#importere-lover')).not.toBeNull()
  expect(container.querySelector('#kontrollere-personkoblinger')).not.toBeNull()
})
test('search does not expose administrative import instructions to readers', async () => {
  await render({ signedIn: true })
  await search('Legg til i kommunens lovregister')
  expect(container.textContent).toContain('0 treff')
  await render({ signedIn: true, write: true, admin: true })
  expect(
    container.querySelector('a[href="/veileder/administrasjon#importere-lover"]')
  ).not.toBeNull()
})
