import { ReactNode } from 'react'
import { GuidePreferencesProvider } from '@/components/Guide/GuidePreferences'

export default function Layout({ children }: { children: ReactNode }) {
  return <GuidePreferencesProvider>{children}</GuidePreferencesProvider>
}
